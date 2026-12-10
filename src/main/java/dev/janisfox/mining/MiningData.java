package dev.janisfox.mining;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Parsed {@code data/mining/fetchur.json} and {@code data/mining/block_strength.json} (Kumoe data repo). No Minecraft
 * classes, so it can be tested.
 */
public final class MiningData {
	private MiningData() {}

	/** One of Fetchur's requests. */
	public record FetchurItem(String name, int amount, List<String> alternatives, String hint) {
		/** "20x Yellow Stained Glass", "1x Cheap Coffee (or Decent Coffee, Black Coffee)". */
		public String label() {
			return amount + "x " + name + (alternatives.isEmpty() ? "" : " (or " + String.join(", ", alternatives) + ")");
		}
	}

	public static List<FetchurItem> parseFetchur(JsonElement json) {
		List<FetchurItem> out = new ArrayList<>();
		for (JsonElement e : json.getAsJsonObject().getAsJsonArray("items")) {
			JsonObject o = e.getAsJsonObject();
			out.add(new FetchurItem(o.get("name").getAsString(), o.get("amount").getAsInt(), strings(o.getAsJsonArray("alternatives")),
				o.has("hint") ? o.get("hint").getAsString() : ""));
		}
		if (out.isEmpty()) throw new IllegalArgumentException("no Fetchur items");
		return out;
	}

	/** Fetchur's request on {@code serverDate} (a date in Hypixel server time, US Eastern): the list restarts every month. */
	public static FetchurItem fetchurOn(List<FetchurItem> items, LocalDate serverDate) {
		return items.get((serverDate.getDayOfMonth() - 1) % items.size());
	}

	/** A mining block. {@code islands} empty means anywhere; ids are Minecraft block ids such as {@code minecraft:packed_ice}. */
	public record Block(String name, int strength, List<String> blockIds, List<String> islands, boolean ore, boolean unconfirmed) {
		/** Mining ticks at {@code speed}: 1 when instant, otherwise round(strength * 30 / speed), at least 4. */
		public int ticks(double speed) {
			if (speed <= 0) return -1;
			if (speed >= instantSpeed()) return 1;
			return (int) Math.max(4, Math.round(strength * 30.0 / speed));
		}

		/** Mining speed at which the 4-tick softcap is reached. */
		public int softcapSpeed() {
			return (int) Math.ceil(20.0 / 3.0 * strength);
		}

		/** Mining speed for an instant (1 tick) break: 30x strength, 60x for ores. */
		public int instantSpeed() {
			return strength * (ore ? 60 : 30);
		}
	}

	public static List<Block> parseBlocks(JsonElement json) {
		JsonObject root = json.getAsJsonObject();
		List<String> ores = root.has("ores") ? strings(root.getAsJsonArray("ores")) : List.of();
		List<Block> out = new ArrayList<>();
		for (JsonElement e : root.getAsJsonArray("blocks")) {
			JsonObject o = e.getAsJsonObject();
			String name = o.get("name").getAsString();
			out.add(new Block(name, o.get("strength").getAsInt(), strings(o.getAsJsonArray("blocks")),
				o.has("islands") ? strings(o.getAsJsonArray("islands")) : List.of(), ores.contains(name),
				o.has("confirm") && o.get("confirm").getAsBoolean()));
		}
		return out;
	}

	/**
	 * Blocks a Minecraft block id stands for on {@code island} (an {@code Island} enum name). Several when the data
	 * can't tell them apart, such as blue glass in the Glacite Tunnels (Sapphire or Aquamarine).
	 */
	public static List<Block> lookup(List<Block> blocks, String blockId, String island) {
		List<Block> out = new ArrayList<>();
		for (Block b : blocks) {
			if (b.blockIds().contains(blockId) && (b.islands().isEmpty() || b.islands().contains(island))) out.add(b);
		}
		return out;
	}

	private static List<String> strings(JsonArray array) {
		List<String> out = new ArrayList<>();
		if (array != null) for (JsonElement e : array) out.add(e.getAsString());
		return out;
	}
}
