package dev.janisfox.misc;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.render.Glow;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/** Trevor the Trapper: remembers the animal and area from his chat line and shows the time spent hunting it. */
final class Trevor {
	/** Chat: {@code "[NPC] Trevor: You can find your TRACKABLE animal near the Desert Settlement."} (unverified). */
	private static final Pattern START = Patterns.compile("misc.Trevor.START", "^\\[NPC] Trevor(?: The Trapper)?: You can find your (.+?) animal near the (.+?)\\.$");
	/** Chat: {@code "Return to the Trapper soon to get a new animal to hunt!"}. */
	private static final Pattern DONE = Patterns.compile("misc.Trevor.DONE", "^Return to the Trapper soon to get a new animal to hunt!$");
	/** Chat: {@code "Your mob died randomly, you are rewarded..."} style failure lines end the hunt too (unverified). */
	private static final Pattern FAILED = Patterns.compile("misc.Trevor.FAILED", "^Your mob died .*|^You failed to .*Trapper.*");

	/** Chat: {@code "The target is around 40 blocks above, at a 45 degrees angle!"}. */
	private static final Pattern HEIGHT = Patterns.compile("misc.Trevor.HEIGHT", "^The target is around ([\\d.]+) blocks (above|below), at a ([\\d.]+) degrees angle!$");
	private static final Pattern EXACT = Patterns.compile("misc.Trevor.EXACT", "^You are at the exact height!$");
	private static final IntOpenHashSet EMPTY = new IntOpenHashSet();
	private static volatile IntOpenHashSet glowing = EMPTY;
	private static volatile double mobX, mobY, mobZ;
	private static volatile boolean mobSeen;
	private static String hint = "";
	private static int scanTicks;

	private static String rarity = "", area = "";
	private static long startedAt;
	private static boolean done;
	private static long doneAt;

	private Trevor() {}

	static void init() {
		ChatHooks.onChat(START, Trevor::start);
		ChatHooks.onChat(DONE, m -> finish());
		ChatHooks.onChat(FAILED, m -> finish());
		ChatHooks.onChat(HEIGHT, m -> hint = "Target ~" + m.group(1) + " blocks " + m.group(2) + " you, " + m.group(3) + "\u00b0 angle");
		ChatHooks.onChat(EXACT, m -> hint = "Target is at your height");
		Glow.register(e -> glowing.contains(e.getId()), e -> MiscModule.TREVOR_GLOW_COLOR.get() & 0xFFFFFF);
		Safe.endTick(mc -> {
			if (++scanTicks < 10) return;
			scanTicks = 0;
			scan(mc);
		});
		TextHud.of("misc.trevor", "Trevor", Trevor::lines)
			.title("Trevor")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.7f)
			.showWhen(() -> MiscModule.TREVOR.isEnabled() && SkyBlock.inSkyBlock() && startedAt > 0)
			.register();
	}

	private static void scan(Minecraft mc) {
		if (startedAt == 0 || done || mc.level == null || mc.player == null || !MiscModule.TREVOR.isEnabled() || !MiscModule.TREVOR_GLOW.get()) {
			glowing = EMPTY;
			mobSeen = false;
			return;
		}
		String key = rarity.toLowerCase(java.util.Locale.ROOT) + " ";
		IntOpenHashSet next = new IntOpenHashSet();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || !stand.hasCustomName()) continue;
			String n = TextUtil.strip(stand.getCustomName().getString()).toLowerCase(java.util.Locale.ROOT);
			if (!n.contains(key) || !n.contains("\u2764")) continue;
			AABB box = new AABB(stand.getX() - 1, stand.getY() - 3.2, stand.getZ() - 1, stand.getX() + 1, stand.getY() + 0.5, stand.getZ() + 1);
			for (LivingEntity c : mc.level.getEntitiesOfClass(LivingEntity.class, box, x -> true)) {
				if (c instanceof ArmorStand || c instanceof Player) continue;
				next.add(c.getId());
				mobX = c.getX();
				mobY = c.getY();
				mobZ = c.getZ();
			}
		}
		mobSeen = !next.isEmpty();
		glowing = next.isEmpty() ? EMPTY : next;
	}

	private static void start(Matcher m) {
		hint = "";
		rarity = m.group(1);
		area = m.group(2);
		startedAt = System.currentTimeMillis();
		done = false;
	}

	private static void finish() {
		if (startedAt == 0 || done) return;
		done = true;
		doneAt = System.currentTimeMillis();
	}

	private static String time(long ms) {
		long s = ms / 1000;
		return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
	}

	private static String compass(double dx, double dz) {
		String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		double deg = Math.toDegrees(Math.atan2(-dx, dz));
		return names[(int) Math.floorMod(Math.round(deg / 45.0), 8L)];
	}

	private static List<Component> lines() {
		if (startedAt == 0) return List.of();
		long now = System.currentTimeMillis();
		if (done && now - doneAt > 60_000) {
			startedAt = 0;
			return List.of();
		}
		long end = done ? doneAt : now;
		List<Component> out = new java.util.ArrayList<>(5);
		out.add(Component.literal("§7" + rarity + " §fanimal"));
		out.add(Component.literal("§7Near: §f" + area));
		out.add(Component.literal(done ? "§aDone §7in §f" + time(end - startedAt) : "§7Hunting: §f" + time(end - startedAt)));
		Minecraft mc = Minecraft.getInstance();
		if (!done && mobSeen && mc.player != null) {
			double dx = mobX - mc.player.getX(), dz = mobZ - mc.player.getZ();
			String dir = compass(dx, dz);
			out.add(Component.literal("§aSeen: §f" + Math.round(Math.sqrt(dx * dx + dz * dz)) + " blocks " + dir + ", dy " + Math.round(mobY - mc.player.getY())));
		} else if (!done && !hint.isEmpty()) {
			out.add(Component.literal("§7" + hint));
		}
		return out;
	}
}
