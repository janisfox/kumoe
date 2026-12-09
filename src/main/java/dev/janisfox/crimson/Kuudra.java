package dev.janisfox.crimson;

import dev.janisfox.util.LabelCache;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.WorldRender;
import dev.janisfox.repo.RemoteData;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.waypoint.WaypointGroup;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Giant;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Kuudra run helper. The phase comes from Elle's chat lines, the supply piles are the giants in the hollow, the build
 * percentage from the scoreboard and Kuudra's health from his name tag. Display only: nothing here moves, aims or
 * clicks for the player.
 */
final class Kuudra {
	enum Phase {
		NONE("Waiting"), SUPPLIES("Supplies"), BUILD("Build"), FUEL("Fuel and stun"), KUUDRA("Kuudra");

		final String label;

		Phase(String label) {
			this.label = label;
		}
	}

	// Phase lines are matched on a distinctive part of Elle's line; all of them are from memory.
	// Example: "[NPC] Elle: Okay adventurers, I will go and fish up Kuudra!"
	private static final Pattern START = Patterns.compile("crimson.Kuudra.START", "^\\[NPC\\] Elle: Okay adventurers, I will go and fish up Kuudra!.*");
	// Example: "[NPC] Elle: It's time to build the Ballista again! Cover me!"
	private static final Pattern BUILD = Patterns.compile("crimson.Kuudra.BUILD", "^\\[NPC\\] Elle: It's time to build the Ballista.*");
	// Example: "[NPC] Elle: Phew! The Ballista is finally ready! It should be strong enough to tank Kuudra's blows now!"
	private static final Pattern FUEL = Patterns.compile("crimson.Kuudra.FUEL", "^\\[NPC\\] Elle: Phew! The Ballista is finally ready.*");
	// Example: "[NPC] Elle: POW! SURELY THAT'S IT! I don't think he has any more in him!"
	private static final Pattern LAIR = Patterns.compile("crimson.Kuudra.LAIR", "^\\[NPC\\] Elle: POW! SURELY THAT'S IT.*");
	// Example: "                          KUUDRA DOWN!" or "DEFEAT"
	private static final Pattern END = Patterns.compile("crimson.Kuudra.END", "^\\s*(?:KUUDRA DOWN!|DEFEAT)\\s*$");
	// Example: "Steve recovered one of Elle's supplies! (2/6)"
	private static final Pattern SUPPLY = Patterns.compile("crimson.Kuudra.SUPPLY", "^(\\S+) recovered one of Elle's supplies! \\((\\d+)/(\\d+)\\)$");
	// Example scoreboard line: "Building Progress: 45%" (or "Progress: 45%")
	private static final Pattern PROGRESS = Patterns.compile("crimson.Kuudra.PROGRESS", "(?i)progress:?\\s*(\\d{1,3})\\s*%");
	// Example name tag: "﴾ Kuudra ﴿ 240M/240M❤" or "Kuudra 100,000,000❤"
	private static final Pattern HP = Patterns.compile("crimson.Kuudra.HP", "([\\d.,]+[kKmMbB]?)(?:/([\\d.,]+[kKmMbB]?))?❤");

	private static final String[] POISONS = {"TOXIC_ARROW_POISON", "TWILIGHT_ARROW_POISON"};
	private static final double SUPPLY_RANGE = 160;

	private static Phase phase = Phase.NONE;
	private static long runStart, phaseStart;
	private static final long[] PHASE_MS = new long[Phase.values().length];
	private static long lastRunMs;
	private static int supplies, suppliesMax = 6;
	private static int buildPercent = -1;
	private static double kuudraFraction = -1;
	private static double kuudraMax;
	private static boolean hpWarned;
	private static int ticks;

	private static final List<Vec3> SUPPLY_POS = new ArrayList<>();
	private static List<Component> lines = List.of();

	private static final WaypointGroup PEARLS = WaypointGroup.of("crimson_kuudra_pearls", "Kuudra pearl spots").islands(Island.KUUDRA).beam(false);
	/** Landing spots from Skyblocker's pearl_waypoints.json ({"waypoints": [{x, y, z}, ...]}); empty until downloaded. */
	private static volatile List<int[]> pearlSpots = List.of();

	private Kuudra() {}

