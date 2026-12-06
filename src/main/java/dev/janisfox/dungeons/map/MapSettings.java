package dev.janisfox.dungeons.map;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;

/** Features and settings of the dungeon map (W18a). */
public final class MapSettings {
	public static final Feature MAP = Features.register(new Feature("dungeons.map", Category.DUNGEONS, "Dungeon map")
		.description("Redraws the dungeon map as a movable HUD: rooms, doors, checkmarks, player heads, the current room and run info. "
			+ "Reads the map item and the world only; it never touches anything."));
	public static final BoolSetting HEADS = Settings.register(
		new BoolSetting("dungeons.map.heads", Category.DUNGEONS, "Player heads", true)
			.description("Draw the heads of your party members on the map.").parent(MAP));
	public static final BoolSetting MARKS = Settings.register(
		new BoolSetting("dungeons.map.marks", Category.DUNGEONS, "Room checkmarks", true)
			.description("Show cleared, secrets-done and failed marks on rooms.").parent(MAP));
	public static final BoolSetting DOORS = Settings.register(
		new BoolSetting("dungeons.map.doors", Category.DUNGEONS, "Doors", true)
			.description("Draw doors between rooms (wither and blood doors in their own tint).").parent(MAP));
	public static final BoolSetting INFO = Settings.register(
		new BoolSetting("dungeons.map.info", Category.DUNGEONS, "Run info below the map", true)
			.description("Room name, secrets in this room, score, secrets percent, crypts, deaths and mimic.").parent(MAP));

	public static final BoolSetting ROOM_SECRETS = Settings.register(
		new BoolSetting("dungeons.map.room_secrets", Category.DUNGEONS, "Secret count on rooms", true)
			.description("Shows how many secrets a room has (from the community room list, downloaded at runtime) in the room, "
				+ "and the room name in the info lines.").parent(MAP));

	private MapSettings() {}

	/** Forces the registrations above; call before the config loads. */
	public static void init() {}
}
