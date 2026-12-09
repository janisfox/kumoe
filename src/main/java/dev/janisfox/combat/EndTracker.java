package dev.janisfox.combat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.util.Patterns;

/**
 * Profit trackers for The End: the dragon fight (rare drop lines and defeated dragons) and ender nodes. The chat
 * wording is from memory; fix the patterns in game if a tracker stays empty.
 */
public final class EndTracker {
	// "ENDER NODE! You found 3x Enchanted End Stone!", "ENDER NODE! You found Ender Pearl!"
	private static final Pattern NODE = Patterns.compile("combat.EndTracker.NODE", "^\\s*ENDER NODE!\\s*(?:You (?:found|got|received)\\s+)?(?:(\\d+)x\\s+)?(.+?)!?\\s*$");
	// "RARE DROP! (Aspect of the Dragons)"
	private static final Pattern DROP = Patterns.compile("combat.EndTracker.DROP", 
		"^\\s*(?:RARE|VERY RARE|CRAZY RARE|INSANE) DROP!\\s*\\((.+?)\\)(?: \\(\\+[\\d,.]+% ✯ Magic Find\\))?\\s*$");
	// "The Protector Dragon has been defeated", "Superior Dragon was slain"
	private static final Pattern DRAGON_DOWN = Patterns.compile("combat.EndTracker.DRAGON_DOWN", "(?i)^\\s*.*\\b(\\w+) Dragon (?:has been defeated|was slain|has died).*$");

	private static ProfitTracker nodes;
	private static ProfitTracker dragons;

	private EndTracker() {}

	public static void init() {
		nodes = new ProfitTracker("ender_nodes", "Ender nodes", Category.SLAYER);
		dragons = new ProfitTracker("dragon_fight", "Dragon fight", Category.SLAYER);
		TrackerHud.register(nodes, () -> on() && CombatSettings.END_NODES.get(), 0.02f, 0.5f);
		TrackerHud.register(dragons, () -> on() && CombatSettings.END_DRAGONS.get(), 0.02f, 0.2f);
		ChatHooks.onChat(NODE, EndTracker::onNode);
		ChatHooks.onChat(DROP, EndTracker::onDrop);
		ChatHooks.onChat(DRAGON_DOWN, m -> {
			if (on() && CombatSettings.END_DRAGONS.get()) dragons.addCount("Dragons defeated");
		});
	}

	private static boolean on() {
		return CombatSettings.END.isEnabled() && SkyBlock.isOn(Island.THE_END);
	}

	private static void onNode(Matcher m) {
		if (!on() || !CombatSettings.END_NODES.get()) return;
		nodes.addCount("Nodes mined");
		nodes.addItem(MobNames.itemId(m.group(2)), m.group(1) == null ? 1 : Long.parseLong(m.group(1)));
	}

	private static void onDrop(Matcher m) {
		if (on() && CombatSettings.END_DRAGONS.get()) dragons.addItem(MobNames.itemId(m.group(1)), 1);
	}
}
