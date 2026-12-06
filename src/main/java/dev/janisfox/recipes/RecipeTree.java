package dev.janisfox.recipes;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.janisfox.price.Recipes;
import dev.janisfox.repo.RepoRecipes;

/**
 * Expands a craft into its recipe tree: every craftable ingredient is replaced by its own recipe (crafting first,
 * Forge second) until only raw materials are left, and the raw totals are priced at market.
 */
public final class RecipeTree {
	private static final int MAX_DEPTH = 8;

	/**
	 * One node: {@code amount} units of {@code id}; {@code crafts} is how many times the recipe runs; children are
	 * empty for raw materials.
	 */
	public record Node(String id, double amount, int crafts, List<Node> children) {
		public boolean raw() {
			return children.isEmpty();
		}
	}

	/** Result: the tree, the raw material totals and their cost (unknown prices count as 0, listed in {@code unpriced}). */
	public record Result(Node root, Map<String, Double> raw, double cost, List<String> unpriced) {}

	private RecipeTree() {}

	public static Result build(String id, double amount) {
		Node root = node(id, Math.max(1, amount), 0, new HashSet<>());
		Map<String, Double> raw = new LinkedHashMap<>();
		collect(root, raw);
		double cost = 0;
		List<String> unpriced = new ArrayList<>();
		for (Map.Entry<String, Double> e : raw.entrySet()) {
			if (RepoRecipes.COINS.equals(e.getKey())) {
				cost += e.getValue();
				continue;
			}
			Double price = Recipes.buyPrice(e.getKey());
			if (price == null) unpriced.add(e.getKey());
			else cost += price * e.getValue();
		}
		return new Result(root, raw, cost, unpriced);
	}

	/** The recipe the tree expands an item with, or null if it is a raw material. */
	public static RepoRecipes.Recipe recipeOf(String id) {
		RepoRecipes.Recipe best = null;
		for (RepoRecipes.Recipe r : RepoRecipes.producing(id)) {
			if (r.type() != RepoRecipes.Type.CRAFTING && r.type() != RepoRecipes.Type.FORGE) continue;
			if (best == null || (best.type() == RepoRecipes.Type.FORGE && r.type() == RepoRecipes.Type.CRAFTING)) best = r;
		}
		return best;
	}

	private static Node node(String id, double amount, int depth, Set<String> visiting) {
		RepoRecipes.Recipe r = depth >= MAX_DEPTH || RepoRecipes.COINS.equals(id) ? null : recipeOf(id);
		if (r == null || !visiting.add(id)) return new Node(id, amount, 0, List.of());
		int crafts = (int) Math.ceil(amount / Math.max(1, r.outputCount()));
		List<Node> children = new ArrayList<>();
		for (RepoRecipes.Ingredient in : r.inputs()) children.add(node(in.id(), in.count() * crafts, depth + 1, visiting));
		if (r.coins() > 0) children.add(new Node(RepoRecipes.COINS, r.coins() * crafts, 0, List.of()));
		visiting.remove(id);
		return new Node(id, amount, crafts, List.copyOf(children));
	}

	private static void collect(Node n, Map<String, Double> raw) {
		if (n.raw()) raw.merge(n.id(), n.amount(), Double::sum);
		else for (Node c : n.children()) collect(c, raw);
	}
}
