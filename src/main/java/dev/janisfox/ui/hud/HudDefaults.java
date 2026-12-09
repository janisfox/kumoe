package dev.janisfox.ui.hud;

import static dev.janisfox.ui.hud.HudAnchor.BOTTOM;
import static dev.janisfox.ui.hud.HudAnchor.FREE;
import static dev.janisfox.ui.hud.HudAnchor.LEFT;
import static dev.janisfox.ui.hud.HudAnchor.RIGHT;
import static dev.janisfox.ui.hud.HudAnchor.TOP;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.IslandGroup;

/**
 * The default HUD layout, in one place so it can be tuned as a whole.
 *
 * <p>Idea of the layout: the <b>left</b> list holds what you are doing right now (activity widgets: slayer, mining,
 * garden, fishing, ...; at most one activity is usually active, the rest hide themselves), the <b>right</b> list holds
 * reference info (scoreboard, dungeon score, timers), the <b>top</b> list boss and run timers, and the <b>bottom</b> list
 * the few widgets you read while looking at the crosshair (bobber, bait, status bars). Widgets that would show all the
 * time without being needed by most players start hidden and can be turned on in the HUD editor or the setup.
 *
 * <p>Widgets not listed here are docked by their legacy {@code at(x, y)} position ({@link #anchorFor}).
 */
public final class HudDefaults {
	record Spec(HudAnchor anchor, int order, boolean hidden, Set<Island> islands, String group) {}

	private static final Map<String, Spec> SPECS = new HashMap<>();
	/** Sections of the HUD editor list, in display order: group key to label. */
	public static final Map<String, String> GROUPS = new LinkedHashMap<>();

	static {
		GROUPS.put("general", "General");
		GROUPS.put("slayer", "Slayer & Combat");
		GROUPS.put("dungeons", "Dungeons");
		GROUPS.put("mining", "Mining");
		GROUPS.put("farming", "Farming");
		GROUPS.put("fishing", "Fishing");
		GROUPS.put("foraging", "Foraging & Hunting");
		GROUPS.put("crimson", "Kuudra & Crimson Isle");
		GROUPS.put("diana", "Diana");
		GROUPS.put("rift", "The Rift");
		GROUPS.put("events", "Events");
		GROUPS.put("economy", "Money & Trading");
		GROUPS.put("misc", "Misc");

		// ---- left: activity, top to bottom
		put("dungeons.map", LEFT, 0, "dungeons");
		put("slayer.quest", LEFT, 100, "slayer");
		put("slayer.meta", LEFT, 105, "slayer");
		put("slayer.profit", LEFT, 110, "slayer");
		put("combat.broodmother", LEFT, 120, "slayer");
		put("combat.deployables", LEFT, 125, "slayer");
		put("tracker.ghosts", LEFT, 130, "slayer");
		put("tracker.ender_nodes", LEFT, 135, "slayer");
		put("tracker.dragon_fight", LEFT, 136, "slayer");
		hidden("combat.bestiary", LEFT, 140, "slayer", IslandGroup.COMBAT);

		put("mining.area", LEFT, 200, "mining");
		put("mining.cold", LEFT, 205, "mining");
		put("mining.commissions", LEFT, 210, "mining");
		put("mining.powder", LEFT, 220, "mining");
		put("mining.events", LEFT, 230, "mining");
		put("mining.scatha", LEFT, 240, "mining");
		put("mining.forge", LEFT, 250, "mining");
		put("mining.mineshaft", LEFT, 260, "mining");
		put("tracker.mining", LEFT, 270, "mining");
		put("tracker.nucleus", LEFT, 275, "mining");

		put("farming.garden_info", LEFT, 300, "farming");
		put("farming.visitor_timer", LEFT, 305, "farming");
		put("farming.visitors", LEFT, 310, "farming");
		put("farming.visitor_shopping", LEFT, 315, "farming");
		put("farming.pests", LEFT, 320, "farming");
		put("farming.sprays", LEFT, 325, "farming");
		put("farming.elite", LEFT, 330, "farming");
		put("farming.greenhouse", LEFT, 335, "farming");
		put("tracker.pests", LEFT, 340, "farming");

		put("fishing.creatures", LEFT, 400, "fishing");
		put("fishing.trophy", LEFT, 410, "fishing");
		put("tracker.fishing", LEFT, 420, "fishing");

		put("crimson.kuudra", LEFT, 500, "crimson");
		put("crimson.reputation", LEFT, 510, "crimson");
		put("crimson.dojo", LEFT, 520, "crimson");
		put("crimson.volcano", LEFT, 525, "crimson");
		put("tracker.kuudra", LEFT, 530, "crimson");

		put("diana.info", LEFT, 600, "diana");
		put("diana.stats", LEFT, 610, "diana");
		put("tracker.diana", LEFT, 620, "diana");

		put("foraging.progress", LEFT, 700, "foraging");
		put("tracker.foraging", LEFT, 710, "foraging");
		put("tracker.hunting", LEFT, 720, "foraging");

		put("rift.motes", LEFT, 800, "rift");
		put("tracker.rift_vermin", LEFT, 810, "rift");

		put("events.hoppity", LEFT, 900, "events");
		put("events.spooky", LEFT, 910, "events");
		put("events.carnival", LEFT, 920, "events");
		put("tracker.events_workshop", LEFT, 930, "events");
		put("misc.trevor", LEFT, 950, "misc");
		put("recipes.craft_helper", LEFT, 960, "misc");
		put("market.orders", LEFT, 970, "economy");

		put("hud.pet", LEFT, 1000, "general");
		put("hud.skillxp", LEFT, 1010, "general");
		put("hud.abilities", LEFT, 1020, "general");
		put("hud.quiver", LEFT, 1030, "general");
		put("hud.legion", LEFT, 1040, "general");
		put("hud.speed", LEFT, 1045, "general");
		put("economy.purse", LEFT, 1050, "economy");
		hidden("economy.networth", LEFT, 1060, "economy");
		hidden("hud.stats", LEFT, 1070, "general");
		hidden("hud.effects", LEFT, 1080, "general");
		hidden("hud.todo", LEFT, 1090, "general");
		hidden("misc.fairy_souls", LEFT, 1100, "misc");
		for (int i = 0; i < 8; i++) put("tablist.pin" + i, LEFT, 1200 + i, "general");

		// ---- right: reference info
		put("scoreboard.custom", RIGHT, 0, "general");
		hidden("hud.calendar", RIGHT, 10, "events");
		put("hud.mayor", RIGHT, 20, "events");
		put("dungeons.secrets", RIGHT, 100, "dungeons");
		put("dungeons.score", RIGHT, 110, "dungeons");
		put("dungeons.deaths", RIGHT, 120, "dungeons");
		put("dungeons.terminals", RIGHT, 130, "dungeons");
		put("dungeons.splits", RIGHT, 140, "dungeons");
		put("crimson.bosses", RIGHT, 200, "crimson");
		put("crimson.minibosses", RIGHT, 210, "crimson");
		put("fishing.barn", RIGHT, 290, "fishing");
		put("fishing.creature_info", RIGHT, 300, "fishing");
		put("foraging.safari", RIGHT, 500, "foraging");
		put("rift.crux", RIGHT, 600, "rift");
		put("rift.living_metal", RIGHT, 610, "rift");
		put("hud.pickup_log", RIGHT, 700, "general");
		hidden("events.auction", RIGHT, 800, "events");
		hidden("events.stonks", RIGHT, 810, "events");
		put("events.century_cake", RIGHT, 815, "events");
		hidden("misc.experiment_streak", RIGHT, 820, "misc", Island.PRIVATE_ISLAND);
		hidden("hud.performance", RIGHT, 900, "general");
		hidden("hud.coords", RIGHT, 910, "general");

		// ---- top: boss and run timers
		put("slayer.boss_health", TOP, 0, "slayer");
		put("dungeons.boss_timers", TOP, 10, "dungeons");
		put("rift.timer", TOP, 20, "rift");
		put("hud.custom_text", TOP, 30, "general");

		// ---- bottom: next to the crosshair, closest to the hotbar first
		put("hud.statusbars", BOTTOM, 0, "general");
		put("hud.statusbars.action", BOTTOM, 5, "general");
		put("fishing.bobber", BOTTOM, 10, "fishing");
		put("fishing.bait", BOTTOM, 20, "fishing");
		put("fishing.golden", BOTTOM, 30, "fishing");
		put("foraging.lasso", BOTTOM, 40, "foraging");
		put("foraging.tree_progress", BOTTOM, 50, "foraging");

		// ---- vanilla parts keep their own positions
		for (String p : new String[] {"action_bar", "item_name", "hotbar", "xp_bar"}) put("hud.vanilla." + p, FREE, 0, "general");
	}

