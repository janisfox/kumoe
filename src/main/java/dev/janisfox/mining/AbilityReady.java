package dev.janisfox.mining;

import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;

/**
 * Title when a pickaxe or drill ability is ready again ("Mining Speed Boost is now available!", "Pickobulus is now
 * available!"). Display only.
 */
final class AbilityReady {
	static final Feature FEATURE = Features.register(new Feature("mining.ability_ready", Category.MINING, "Ability ready alert")
		.description("Big title when your mining ability (Mining Speed Boost, Pickobulus, ...) is ready again."));

	/** Chat: {@code "Mining Speed Boost is now available!"}. Ability names are one to four words. */
	private static final Pattern READY = Patterns.compile("mining.AbilityReady.READY", "^((?:[A-Z][\\w']*)(?: [A-Z][\\w']*){0,3}) is now available!$");

	private AbilityReady() {}

	static void init() {
		ChatHooks.onChat(READY, m -> {
			if (FEATURE.isEnabled() && SkyBlock.inSkyBlock()) Notify.title(m.group(1).toUpperCase(java.util.Locale.ROOT), "ready", true);
		});
	}
}
