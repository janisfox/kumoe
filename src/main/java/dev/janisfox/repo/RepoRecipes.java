package dev.janisfox.repo;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Recipes of the NEU repo: crafting, Forge, NPC shops, mob drops and Kat upgrades. Essence upgrades come from
 * {@link RepoConstants#essenceCosts(String)}. Item ids are in NEU format. Empty until {@link Repo#ready()}.
 *
 * <p>The repo's recipe formats are written from memory; unknown recipe types are skipped, malformed ones are logged
 * at debug level and ignored.
 */
public final class RepoRecipes {
	public static final String COINS = "SKYBLOCK_COIN";
	private static final String[] GRID = {"A1", "A2", "A3", "B1", "B2", "B3", "C1", "C2", "C3"};

	public enum Type { CRAFTING, FORGE, NPC_SHOP, DROP, KAT }

	/** {@code count} units of item {@code id} ({@link #COINS} for coins). */
	public record Ingredient(String id, double count) {}

	/**
	 * One recipe.
	 *
	 * @param type        kind of recipe
	 * @param output      id of the produced item
	 * @param outputCount how many are produced
	 * @param inputs      what it costs (for {@link Type#CRAFTING}: merged grid, for {@link Type#DROP}: empty)
	 * @param coins       extra coin cost (Kat, Forge fees), 0 if none
	 * @param seconds     duration (Forge, Kat), 0 if none
	 * @param source      for drops: the mob name; for shops: the NPC, else empty
	 * @param chance      for drops: the drop chance as written in the repo (e.g. {@code 5%}), else empty
	 * @param grid        for {@link Type#CRAFTING}: the 3x3 grid in row-major order (null = empty slot), else empty
	 */
	public record Recipe(Type type, String output, int outputCount, List<Ingredient> inputs, double coins, long seconds,
		String source, String chance, List<Ingredient> grid) {}

	private static volatile Map<String, List<Recipe>> byOutput = Map.of();
	private static volatile Map<String, List<Recipe>> byInput = Map.of();

	private RepoRecipes() {}

	/** All recipes producing {@code id} (crafting, Forge, shop, drops, Kat). */
	public static List<Recipe> producing(String id) {
		return byOutput.getOrDefault(id, List.of());
	}

	/** Recipes of one type producing {@code id}. */
	public static List<Recipe> producing(String id, Type type) {
		List<Recipe> out = new ArrayList<>();
		for (Recipe r : producing(id)) if (r.type() == type) out.add(r);
		return out;
	}

	/** Recipes that consume {@code id} as an input ("Uses" view). */
	public static List<Recipe> usedIn(String id) {
		return byInput.getOrDefault(id, List.of());
	}

	public static boolean hasRecipe(String id) {
		return byOutput.containsKey(id);
	}

	public static int count() {
		return byOutput.size();
	}

	/** Every recipe producing an item that is a plain item (crafting + Forge), for cost calculation. */
	public static Map<String, List<Recipe>> all() {
		return byOutput;
	}

	// ---------------------------------------------------------------- loading (called by Repo)

	static final class Builder {
		final Map<String, List<Recipe>> out = new HashMap<>();

		void read(JsonObject item) {
			String id = item.has("internalname") ? item.get("internalname").getAsString() : null;
			if (id == null) return;
			if (item.has("recipe") && item.get("recipe").isJsonObject()) crafting(id, item.getAsJsonObject("recipe"));
			if (!item.has("recipes") || !item.get("recipes").isJsonArray()) return;
			for (JsonElement el : item.getAsJsonArray("recipes")) {
				if (!el.isJsonObject()) continue;
				JsonObject r = el.getAsJsonObject();
				String type = r.has("type") ? r.get("type").getAsString() : "crafting";
				String output = r.has("overrideOutputId") ? r.get("overrideOutputId").getAsString() : id;
				switch (type) {
					case "crafting" -> crafting(output, r);
					case "forge" -> forge(output, r);
					case "npc_shop" -> shop(r, string(r, "npc"));
					case "drops" -> drops(id, r);
					case "katgrade" -> kat(r);
					default -> {}
				}
			}
		}

		private void crafting(String output, JsonObject grid) {
			Map<String, Double> merged = new HashMap<>();
			List<Ingredient> cells = new ArrayList<>();
			for (String slot : GRID) {
				Ingredient ing = grid.has(slot) ? ingredient(grid.get(slot).getAsString()) : null;
				cells.add(ing);
				if (ing != null) merged.merge(ing.id(), ing.count(), Double::sum);
			}
			List<Ingredient> inputs = new ArrayList<>();
			merged.forEach((k, v) -> inputs.add(new Ingredient(k, v)));
			if (inputs.isEmpty()) return;
			// An item that lists itself as an ingredient (upgrade recipes) is not a craft.
			for (Ingredient in : inputs) if (in.id().equals(output)) return;
			add(new Recipe(Type.CRAFTING, output, count(grid), List.copyOf(inputs), 0, 0, "", "", java.util.Collections.unmodifiableList(cells)));
		}

		private void forge(String output, JsonObject r) {
			List<Ingredient> inputs = new ArrayList<>();
			if (r.has("inputs") && r.get("inputs").isJsonArray()) {
				for (JsonElement in : r.getAsJsonArray("inputs")) {
					Ingredient ing = ingredient(in.getAsString());
					if (ing != null) inputs.add(ing);
				}
			}
			if (inputs.isEmpty()) return;
			long seconds = r.has("duration") ? r.get("duration").getAsLong() : 0;
			add(new Recipe(Type.FORGE, output, count(r), List.copyOf(inputs), 0, seconds, "", "", List.of()));
		}

		private void shop(JsonObject r, String npc) {
			if (!r.has("cost") || !r.has("result")) return;
			List<Ingredient> cost = new ArrayList<>();
			double coins = 0;
			for (JsonElement c : r.getAsJsonArray("cost")) {
				Ingredient ing = ingredient(c.getAsString());
				if (ing == null) continue;
				if (COINS.equals(ing.id())) coins += ing.count();
				else cost.add(ing);
			}
			Ingredient result = ingredient(r.get("result").getAsString());
			if (result == null || result.count() <= 0) return;
			add(new Recipe(Type.NPC_SHOP, result.id(), (int) Math.max(1, result.count()), List.copyOf(cost), coins, 0,
				npc == null ? "" : npc, "", List.of()));
		}

		/** A mob's drop table: one recipe per dropped item, {@code source} is the mob name. */
		private void drops(String mobId, JsonObject r) {
			if (!r.has("drops") || !r.get("drops").isJsonArray()) return;
			String mob = string(r, "name");
			if (mob == null) mob = mobId;
			for (JsonElement d : r.getAsJsonArray("drops")) {
				if (!d.isJsonObject()) continue;
				JsonObject drop = d.getAsJsonObject();
				String id = string(drop, "id");
				if (id == null) continue;
				Ingredient ing = ingredient(id);
				if (ing == null) continue;
				String chance = string(drop, "chance");
				add(new Recipe(Type.DROP, ing.id(), (int) Math.max(1, ing.count()), List.of(), 0, 0, mob,
					chance == null ? "" : chance, List.of()));
			}
		}

		private void kat(JsonObject r) {
			Ingredient input = r.has("input") ? ingredient(r.get("input").getAsString()) : null;
			Ingredient output = r.has("output") ? ingredient(r.get("output").getAsString()) : null;
			if (input == null || output == null) return;
			List<Ingredient> inputs = new ArrayList<>();
			inputs.add(input);
			if (r.has("items") && r.get("items").isJsonArray()) {
				JsonArray items = r.getAsJsonArray("items");
				for (JsonElement i : items) {
					Ingredient ing = ingredient(i.getAsString());
					if (ing != null) inputs.add(ing);
				}
			}
			double coins = r.has("coins") ? r.get("coins").getAsDouble() : 0;
			long seconds = r.has("time") ? r.get("time").getAsLong() : 0;
			add(new Recipe(Type.KAT, output.id(), 1, List.copyOf(inputs), coins, seconds, "Kat", "", List.of()));
		}

		private void add(Recipe r) {
			out.computeIfAbsent(r.output(), k -> new ArrayList<>()).add(r);
		}

		private static int count(JsonObject r) {
			return r.has("count") ? Math.max(1, r.get("count").getAsInt()) : 1;
		}

		private static String string(JsonObject o, String key) {
			return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
		}
	}

	/** {@code "ENCHANTED_DIAMOND:32"} to an ingredient; empty string to null. Count defaults to 1. */
	static Ingredient ingredient(String s) {
		if (s == null || s.isBlank()) return null;
		int colon = s.lastIndexOf(':');
		if (colon <= 0) return new Ingredient(s, 1);
		try {
			return new Ingredient(s.substring(0, colon), Double.parseDouble(s.substring(colon + 1)));
		} catch (NumberFormatException e) {
			return new Ingredient(s, 1);
		}
	}

	static void install(Builder b) {
		Map<String, List<Recipe>> outMap = new HashMap<>();
		Map<String, List<Recipe>> inMap = new HashMap<>();
		for (Map.Entry<String, List<Recipe>> e : b.out.entrySet()) {
			outMap.put(e.getKey(), List.copyOf(e.getValue()));
			for (Recipe r : e.getValue()) {
				for (Ingredient in : r.inputs()) {
					if (!COINS.equals(in.id())) inMap.computeIfAbsent(in.id(), k -> new ArrayList<>()).add(r);
				}
			}
		}
		inMap.replaceAll((k, v) -> List.copyOf(v));
		byOutput = Map.copyOf(outMap);
		byInput = Map.copyOf(inMap);
	}
}