	private HudDefaults() {}

	private static void put(String id, HudAnchor anchor, int order, String group) {
		SPECS.put(id, new Spec(anchor, order, false, null, group));
	}

	private static void hidden(String id, HudAnchor anchor, int order, String group) {
		SPECS.put(id, new Spec(anchor, order, true, null, group));
	}

	private static void hidden(String id, HudAnchor anchor, int order, String group, IslandGroup islands) {
		SPECS.put(id, new Spec(anchor, order, true, EnumSet.copyOf(islands.islands()), group));
	}

	private static void hidden(String id, HudAnchor anchor, int order, String group, Island island) {
		SPECS.put(id, new Spec(anchor, order, true, EnumSet.of(island), group));
	}

	/** List for a legacy {@code at(x, y)} position. */
	static HudAnchor anchorFor(float x, float y) {
		if (x <= 0.3f) return LEFT;
		if (x >= 0.7f) return RIGHT;
		return y < 0.45f ? TOP : BOTTOM;
	}

	/** Applies the table entry for the widget, if any. Called by {@link HudManager#register} before the saved state. */
	static void apply(HudWidget w) {
		Spec s = SPECS.get(w.getId());
		if (s == null) {
			if (!GROUPS.containsKey(w.group)) w.group = switch (w.group) {
				case "hud", "scoreboard", "tablist" -> "general";
				case "combat" -> "slayer";
				case "market" -> "economy";
				default -> "misc";
			};
			return;
		}
		w.defaultAnchor = w.anchor = s.anchor();
		w.defaultOrder = w.order = s.order();
		if (s.hidden()) w.defaultEnabled = w.enabled = false;
		if (s.islands() != null && w.defaultIslands == null) w.islands(s.islands());
		w.group = s.group();
	}
}
