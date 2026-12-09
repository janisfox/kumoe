package dev.janisfox.waypoint;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;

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

	static final IntSetting BOX_OPACITY = Settings.register(new IntSetting("waypoints.box_opacity", Category.WAYPOINTS, "Box fill opacity", 25, 0, 100)
		.step(5).format(v -> v + "%").parent(BOX).description("How solid the tint of the waypoint block is. The outline is always drawn."));
	static final DoubleSetting LINE_WIDTH = Settings.register(new DoubleSetting("waypoints.line_width", Category.WAYPOINTS, "Line and outline width", 2.0, 1.0, 6.0, 0.5)
		.format(v -> String.format("%.1f", v)).parent(ENABLED).description("Thickness of box outlines and tracer lines."));
	static final IntSetting TRACER_MAX = Settings.register(new IntSetting("waypoints.tracer_max", Category.WAYPOINTS, "Line cutoff distance", 2000, 20, 2000)
		.step(20).format(v -> v >= 2000 ? "unlimited" : v + " blocks").parent(TRACER)
		.description("No line is drawn to waypoints farther away than this."));

	static final Feature ROUTES = Features.register(new Feature("waypoints.routes", Category.WAYPOINTS, "Routes")
		.description("Ordered waypoint routes: record with /kumoe wp route record, follow with /kumoe wp route follow <name>. Only the next point is shown."));
	static final BoolSetting ROUTE_AUTO = Settings.register(new BoolSetting("waypoints.route_auto", Category.WAYPOINTS, "Advance when reached", true)
		.parent(ROUTES).description("Show the following point once you get close to the current one. Nothing moves you."));
	static final IntSetting ROUTE_RADIUS = Settings.register(new IntSetting("waypoints.route_radius", Category.WAYPOINTS, "Reach distance", 4, 1, 16)
		.format(v -> v + " blocks").parent(ROUTES).description("How close you must get to a route point for it to count as reached."));
	static final IntSetting ROUTE_PREVIEW = Settings.register(new IntSetting("waypoints.route_preview", Category.WAYPOINTS, "Upcoming points shown", 2, 0, 6)
		.format(v -> v == 0 ? "none" : String.valueOf(v)).parent(ROUTES).description("Draw a thin path through this many points after the current one."));
	static final BoolSetting ROUTE_LINE = Settings.register(new BoolSetting("waypoints.route_line", Category.WAYPOINTS, "Line to next point", true)
		.parent(ROUTES).description("Draw a line from your crosshair to the current route point."));
	static final KeybindSetting ROUTE_NEXT_KEY = Settings.register(new KeybindSetting("route_next", "Route: next point", InputConstants.UNKNOWN.getValue())
		.description("Skip to the next point of the followed route."));
	static final KeybindSetting ROUTE_PREV_KEY = Settings.register(new KeybindSetting("route_prev", "Route: previous point", InputConstants.UNKNOWN.getValue())
		.description("Go back to the previous point of the followed route."));
	static final KeybindSetting ROUTE_RECORD_KEY = Settings.register(new KeybindSetting("route_record", "Route: add recording point", InputConstants.UNKNOWN.getValue())
		.description("While recording a route, adds the block you stand on."));

	static final Feature ETHERWARP = Features.register(new Feature("waypoints.etherwarp", Category.WAYPOINTS, "Etherwarp preview")
		.description("While sneaking with an etherwarp item, outline the block the teleport would land on. Shown in a warning color when the spot is not valid."));
	static final IntSetting ETHER_RANGE = Settings.register(new IntSetting("waypoints.ether_range", Category.WAYPOINTS, "Base etherwarp range", 57, 20, 120)
		.format(v -> v + " blocks").parent(ETHERWARP).description("Range of the item without Tuned Transmission. Each Tuned Transmission level adds a block."));
	static final ColorSetting ETHER_VALID = Settings.register(new ColorSetting("waypoints.ether_valid", Category.WAYPOINTS, "Valid target color", 0xFFA78BFA)
		.parent(ETHERWARP).description("Outline color when you can teleport there."));
	static final ColorSetting ETHER_INVALID = Settings.register(new ColorSetting("waypoints.ether_invalid", Category.WAYPOINTS, "Invalid target color", 0xFFE5484D)
		.parent(ETHERWARP).description("Outline color when the target is blocked or out of range."));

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
