package dev.janisfox.waypoint;

import dev.janisfox.module.Module;

/**
 * Entry point of the Waypoints (W4) workstream: generic per-island waypoints with a manager screen, commands,
 * import/export, chat shared coordinates and Crystal Hollows locations. Drawing goes through
 * {@link dev.janisfox.render.WorldRender}.
 */
public final class WaypointModule implements Module {
	@Override
	public void init() {
		WaypointSettings.init();
		WaypointRenderer.init();
		WaypointCommands.init();
		ChatWaypoints.init();
		CrystalHollows.init();
		EtherwarpPreview.init();
		RouteControls.init();
	}
}
