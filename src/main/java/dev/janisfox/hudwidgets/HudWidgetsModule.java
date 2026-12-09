package dev.janisfox.hudwidgets;

import dev.janisfox.module.Module;

/**
 * Entry point of the HUD widgets (W2) workstream: coordinates, FPS/ping/TPS, skill XP tracker, ability cooldowns,
 * active effects, pet display and the SkyBlock calendar, plus (W17) mayor overlay, status bars, movable vanilla parts, quiver,
 * pickup log, magical power / soulflow / bits, movement speed, Legion counter, custom text and a to-do list. Each widget is a {@code Feature} under the HUD category with
 * its options as child settings; positions are edited in the HUD editor.
 */
public final class HudWidgetsModule implements Module {
	@Override
	public void init() {
		CoordsWidget.init();
		PerformanceWidget.init();
		SkillXpWidget.init();
		SkillTooltip.init();
		AbilityWidget.init();
		EffectsWidget.init();
		BuffWarnings.init();
		PetWidget.init();
		CalendarWidget.init();
		MayorWidget.init();
		StatusBars.init();
		VanillaHud.init();
		QuiverWidget.init();
		PickupLog.init();
		StatsWidget.init();
		MovementWidgets.init();
		CustomTextWidget.init();
		TodoWidget.init();
	}
}