	static void init() {
		ChatHooks.onChat(START, m -> begin());
		ChatHooks.onChat(BUILD, m -> enter(Phase.BUILD));
		ChatHooks.onChat(FUEL, m -> enter(Phase.FUEL));
		ChatHooks.onChat(LAIR, m -> enter(Phase.KUUDRA));
		ChatHooks.onChat(END, m -> finish());
		ChatHooks.onChat(SUPPLY, m -> onSupply(m));
		SkyBlock.onIslandChange(i -> {
			if (i != Island.KUUDRA) reset();
		});
		RemoteData.json(RemoteData.Source.SKYBLOCKER,
			"src/main/resources/assets/skyblocker/crimson/kuudra/pearl_waypoints.json", Kuudra::readPearls);
		Safe.endTick(Kuudra::tick);
		WorldRender.onRender(Kuudra::render);
		TextHud.of("crimson.kuudra", "Kuudra", Kuudra::lines)
			.title("Kuudra")
			.refreshTicks(5)
			.at(0.01f, 0.35f)
			.showWhen(() -> CrimsonModule.KUUDRA.isEnabled() && SkyBlock.isOn(Island.KUUDRA))
			.register();
	}

	private static void readPearls(JsonElement json) {
		List<int[]> out = new ArrayList<>();
		for (JsonElement e : json.getAsJsonObject().getAsJsonArray("waypoints")) {
			JsonObject o = e.getAsJsonObject();
			out.add(new int[] {o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()});
		}
		pearlSpots = List.copyOf(out);
		syncPearls();
	}

	/** Shows the pearl spots only while the supply phase runs and the setting is on. */
	private static void syncPearls() {
		boolean show = phase == Phase.SUPPLIES && CrimsonModule.KUUDRA.isEnabled() && CrimsonModule.PEARL_SPOTS.get();
		if (!show) {
			if (!PEARLS.list().isEmpty()) PEARLS.clear();
			return;
		}
		if (PEARLS.list().size() == pearlSpots.size()) return;
		PEARLS.clear();
		int argb = CrimsonModule.PEARL_COLOR.get() | 0xFF000000;
		for (int[] p : pearlSpots) PEARLS.add("Pearl", p[0], p[1], p[2], argb);
	}

	// ---------------------------------------------------------------- phases

	private static void begin() {
		if (!CrimsonModule.KUUDRA.isEnabled()) return;
		reset();
		long now = System.currentTimeMillis();
		runStart = now;
		phaseStart = now;
		phase = Phase.SUPPLIES;
		checkPoison();
	}

	private static void enter(Phase next) {
		if (!CrimsonModule.KUUDRA.isEnabled() || phase == Phase.NONE) return;
		long now = System.currentTimeMillis();
		PHASE_MS[phase.ordinal()] = now - phaseStart;
		phase = next;
		phaseStart = now;
		if (CrimsonModule.PHASE_ALERT.get()) Notify.title(next.label, "", true);
	}

	private static void finish() {
		if (phase == Phase.NONE) return;
		long now = System.currentTimeMillis();
		PHASE_MS[phase.ordinal()] = now - phaseStart;
		lastRunMs = now - runStart;
		phase = Phase.NONE;
	}

	private static void reset() {
		phase = Phase.NONE;
		supplies = 0;
		suppliesMax = 6;
		buildPercent = -1;
		kuudraFraction = -1;
		kuudraMax = 0;
		hpWarned = false;
		SUPPLY_POS.clear();
		java.util.Arrays.fill(PHASE_MS, 0);
	}

	private static void onSupply(Matcher m) {
		supplies = Integer.parseInt(m.group(2));
		suppliesMax = Integer.parseInt(m.group(3));
	}

