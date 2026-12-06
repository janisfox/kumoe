package dev.janisfox.recipes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.HudWidget;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Craft helper: pick an item and an amount, and a HUD lists the raw materials you are still missing, counting your
 * inventory and the remembered sacks ({@link StorageCache#sack}). Purely informational.
 */
public final class CraftHelper {
	private static String target = "";
	private static int amount = 1;
	private static RecipeTree.Result tree;
	private static HudWidget hud;

	private CraftHelper() {}

	public static void init() {
		hud = TextHud.of("recipes.craft_helper", "Craft helper", CraftHelper::lines)
			.title("Craft helper")
			.refreshTicks(20)
			.at(0.02f, 0.45f)
			.showWhen(() -> RecipesModule.CRAFT_HELPER.isEnabled() && !target.isEmpty() && SkyBlock.inSkyBlock())
			.register();
	}

	public static boolean active() {
		return !target.isEmpty();
	}

	/** Sets the craft target (amount 1 or more) and recomputes the material list. */
	public static void set(String id, int count) {
		target = id;
		amount = Math.max(1, count);
		tree = RecipeTree.build(id, amount);
	}

	public static void clear() {
		target = "";
		tree = null;
	}

	private static List<Component> lines() {
		if (target.isEmpty() || tree == null) return List.of();
		Theme t = Theme.current;
		Map<String, Long> have = inventory();
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(amount + "x " + RepoItems.displayName(target)).withColor(t.text() & 0xFFFFFF));
		int missing = 0;
		for (Map.Entry<String, Double> e : tree.raw().entrySet()) {
			if (RepoRecipes.COINS.equals(e.getKey())) continue;
			long owned = have.getOrDefault(e.getKey(), 0L) + StorageCache.sack(e.getKey());
			double need = e.getValue();
			boolean done = owned >= need;
			if (!done) missing++;
			int color = done ? t.success() : t.danger();
			String line = (done ? "✔ " : "✘ ") + RepoItems.displayName(e.getKey()) + "  "
				+ TextUtil.formatCoinsShort(Math.min(owned, need)) + "/" + TextUtil.formatCoinsShort(need);
			out.add(Component.literal(line).withColor(color & 0xFFFFFF));
		}
		if (missing == 0) out.add(Component.literal("You have everything.").withColor(t.success() & 0xFFFFFF));
		else if (tree.cost() > 0) out.add(Component.literal("Total cost " + TextUtil.formatCoinsShort(tree.cost())).withColor(t.textMuted() & 0xFFFFFF));
		return out;
	}

	/** SkyBlock id to count over the player's inventory. */
	private static Map<String, Long> inventory() {
		Map<String, Long> map = new HashMap<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return map;
		Inventory inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String id = RecipeItems.idOf(s);
			if (id.isEmpty()) id = SkyBlockItem.idOf(s);
			if (!id.isEmpty()) map.merge(id, (long) s.getCount(), Long::sum);
		}
		return map;
	}
}
