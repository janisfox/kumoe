package dev.janisfox.combat;

import dev.janisfox.module.Module;

/**
 * Entry point of the Combat (W21) workstream: deployables, ghost tracker, bestiary, The End trackers and Spider's Den
 * timers. The slayer boss helpers live in {@code dev.janisfox.slayer}. Mixins go in {@code dev.janisfox.mixin.combat}.
 */
public final class CombatModule implements Module {
	@Override
	public void init() {
		CombatSettings.init();
		Deployables.init();
		GhostTracker.init();
		Bestiary.init();
		EndTracker.init();
		SpidersDen.init();
	}
}
