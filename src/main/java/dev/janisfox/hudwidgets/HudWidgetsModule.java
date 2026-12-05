package dev.janisfox.hudwidgets;

import dev.janisfox.module.Module;

/**
 * Entry point of the HUD widgets (W2) workstream: coordinates, FPS/ping/TPS, skill XP tracker, ability cooldowns,
 * active effects, pet display and the SkyBlock calendar. Each widget is a {@code Feature} under the HUD category with
 * its options as child settings; positions are edited in the HUD editor.
 */
public final class HudWidgetsModule implements Module {
	@Override
	public void init() {
		CoordsWidget.init();
		PerformanceWidget.init();
		SkillXpWidget.init();
		AbilityWidget.init();
		EffectsWidget.init();
		PetWidget.init();
		CalendarWidget.init();
	}
}
