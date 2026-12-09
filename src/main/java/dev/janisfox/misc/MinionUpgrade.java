package dev.janisfox.misc;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.Recipes;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Minion upgrade cost in minion tooltips, from the item repo's crafting recipes: the materials for the next tier
 * (without the minion itself) at current market prices, and the total to the highest tier. Hold Shift for the
 * materials of the next tier.
 */
final class MinionUpgrade {
	static final Feature FEATURE = Features.register(new Feature("misc.minion_upgrade", Category.MISC, "Minion upgrade cost")
		.description("Minion tooltips show what the next tier and the highest tier cost in materials at market prices. Shift lists the materials."));

	/** Minion item ids: {@code COBBLESTONE_GENERATOR_7}. */
	private static final Pattern ID = Patterns.compile("misc.MinionUpgrade.ID", "^(.+_GENERATOR)_(\\d+)$");
	private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"};

	private MinionUpgrade() {}

	static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!FEATURE.isEnabled()) return;
			Matcher m = ID.matcher(SkyBlockItem.idOf(stack));
			if (!m.matches() || !dev.janisfox.repo.Repo.ready()) return;
			String base = m.group(1);
			int tier = Integer.parseInt(m.group(2));
			RepoRecipes.Recipe next = recipe(base, tier + 1);
			if (next == null) {
				if (RepoItems.get(base + "_" + (tier + 1)) == null) lines.add(Component.literal("§7Highest tier"));
				return;
			}
			double cost = cost(next, base);
			lines.add(Component.literal("§7Upgrade to " + roman(tier + 1) + ": " + (cost > 0 ? "§6" + TextUtil.formatCoinsShort(cost) : "§8unknown")));
			int top = tier + 1;
			double total = cost;
			while (true) {
				RepoRecipes.Recipe r = recipe(base, top + 1);
				if (r == null) break;
				double c = cost(r, base);
				total = c > 0 && total > 0 ? total + c : 0;
				top++;
			}
			if (top > tier + 1) {
				lines.add(Component.literal("§7Up to " + roman(top) + ": " + (total > 0 ? "§6" + TextUtil.formatCoinsShort(total) : "§8unknown")));
			}
			if (net.minecraft.client.Minecraft.getInstance().hasShiftDown()) {
				for (RepoRecipes.Ingredient in : materials(next, base)) {
					lines.add(Component.literal("§8 " + fmt(in.count()) + "x §7" + TextUtil.strip(RepoItems.displayName(in.id()))));
				}
			}
		});
	}

	private static RepoRecipes.Recipe recipe(String base, int tier) {
		List<RepoRecipes.Recipe> list = RepoRecipes.producing(base + "_" + tier, RepoRecipes.Type.CRAFTING);
		return list.isEmpty() ? null : list.getFirst();
	}

	/** Inputs of an upgrade recipe without the lower tier minion. */
	private static List<RepoRecipes.Ingredient> materials(RepoRecipes.Recipe r, String base) {
		List<RepoRecipes.Ingredient> out = new ArrayList<>();
		for (RepoRecipes.Ingredient in : r.inputs()) if (!in.id().startsWith(base + "_")) out.add(in);
		return out;
	}

	/** Market cost of the materials, or 0 if one of them has no price. */
	private static double cost(RepoRecipes.Recipe r, String base) {
		double sum = 0;
		for (RepoRecipes.Ingredient in : materials(r, base)) {
			Double unit = Recipes.buyPrice(in.id());
			if (unit == null || unit <= 0) unit = Recipes.craftCost(in.id());
			if (unit == null || unit <= 0) return 0;
			sum += unit * in.count();
		}
		return sum;
	}

	private static String roman(int n) {
		return n > 0 && n < ROMAN.length ? ROMAN[n] : String.valueOf(n);
	}

	private static String fmt(double n) {
		return n == Math.rint(n) ? String.valueOf((long) n) : String.valueOf(n);
	}
}
