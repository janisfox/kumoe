package dev.janisfox.dungeons.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.repo.RemoteData;

/**
 * Room names, types and secret counts by room core hash (Odin's {@code rooms.json}) and the secret positions of a
 * room (Skyblocker's per-room files). Both are downloaded at runtime through {@link RemoteData}, nothing is shipped.
 */
public final class RoomData {
	/** One entry of rooms.json. {@code cores} are the core hashes of all cells of the room. */
	public record Info(String name, String type, int[] cores, int crypts, int maxSecrets, String shape) {}

	/** A secret of a room, in the room's own frame (see {@link RoomInfo.Located#toWorld}). */
	public record Secret(String category, String name, int x, int y, int z) {}

	private static final String ODIN_ROOMS = "src/main/resources/assets/odin/rooms.json";
	private static final String SECRET_DIR = "src/main/resources/assets/skyblocker/dungeons/catacombs/";

	/**
	 * Rooms whose name in Odin's list differs from the file name (without {@code .json}) Skyblocker uses; the file
	 * name is {@code <slug>-<secrets>}. Matched by shape and secret count; rooms without a clear counterpart
	 * (Criss-Cross, Pirate, Staircase, Three Floors, Vinny 8 Ball, Redstone Crypt) are left out.
	 */
	private static final Map<String, String> FILE_ALIASES = Map.ofEntries(
		Map.entry("Dino Site", "dino-dig-site-4"), Map.entry("Withermancer", "withermancers-4"),
		Map.entry("Rare Carpets", "carpets-1"), Map.entry("Rare Overgrown", "overgrown-3"),
		Map.entry("Rare Pillars", "pillars-1"), Map.entry("Silver Sword", "silvers-sword-1"),
		Map.entry("Small Waterfall", "waterfall-2"), Map.entry("Rail Track", "mini-rail-track-3"),
		Map.entry("Lava Pit", "lava-pool-3"), Map.entry("Supertall", "super-tall-6"),
		Map.entry("Mines", "mithril-cave-10"), Map.entry("Rails", "rail-track-9"), Map.entry("Pipes", "sewer-7"));

	private static volatile Map<Integer, Info> byCore = Map.of();
	private static final Map<String, List<Secret>> SECRETS = new HashMap<>();
	private static final Set<String> REQUESTED = new HashSet<>();
	/** Bumped whenever new data arrived. */
	static volatile int version;
	private static boolean inited;

	private RoomData() {}

	public static void init() {
		if (inited) return;
		inited = true;
		RemoteData.json(RemoteData.Source.ODIN, ODIN_ROOMS, RoomData::loadRooms);
	}

	public static int version() {
		return version;
	}

	static Info byCore(int core) {
		return byCore.get(core);
	}

	private static void loadRooms(JsonElement json) {
		Map<Integer, Info> map = new HashMap<>();
		for (JsonElement e : json.getAsJsonArray()) {
			JsonObject o = e.getAsJsonObject();
			JsonArray cs = o.getAsJsonArray("cores");
			int[] cores = new int[cs.size()];
			for (int i = 0; i < cores.length; i++) cores[i] = cs.get(i).getAsInt();
			Info info = new Info(o.get("name").getAsString(), o.get("type").getAsString(), cores,
				o.has("crypts") ? o.get("crypts").getAsInt() : 0, o.has("maxSecrets") ? o.get("maxSecrets").getAsInt() : 0,
				o.has("shape") ? o.get("shape").getAsString() : "1x1");
			for (int c : cores) map.put(c, info);
		}
		byCore = map;
		version++;
	}

	/** Secrets of the room (empty until downloaded; the download is requested on the first call). */
	public static List<Secret> secrets(Info info) {
		if (info == null || !(info.type().equals("NORMAL") || info.type().equals("RARE"))) return List.of();
		if (REQUESTED.add(info.name())) {
			String dir = switch (info.shape()) {
				case "L" -> "l-shape";
				default -> info.shape();
			};
			String stem = FILE_ALIASES.get(info.name());
			if (stem == null) {
				String slug = info.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
				stem = slug + "-" + info.maxSecrets();
			}
			String name = info.name();
			RemoteData.json(RemoteData.Source.SKYBLOCKER, SECRET_DIR + dir + "/" + stem + ".json",
				json -> loadSecrets(name, json));
		}
		List<Secret> l = SECRETS.get(info.name());
		return l == null ? List.of() : l;
	}

	private static void loadSecrets(String room, JsonElement json) {
		List<Secret> out = new ArrayList<>();
		JsonElement arr = json.getAsJsonObject().get("secrets");
		if (arr != null && arr.isJsonArray()) {
			for (JsonElement e : arr.getAsJsonArray()) {
				JsonObject o = e.getAsJsonObject();
				out.add(new Secret(o.has("category") ? o.get("category").getAsString() : "default",
					o.has("secretName") ? o.get("secretName").getAsString() : "",
					o.get("x").getAsInt(), o.get("y").getAsInt(), o.get("z").getAsInt()));
			}
		}
		SECRETS.put(room, out);
		version++;
	}
}
