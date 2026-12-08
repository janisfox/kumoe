package dev.janisfox.recipes;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.price.Recipes;
import dev.janisfox.repo.RepoConstants;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.repo.RepoRecipes;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Recipe and "Uses" screen with one page type per recipe kind: crafting grid, Forge, NPC shop, mob drops, Kat
 * upgrades, essence upgrades, reforge stones and the recipe tree. Clicking any ingredient opens its own recipe;
 * Back walks the history.
 */
public final class RecipeScreen extends UIScreen {
	private static final int W = 340;

	private record Page(String label, Supplier<UIComponent<?>> view) {}
	private record Entry(String id, boolean uses) {}

	private static final Deque<Entry> HISTORY = new ArrayDeque<>();

	private String id;
	private boolean uses;
	private int pageIndex;
	private int treeAmount = 1;
	private boolean dirty;
	private List<Page> pages = List.of();

	private RecipeScreen(String id, boolean uses) {
		super(Component.literal("Recipes"), null);
		this.id = id;
		this.uses = uses;
	}

	/** Opens the recipe (or the "Uses" view) of {@code id} on the client thread. */
	public static void open(String id, boolean uses) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (mc.gui.screen() instanceof RecipeScreen cur) {
				HISTORY.push(new Entry(cur.id, cur.uses));
				cur.go(id, uses);
			} else {
				HISTORY.clear();
				mc.gui.setScreen(new RecipeScreen(id, uses));
			}
		});
	}

	private void go(String newId, boolean newUses) {
		id = newId;
		uses = newUses;
		pageIndex = 0;
		treeAmount = 1;
		dirty = true;
	}

	@Override
	protected UIComponent<?> build() {
		dirty = false;
		pages = uses ? usesPages() : recipePages();
		pageIndex = Math.clamp(pageIndex, 0, Math.max(0, pages.size() - 1));
		Theme t = Theme.current;
		RepoItems.Item item = RepoItems.get(id);

		// header: the item, its name in rarity color and type line, and the Recipe / Uses switch
		Box names = Box.column().gap(2);
		names.add(new Label(item == null ? Component.literal(RepoItems.displayName(id))
			: dev.janisfox.profile.ItemDecoder.legacy(item.rawName())).ellipsis().fill());
		String type = item == null ? "" : item.typeLine();
		names.add(new Label(type.isEmpty() ? Component.literal(id) : dev.janisfox.profile.ItemDecoder.legacy(item.lore().getLast()))
			.ellipsis().color(() -> Theme.current.textMuted()).fill());
		Box header = Box.row().gap(8);
		header.add(new ItemSlot(RecipeItems.stack(id)).size(26, 26));
		header.add(names.fill());
		header.add(segment("Recipe", !uses, () -> setUses(false)));
		header.add(segment("Uses", uses, () -> setUses(true)));

		// page bar: arrows, the page name (cut to fit, never wraps into the arrows) and a fixed counter
		Box nav = Box.row().gap(4);
		if (pages.size() > 1) {
			nav.add(new Button("<", b -> {
				pageIndex = Math.max(0, pageIndex - 1);
				dirty = true;
			}).size(16, 16).enabled(pageIndex > 0));
		}
		nav.add(new Label(() -> Component.literal(pages.isEmpty() ? (uses ? "No uses" : "No recipe") : pages.get(pageIndex).label()))
			.ellipsis().color(() -> Theme.current.accent()).fill());
		if (pages.size() > 1) {
			String counter = (pageIndex + 1) + " / " + pages.size();
			nav.add(new Label(counter).color(() -> Theme.current.textMuted()));
			nav.add(new Button(">", b -> {
				pageIndex = Math.min(pages.size() - 1, pageIndex + 1);
				dirty = true;
			}).size(16, 16).enabled(pageIndex < pages.size() - 1));
		}

		Box body = Box.column().gap(4).padding(6).size(W - 16, 176).background(Colors.withAlpha(t.background(), 0x60));
		if (pages.isEmpty()) {
			body.add(new Label(uses ? "Nothing uses this item." : "No recipe known for this item.").color(t.textMuted()));
		} else {
			body.add(pages.get(pageIndex).view().get());
		}

		// footer: history, amount and the craft helper
		Box footer = Box.row().gap(4);
		footer.add(new Button("< Back", b -> {
			Entry e = HISTORY.poll();
			if (e != null) go(e.id(), e.uses());
		}).size(46, 16).enabled(!HISTORY.isEmpty()));
		footer.add(new Spacer(0, 16).fill());
		footer.add(new Label("Amount").color(() -> Theme.current.textMuted()));
		footer.add(new Button("-", b -> {
			treeAmount = Math.max(1, treeAmount - (Minecraft.getInstance().hasShiftDown() ? 10 : 1));
			dirty = true;
		}).size(14, 16));
		footer.add(new Label(() -> Component.literal(String.valueOf(treeAmount))).centered().width(22).color(() -> Theme.current.text()));
		footer.add(new Button("+", b -> {
			treeAmount += Minecraft.getInstance().hasShiftDown() ? 10 : 1;
			dirty = true;
		}).size(14, 16).tooltip("Amount for the tree and the craft helper (Shift: 10)."));
		if (CraftHelper.active()) footer.add(new Button("Clear", b -> {
			CraftHelper.clear();
			dirty = true;
		}).size(36, 16).tooltip("Stop showing the craft helper."));
		footer.add(new Button("Craft helper", b -> {
			CraftHelper.set(id, treeAmount);
			dev.janisfox.ui.Notify.toast("Craft helper", treeAmount + "x " + RepoItems.displayName(id));
		}).accent().size(74, 16).enabled(RecipeTree.recipeOf(id) != null).tooltip("Show the missing materials on the HUD."));

		return new Panel().padding(8).gap(6).width(W).add(header.fill(), Spacer.divider(), nav.fill(), body, Spacer.divider(), footer.fill());
	}

	private void setUses(boolean value) {
		if (uses == value) return;
		uses = value;
		pageIndex = 0;
		dirty = true;
	}

	/** One half of the Recipe / Uses switch: the selected half is accented. */
	private static Button segment(String label, boolean selected, Runnable onClick) {
		Button b = new Button(label, x -> onClick.run()).size(44, 16);
		return selected ? b.accent() : b;
	}

	@Override
	public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (dirty) init();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	// ---------------------------------------------------------------- pages

	private List<Page> recipePages() {
		List<Page> out = new ArrayList<>();
		List<RepoRecipes.Recipe> drops = new ArrayList<>();
		for (RepoRecipes.Recipe r : RepoRecipes.producing(id)) {
			switch (r.type()) {
				case CRAFTING -> out.add(new Page("Crafting", () -> recipeView(r, false)));
				case FORGE -> out.add(new Page("Forge", () -> recipeView(r, false)));
				case NPC_SHOP -> out.add(new Page("NPC shop", () -> recipeView(r, false)));
				case KAT -> out.add(new Page("Kat upgrade", () -> recipeView(r, false)));
				case DROP -> drops.add(r);
			}
		}
		if (!drops.isEmpty()) out.add(new Page("Mob drops", () -> dropsView(drops)));
		RepoConstants.EssenceCost essence = RepoConstants.essenceCosts(id);
		if (essence != null) out.add(new Page("Essence upgrades", () -> essenceView(essence)));
		JsonObject stone = RepoConstants.reforgeStones().has(id) && RepoConstants.reforgeStones().get(id).isJsonObject()
			? RepoConstants.reforgeStones().getAsJsonObject(id) : null;
		if (stone != null) out.add(new Page("Reforge stone", () -> reforgeView(stone)));
		if (RecipeTree.recipeOf(id) != null) out.add(new Page("Recipe tree", this::treeView));
		return out;
	}

	private List<Page> usesPages() {
		List<Page> out = new ArrayList<>();
		for (RepoRecipes.Recipe r : RepoRecipes.usedIn(id)) {
			String label = switch (r.type()) {
				case CRAFTING -> "Crafting";
				case FORGE -> "Forge";
				case NPC_SHOP -> "NPC shop";
				case KAT -> "Kat upgrade";
				case DROP -> "Drop";
			};
			out.add(new Page(label + ": " + RepoItems.displayName(r.output()), () -> recipeView(r, true)));
		}
		return out;
	}

	// ---------------------------------------------------------------- views

	private UIComponent<?> slot(String itemId, double count) {
		ItemStack stack = RecipeItems.stack(itemId, count);
		ItemSlot slot = new ItemSlot(stack).size(20, 20);
		if (!RepoRecipes.COINS.equals(itemId)) slot.onClick(s -> open(itemId, false));
		return slot;
	}

	private UIComponent<?> emptySlot() {
		return new ItemSlot(ItemStack.EMPTY).size(20, 20);
	}

	/** {@code Key:  value} with a muted key, cut to one line. */
	private UIComponent<?> info(String key, String value) {
		return new Label(Component.literal("§7" + key + ":  §r" + value)).ellipsis().fill();
	}

	private Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted());
	}

	private UIComponent<?> recipeView(RepoRecipes.Recipe r, boolean showOutputName) {
		Box view = Box.column().gap(6);
		Box main = Box.row().gap(10);
		if (r.type() == RepoRecipes.Type.CRAFTING && r.grid().size() == 9) {
			Box grid = Box.column().gap(1);
			for (int row = 0; row < 3; row++) {
				Box line = Box.row().gap(1);
				for (int col = 0; col < 3; col++) {
					RepoRecipes.Ingredient in = r.grid().get(row * 3 + col);
					line.add(in == null ? emptySlot() : slot(in.id(), in.count()));
				}
				grid.add(line);
			}
			main.add(grid);
		} else {
			Box inputs = Box.row().gap(2);
			for (RepoRecipes.Ingredient in : r.inputs()) inputs.add(slot(in.id(), in.count()));
			if (r.coins() > 0) inputs.add(slot(RepoRecipes.COINS, r.coins()));
			main.add(inputs);
		}
		main.add(new Label("→").color(() -> Theme.current.accent()));
		main.add(new Spacer(2, 0));
		main.add(slot(r.output(), r.outputCount()));
		view.add(main);
		view.add(Spacer.divider());
		if (showOutputName) view.add(info("Makes", r.outputCount() + "x " + RepoItems.displayName(r.output())));
		if (!r.source().isEmpty()) view.add(info("Source", r.source()));
		if (r.coins() > 0) view.add(info("Coins", "§6" + TextUtil.formatCoins(r.coins())));
		if (r.seconds() > 0) view.add(info("Time", TextUtil.formatAge(Duration.ofSeconds(r.seconds()))));
		if (r.type() == RepoRecipes.Type.CRAFTING || r.type() == RepoRecipes.Type.FORGE) {
			Double cost = Recipes.craftCost(r.output());
			if (cost != null) view.add(info("Craft cost", "§6" + TextUtil.formatCoinsShort(cost) + " §7each (cheapest route)"));
			Double buy = Recipes.buyPrice(r.output());
			if (buy != null) view.add(info("Buy price", "§6" + TextUtil.formatCoinsShort(buy)));
		}
		return view;
	}

	private UIComponent<?> dropsView(List<RepoRecipes.Recipe> drops) {
		Box view = Box.column().gap(3).scrollable().size(W - 24, 170);
		for (RepoRecipes.Recipe d : drops) {
			String chance = d.chance().isEmpty() ? "" : "  (" + d.chance() + ")";
			view.add(new Label(d.source() + chance));
		}
		return view;
	}

	private UIComponent<?> essenceView(RepoConstants.EssenceCost cost) {
		Box view = Box.column().gap(3).scrollable().size(W - 24, 170);
		view.add(muted(cost.essenceType() + " essence per star"));
		for (RepoConstants.EssenceStep step : cost.steps()) {
			Box row = Box.row().gap(4);
			row.add(new Label("Level " + step.level() + ": " + step.essence() + " essence").width(130));
			for (RepoRecipes.Ingredient in : step.items()) row.add(slot(in.id(), in.count()));
			view.add(row);
		}
		return view;
	}

	private UIComponent<?> reforgeView(JsonObject stone) {
		Box view = Box.column().gap(3).scrollable().size(W - 24, 170);
		view.add(new Label("Reforge: " + str(stone, "reforgeName")));
		String types = str(stone, "itemTypes");
		if (!types.isEmpty()) view.add(muted("For: " + types));
		String ability = str(stone, "reforgeAbility");
		if (!ability.isEmpty()) view.add(new Label(dev.janisfox.profile.ItemDecoder.legacy(ability)).wrap(W - 40));
		JsonElement costs = stone.get("reforgeCosts");
		if (costs != null && costs.isJsonObject()) {
			for (Map.Entry<String, JsonElement> e : costs.getAsJsonObject().entrySet()) {
				if (e.getValue().isJsonPrimitive()) {
					view.add(muted(e.getKey() + ": " + TextUtil.formatCoins(e.getValue().getAsDouble()) + " coins to apply"));
				}
			}
		}
		return view;
	}

	private UIComponent<?> treeView() {
		RecipeTree.Result result = RecipeTree.build(id, treeAmount);
		Box view = Box.column().gap(2).scrollable().size(W - 24, 170);
		view.add(new Label("Raw materials for " + treeAmount + "x " + RepoItems.displayName(id)).color(() -> Theme.current.accent()));
		for (Map.Entry<String, Double> e : result.raw().entrySet()) {
			Box row = Box.row().gap(4);
			row.add(new ItemSlot(RecipeItems.stack(e.getKey(), e.getValue())).size(18, 18).background(false));
			String line = TextUtil.formatCoinsShort(e.getValue()) + "x " + (RepoRecipes.COINS.equals(e.getKey()) ? "coins" : RepoItems.displayName(e.getKey()));
			Double price = RepoRecipes.COINS.equals(e.getKey()) ? null : Recipes.buyPrice(e.getKey());
			if (price != null) line += "  " + TextUtil.formatCoinsShort(price * e.getValue());
			row.add(new Label(line));
			view.add(row);
		}
		view.add(new Label("Total cost: " + TextUtil.formatCoinsShort(result.cost()) + " coins").color(() -> Theme.current.accent()));
		if (!result.unpriced().isEmpty()) {
			view.add(muted(result.unpriced().size() + " material(s) without a known price are not counted."));
		}
		view.add(muted("Steps"));
		addNode(view, result.root(), 0);
		return view;
	}

	private void addNode(Box view, RecipeTree.Node n, int depth) {
		String indent = "  ".repeat(depth);
		String name = RepoRecipes.COINS.equals(n.id()) ? "coins" : RepoItems.displayName(n.id());
		String extra = n.raw() ? "" : "  (craft x" + n.crafts() + ")";
		view.add(new Label(indent + TextUtil.formatCoinsShort(n.amount()) + "x " + name + extra)
			.color(() -> n.raw() ? Theme.current.textMuted() : Theme.current.text()));
		for (RecipeTree.Node c : n.children()) addNode(view, c, depth + 1);
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
	}
}
