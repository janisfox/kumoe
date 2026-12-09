package dev.janisfox.dungeons.secrets;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;

/** Features and settings of the secret waypoints and routes (W18a). */
public final class SecretSettings {
	public static final Feature SECRET_WAYPOINTS = Features.register(new Feature("dungeons.secret_waypoints", Category.DUNGEONS, "Secret waypoints")
		.description("Shows the secrets you recorded for the room you are in, even when it is turned or placed elsewhere. "
			+ "Rooms are recognised from the blocks in the room; there is no built-in secret list, record your own with /kumoe secrets."));
	public static final BoolSetting HIDE_NEAR = Settings.register(
		new BoolSetting("dungeons.secret_waypoints.hide_near", Category.DUNGEONS, "Hide when reached", true)
			.description("A waypoint disappears once you stand next to it (until you re-enter the room).").parent(SECRET_WAYPOINTS));
	public static final IntSetting HIDE_RADIUS = Settings.register(
		new IntSetting("dungeons.secret_waypoints.radius", Category.DUNGEONS, "Reach distance", 3, 1, 6)
			.description("Blocks. Also how close you have to be to advance a route.").parent(SECRET_WAYPOINTS));
	public static final BoolSetting THROUGH_WALLS = Settings.register(
		new BoolSetting("dungeons.secret_waypoints.walls", Category.DUNGEONS, "Show through walls", true)
			.description("Route lines are drawn through walls.").parent(SECRET_WAYPOINTS));

	public static final BoolSetting FAIRY = Settings.register(
		new BoolSetting("dungeons.secret_waypoints.fairy", Category.DUNGEONS, "Fairy soul waypoints", true)
			.description("Also mark the fairy soul in fairy rooms.").parent(SECRET_WAYPOINTS));

	public static final BoolSetting COMMUNITY = Settings.register(
		new BoolSetting("dungeons.secret_waypoints.community", Category.DUNGEONS, "Community room secrets", true)
			.description("Also shows the secrets of the room from the public Skyblocker room data, downloaded at runtime "
				+ "(see Download community data in General). Your own recorded secrets are shown as well.").parent(SECRET_WAYPOINTS));

	public static final Feature ROUTES = Features.register(new Feature("dungeons.secret_routes", Category.DUNGEONS, "Secret routes")
		.description("Draws the recorded route of the room as lines between numbered points and highlights the next one. "
			+ "Only displayed, nothing moves or aims for you."));

	public static final KeybindSetting KEY_ADD = Settings.register(
		new KeybindSetting("dungeon_secret_add", "Record secret at crosshair", InputConstants.UNKNOWN.getValue())
			.description("Adds a secret of the last used type where you look (or where you stand) to the current room."));
	public static final KeybindSetting KEY_POINT = Settings.register(
		new KeybindSetting("dungeon_route_point", "Record route point", InputConstants.UNKNOWN.getValue())
			.description("Adds the block you stand on to the route being recorded."));

	private SecretSettings() {}

	/** Forces the registrations above; call before the config loads. */
	public static void init() {}
}
