package dev.janisfox.slayer;

import dev.janisfox.module.Module;

/**
 * Entry point of the Slayer and combat (W8) workstream:
 * <ul>
 *   <li>{@link SlayerQuest}: scoreboard quest HUD and boss spawn alert</li>
 *   <li>{@link SlayerProfit}: cost and drop tracker, {@code /kumoe slayer reset|stats}</li>
 *   <li>{@link MobHighlight}: client-side glow for starred mobs, minibosses and the own boss</li>
 *   <li>{@link DamageSplash}: compact or hide damage numbers</li>
 * </ul>
 */
public final class SlayerModule implements Module {
	@Override
	public void init() {
		SlayerSettings.init();
		BossSettings.init();
		OwnBoss.init();
		BossHud.init();
		BossHelpers.init();
		SlayerProfit.init();
		SlayerQuest.init();
		MobHighlight.init();
		DamageSplash.init();
		DpsMeter.init();
	}
}