	private static void checkPoison() {
		int min = CrimsonModule.POISON_MIN.get();
		Minecraft mc = Minecraft.getInstance();
		if (min <= 0 || mc.player == null) return;
		int count = 0;
		for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) continue;
			String id = SkyBlockItem.idOf(stack);
			for (String p : POISONS) if (p.equals(id)) count += stack.getCount();
		}
		if (count < min) Notify.title("No arrow poison", "You carry " + count + " Toxic / Twilight Arrow Poison", true);
	}

	// ---------------------------------------------------------------- scan

	private static void tick(Minecraft mc) {
		syncPearls();
		if (++ticks < 5) return;
		ticks = 0;
		if (mc.level == null || mc.player == null || !CrimsonModule.KUUDRA.isEnabled() || !SkyBlock.isOn(Island.KUUDRA)) {
			SUPPLY_POS.clear();
			return;
		}
		SUPPLY_POS.clear();
		if (phase == Phase.SUPPLIES || phase == Phase.NONE) {
			AABB around = mc.player.getBoundingBox().inflate(SUPPLY_RANGE);
			for (Entity e : mc.level.getEntitiesOfClass(Giant.class, around, x -> true)) SUPPLY_POS.add(e.position());
		}
		buildPercent = -1;
		for (String line : SkyBlock.scoreboardLines()) {
			Matcher m = PROGRESS.matcher(TextUtil.strip(line));
			if (m.find()) {
				buildPercent = Math.min(100, Integer.parseInt(m.group(1)));
				break;
			}
		}
		readKuudraHealth();
		lines = buildLines();
	}

	private static void readKuudraHealth() {
		Tags.Tag tag = Tags.find("Kuudra");
		if (tag == null || tag.text().indexOf('❤') < 0) {
			kuudraFraction = -1;
			return;
		}
		Matcher m = HP.matcher(tag.text());
		if (!m.find()) return;
		double hp = TextUtil.parseNumber(m.group(1));
		if (Double.isNaN(hp)) return;
		double max = m.group(2) == null ? Double.NaN : TextUtil.parseNumber(m.group(2));
		if (!Double.isNaN(max) && max > 0) kuudraMax = max;
		else kuudraMax = Math.max(kuudraMax, hp);
		kuudraFraction = kuudraMax <= 0 ? -1 : Math.clamp(hp / kuudraMax, 0, 1);
		int warn = CrimsonModule.HP_WARN.get();
		if (warn > 0 && !hpWarned && kuudraFraction * 100 <= warn) {
			hpWarned = true;
			Notify.title("Kuudra low", Math.round(kuudraFraction * 100) + "% health left", true);
		}
	}

	// ---------------------------------------------------------------- display

	private static List<Component> buildLines() {
		List<Component> out = new ArrayList<>();
		long now = System.currentTimeMillis();
		if (phase == Phase.NONE && lastRunMs == 0) {
			out.add(Component.literal("§7Waiting for the run to start"));
			return out;
		}
		if (phase != Phase.NONE) {
			out.add(Component.literal("§7Phase: §f" + phase.label + " §7" + TextUtil.formatAge(java.time.Duration.ofMillis(now - phaseStart))));
			out.add(Component.literal("§7Run: §f" + TextUtil.formatAge(java.time.Duration.ofMillis(now - runStart))));
		} else {
			out.add(Component.literal("§7Last run: §f" + TextUtil.formatAge(java.time.Duration.ofMillis(lastRunMs))));
		}
		for (Phase p : Phase.values()) {
			long ms = PHASE_MS[p.ordinal()];
			if (p != Phase.NONE && ms > 0) out.add(Component.literal("§8" + p.label + ": §7" + TextUtil.formatAge(java.time.Duration.ofMillis(ms))));
		}
		if (phase == Phase.SUPPLIES) out.add(Component.literal("§7Supplies: §f" + supplies + "/" + suppliesMax));
		if (buildPercent >= 0 && (phase == Phase.BUILD || phase == Phase.FUEL)) {
			out.add(Component.literal("§7Build: §f" + buildPercent + "%"));
		}
		if (kuudraFraction >= 0) {
			out.add(Component.literal("§7Kuudra: " + (kuudraFraction < 0.25 ? "§c" : "§f") + Math.round(kuudraFraction * 100) + "%"));
		}
		return out;
	}

	private static List<Component> lines() {
		return lines;
	}

	private static final LabelCache SUPPLY_LABEL = new LabelCache("Supply ", "m", 512);

	private static void render(WorldRender.Ctx ctx) {
		if (!CrimsonModule.KUUDRA.isEnabled() || !CrimsonModule.SUPPLY_MARKERS.get() || SUPPLY_POS.isEmpty()) return;
		if (!SkyBlock.isOn(Island.KUUDRA)) return;
		int argb = CrimsonModule.SUPPLY_COLOR.get() | 0xFF000000;
		for (Vec3 p : SUPPLY_POS) {
			ctx.box(new AABB(p.x - 1, p.y, p.z - 1, p.x + 1, p.y + 2, p.z + 1), argb & 0x40FFFFFF, argb, 2f, true);
			ctx.label(p.add(0, 2.6, 0), SUPPLY_LABEL.get((int) ctx.distanceTo(p)), argb, 1f, true, true);
			ctx.lineFromCrosshair(p.add(0, 1, 0), argb & 0x90FFFFFF, 1.5f, true);
		}
	}
}
