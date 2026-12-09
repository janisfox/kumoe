package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Hoppity's Hunt: egg spawn timers, collection stats, new / duplicate rabbit summary and the Egglocator particle line.
 *
 * <p>Egg spawns are assumed to follow the SkyBlock clock: Breakfast at 7:00, Lunch at 14:00 and Dinner at 21:00, so a
 * type is claimable again every SkyBlock day (20 real minutes). This and every chat format below come from memory and
 * need an in-game check. The locator only draws a line through the last particle positions; it never guesses a spot
 * from stored data and never moves or aims for you.
 */
final class Hoppity {
	// Example: "HOPPITY'S HUNT You found a Chocolate Breakfast Egg #3!" (Lunch, Dinner, ... follow the same shape)
	private static final Pattern FOUND_EGG = Patterns.compile("events.Hoppity.FOUND_EGG", "^HOPPITY'S HUNT You found a Chocolate (\\S+) Egg\\b.*$");
	// Example: "HOPPITY'S HUNT A Chocolate Lunch Egg has appeared!"
	private static final Pattern EGG_SPAWNED = Patterns.compile("events.Hoppity.EGG_SPAWNED", "^HOPPITY'S HUNT A Chocolate (\\S+) Egg has appeared.*$");
	// Example: "HOPPITY'S HUNT You found Sir Hopsalot! (Rare)" is NOT an egg; the next line says NEW or DUPLICATE
	private static final Pattern FOUND_RABBIT = Patterns.compile("events.Hoppity.FOUND_RABBIT", "^HOPPITY'S HUNT You found (?!a Chocolate)(.+?)!?(?: \\(\\w+\\))?$");
	// Example: "NEW RABBIT! +2 Chocolate and +0.002x Chocolate per second!"
	private static final Pattern NEW_RABBIT = Patterns.compile("events.Hoppity.NEW_RABBIT", "^NEW RABBIT!.*$");
	// Example: "DUPLICATE RABBIT! +4,500 Chocolate"
	private static final Pattern DUPLICATE_RABBIT = Patterns.compile("events.Hoppity.DUPLICATE_RABBIT", "^DUPLICATE RABBIT!(?: \\+([\\d,]+) Chocolate)?.*$");

	static final String[] TYPES = {"Breakfast", "Lunch", "Dinner"};
	private static final int[] SPAWN_HOURS = {7, 14, 21};
	private static final int TRAIL = 16;
	private static final long TRAIL_MS = 6000;

	static final class Data {
		int[] eggs = new int[3];
		int newRabbits;
		int duplicates;
		double duplicateChocolate;
		java.util.Set<String> rabbits = new java.util.TreeSet<>();
	}

	private static DataStore<Data> store;
	private static final int[] SESSION_EGGS = new int[3];
	private static int sessionNew, sessionDup;
	/** Spawn time (ms) of the egg window last claimed, per type. */
	private static final long[] CLAIMED = new long[3];
	private static String lastRabbit = "";

	// locator trail: ring buffer
	private static final double[] TX = new double[TRAIL], TY = new double[TRAIL], TZ = new double[TRAIL];
	private static final long[] TT = new long[TRAIL];
	private static int trailHead, trailSize;
	private static Vec3 lineFrom, lineTo;

	private Hoppity() {}

	static void init() {
		store = DataStore.ofProfile("events_hoppity", Data.class, Data::new);
		Settings.register(new ActionSetting("events.hoppity.reset", Category.EVENTS, "Reset Hoppity session", "Reset", () -> {
			java.util.Arrays.fill(SESSION_EGGS, 0);
			sessionNew = 0;
			sessionDup = 0;
		}).parent(EventsModule.HOPPITY));

		ChatHooks.onChat(FOUND_EGG, m -> {
			if (!EventsModule.HOPPITY.isEnabled()) return;
			int type = typeIndex(m.group(1));
			if (type < 0) return;
			SESSION_EGGS[type]++;
			store.get().eggs[type]++;
			store.markDirty();
			CLAIMED[type] = lastSpawn(type, System.currentTimeMillis());
		});
		ChatHooks.onChat(EGG_SPAWNED, m -> {
			if (!EventsModule.HOPPITY.isEnabled() || !EventsModule.EGG_ALERT.enabled()) return;
			Notify.title("Chocolate " + m.group(1) + " Egg", "has spawned", true);
		});
		ChatHooks.onChat(FOUND_RABBIT, m -> lastRabbit = m.group(1));
		ChatHooks.onChat(NEW_RABBIT, m -> {
			if (!EventsModule.HOPPITY.isEnabled()) return;
			Data d = store.get();
			d.newRabbits++;
			sessionNew++;
			if (!lastRabbit.isEmpty()) d.rabbits.add(lastRabbit);
			store.markDirty();
			summary("new");
		});
		ChatHooks.onChat(DUPLICATE_RABBIT, m -> {
			if (!EventsModule.HOPPITY.isEnabled()) return;
			Data d = store.get();
			d.duplicates++;
			sessionDup++;
			if (m.group(1) != null) d.duplicateChocolate += TextUtil.parseNumber(m.group(1));
			store.markDirty();
			summary("duplicate");
		});

		TextHud.of("events.hoppity", "Hoppity's Hunt", Hoppity::lines)
			.title("Hoppity's Hunt")
			.refreshTicks(10)
			.minWidth(120)
			.at(0.01f, 0.45f)
			.showWhen(() -> EventsModule.HOPPITY.isEnabled() && SkyBlock.inSkyBlock() && huntRunning())
			.register();

		WorldRender.onRender(Hoppity::render);
	}

