package dev.janisfox.waypoint;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and settings of the Waypoints category. Load this class from {@code WaypointModule.init()}. */
final class WaypointSettings {
	static final Feature ENABLED = Features.register(new Feature("waypoints.enabled", Category.WAYPOINTS, "Show waypoints")
		.description("Draw your saved waypoints of the current island in the world."));
	static final Feature BEAM = Features.register(new Feature("waypoints.beam", Category.WAYPOINTS, "Beacon beam")
		.parent(ENABLED).description("A tall beam above each waypoint so you can find it from afar."));
	static final Feature BOX = Features.register(new Feature("waypoints.box", Category.WAYPOINTS, "Block box")
		.parent(ENABLED).description("Outline and tint the waypoint block."));
	static final Feature LABEL = Features.register(new Feature("waypoints.label", Category.WAYPOINTS, "Name and distance label")
		.parent(ENABLED).description("Floating label with the waypoint name and the distance to it."));
	static final Feature TRACER = Features.register(new Feature("waypoints.tracer", Category.WAYPOINTS, "Line to waypoint")
		.parent(ENABLED).defaultEnabled(false).description("Draw a line from your crosshair to each waypoint."));

	static final IntSetting MAX_DISTANCE = Settings.register(new IntSetting("waypoints.max_distance", Category.WAYPOINTS, "Max render distance", 1000, 50, 2000)
		.step(50).format(v -> v >= 2000 ? "unlimited" : v + " blocks").parent(ENABLED)
		.description("Waypoints farther away than this are not drawn."));
	static final IntSetting HIDE_CLOSE = Settings.register(new IntSetting("waypoints.hide_close", Category.WAYPOINTS, "Hide when closer than", 3, 0, 32)
		.format(v -> v == 0 ? "never" : v + " blocks").parent(ENABLED)
		.description("Hide the beam and label when you are this close to a waypoint."));
	static final DoubleSetting LABEL_SCALE = Settings.register(new DoubleSetting("waypoints.label_scale", Category.WAYPOINTS, "Label scale", 1.0, 0.5, 3.0, 0.1)
		.format(v -> String.format("%.1fx", v)).parent(LABEL)
		.description("Size of waypoint labels on screen."));
	static final BoolSetting LABEL_BACKGROUND = Settings.register(new BoolSetting("waypoints.label_background", Category.WAYPOINTS, "Label background", true)
		.parent(LABEL).description("Dark plate behind the label text."));
	static final BoolSetting THROUGH_WALLS = Settings.register(new BoolSetting("waypoints.through_walls", Category.WAYPOINTS, "Show through walls", true)
		.parent(ENABLED).description("Draw boxes, labels and lines even when terrain is in the way. Beams are always hidden by terrain."));
	static final ColorSetting DEFAULT_COLOR = Settings.register(new ColorSetting("waypoints.default_color", Category.WAYPOINTS, "Default color", 0xFFA78BFA)
		.description("Color of new waypoints."));

	static final Feature CHAT = Features.register(new Feature("waypoints.chat", Category.WAYPOINTS, "Chat coordinates")
		.description("Turn coordinates shared in party, guild, co-op and public chat into temporary waypoints named after the sender."));
	static final IntSetting EXPIRE_MINUTES = Settings.register(new IntSetting("waypoints.expire_minutes", Category.WAYPOINTS, "Shared waypoint lifetime", 5, 1, 60)
		.format(v -> v + " min").parent(CHAT)
		.description("Waypoints created from chat disappear after this long."));
	static final BoolSetting CHAT_MESSAGE = Settings.register(new BoolSetting("waypoints.chat_message", Category.WAYPOINTS, "Announce in chat", true)
		.parent(CHAT).description("Print a clickable line when a waypoint is added from chat."));

	static final Feature CRYSTAL_HOLLOWS = Features.register(new Feature("waypoints.crystal_hollows", Category.WAYPOINTS, "Crystal Hollows locations")
		.description("Name shared coordinates after Crystal Hollows locations (Jungle Temple, Mines of Divan, ...). Those waypoints are cleared when you join a new lobby unless pinned."));
	static final BoolSetting CH_AUTO = Settings.register(new BoolSetting("waypoints.ch_auto", Category.WAYPOINTS, "Add visited locations", true)
		.parent(CRYSTAL_HOLLOWS).description("Add a waypoint when you enter a named Crystal Hollows location."));

	static final ActionSetting OPEN_MANAGER = Settings.register(new ActionSetting("waypoints.open_manager", Category.WAYPOINTS,
		"Waypoint manager", "Open waypoint manager", () -> WaypointScreen.open(null))
		.description("Add, rename, recolor, hide and delete waypoints."));

	private WaypointSettings() {}

	static void init() {}
}