	private static void summary(String kind) {
		if (!EventsModule.RABBIT_SUMMARY.enabled()) return;
		Notify.chat("Rabbit (" + kind + "): " + sessionNew + " new, " + sessionDup + " duplicate this session; "
			+ store.get().newRabbits + " new and " + store.get().duplicates + " duplicate in total.");
	}

	private static int typeIndex(String name) {
		for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equalsIgnoreCase(name)) return i;
		return -1;
	}

	// ---------------------------------------------------------------- timers

	/** Epoch ms of the next spawn of egg {@code type}, strictly after {@code now}. */
	static long nextSpawn(int type, long now) {
		long inDay = Math.floorMod(now - SkyBlockCalendar.EPOCH_MS, SkyBlockCalendar.DAY_MS);
		long delta = Math.floorMod(SPAWN_HOURS[type] * SkyBlockCalendar.HOUR_MS - inDay, SkyBlockCalendar.DAY_MS);
		return now + (delta == 0 ? SkyBlockCalendar.DAY_MS : delta);
	}

	/** Start of the spawn window of {@code type} that is currently running. */
	private static long lastSpawn(int type, long now) {
		return nextSpawn(type, now) - SkyBlockCalendar.DAY_MS;
	}

	static long nextSpawnAny(long now) {
		long best = Long.MAX_VALUE;
		for (int i = 0; i < 3; i++) best = Math.min(best, nextSpawn(i, now));
		return best;
	}

	/** Hoppity's Hunt runs through the three spring months of every SkyBlock year. */
	private static boolean huntRunning() {
		return switch (dev.janisfox.skyblock.SkyBlockCalendar.now().month()) {
			case EARLY_SPRING, SPRING, LATE_SPRING -> true;
			default -> false;
		};
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>(8);
		for (int i = 0; i < 3; i++) {
			boolean claimed = CLAIMED[i] == lastSpawn(i, now);
			String state = claimed ? "§7claimed, next in §f" + EventsUtil.clock(nextSpawn(i, now) - now)
				: "§aavailable §7(next window in §f" + EventsUtil.clock(nextSpawn(i, now) - now) + "§7)";
			out.add(Component.literal("§6" + TYPES[i] + " §7" + state));
		}
		Data d = store.get();
		int total = d.eggs[0] + d.eggs[1] + d.eggs[2];
		out.add(Component.literal("§7Eggs: §f" + (SESSION_EGGS[0] + SESSION_EGGS[1] + SESSION_EGGS[2]) + " §7session, §f" + total + " §7total"));
		out.add(Component.literal("§7Rabbits: §a" + d.newRabbits + " new §7/ §e" + d.duplicates + " duplicate §7(" + d.rabbits.size() + " named)"));
		if (d.duplicateChocolate > 0) out.add(Component.literal("§7Duplicate chocolate: §6" + TextUtil.formatCoinsShort(d.duplicateChocolate)));
		return out;
	}

	// ---------------------------------------------------------------- locator

	/** Called by the particle mixin for every happy villager particle. */
	static void onParticle(double x, double y, double z) {
		if (!EventsModule.LOCATOR.isEnabled()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !holdingLocator(mc)) return;
		if (mc.player.distanceToSqr(x, y, z) > 40 * 40) return;
		long now = System.currentTimeMillis();
		TX[trailHead] = x;
		TY[trailHead] = y;
		TZ[trailHead] = z;
		TT[trailHead] = now;
		trailHead = (trailHead + 1) % TRAIL;
		if (trailSize < TRAIL) trailSize++;
		rebuildLine(now);
	}

	private static boolean holdingLocator(Minecraft mc) {
		return EventsUtil.name(mc.player.getMainHandItem()).toLowerCase(java.util.Locale.ROOT).contains("egglocator");
	}

	/** Line from the oldest recent particle through the newest one, extended 30 blocks. */
	private static void rebuildLine(long now) {
		int oldest = -1, newest = -1;
		for (int n = 0; n < trailSize; n++) {
			int i = Math.floorMod(trailHead - 1 - n, TRAIL);
			if (now - TT[i] > TRAIL_MS) break;
			if (newest < 0) newest = i;
			oldest = i;
		}
		if (newest < 0 || oldest == newest) {
			lineFrom = lineTo = null;
			return;
		}
		Vec3 from = new Vec3(TX[oldest], TY[oldest], TZ[oldest]);
		Vec3 to = new Vec3(TX[newest], TY[newest], TZ[newest]);
		Vec3 dir = to.subtract(from);
		if (dir.lengthSqr() < 0.01) {
			lineFrom = lineTo = null;
			return;
		}
		lineFrom = from;
		lineTo = to.add(dir.normalize().scale(30));
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!EventsModule.LOCATOR.isEnabled() || lineFrom == null) return;
		if (System.currentTimeMillis() - TT[Math.floorMod(trailHead - 1, TRAIL)] > TRAIL_MS) {
			lineFrom = lineTo = null;
			return;
		}
		ctx.line(lineFrom, lineTo, EventsModule.LOCATOR_COLOR.get(), 2f, true);
	}
}
