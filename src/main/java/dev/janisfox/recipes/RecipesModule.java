package dev.janisfox.recipes;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

/**
 * Recipes and item list (W15): item list next to container screens, recipe / uses screen with R / U keys,
 * {@code /kumoe recipe|uses|craft <item>}, craft helper HUD and the recipe tree.
 */
public final class RecipesModule implements Module {
	public static final Feature ITEM_LIST = Features.register(new Feature("recipes.item_list", Category.RECIPES, "Item list")
		.description("Searchable list of every SkyBlock item beside container screens. Click for the recipe, right click for uses. "
			+ "Search: words, @rarity, #type, ~lore."));
	public static final Feature RECIPE_KEYS = Features.register(new Feature("recipes.keys", Category.RECIPES, "Recipe keys")
		.description("R on a hovered item opens its recipe, U shows what uses it."));
	public static final Feature CRAFT_HELPER = Features.register(new Feature("recipes.craft_helper", Category.RECIPES, "Craft helper HUD")
		.description("Lists the materials you are missing for the item chosen with /kumoe craft or on the recipe screen (inventory and remembered sacks)."));

	static final KeybindSetting RECIPE_KEY = Settings.register(
		new KeybindSetting("recipe", "Show recipe", InputConstants.KEY_R).description("Recipe of the hovered item."));
	static final KeybindSetting USES_KEY = Settings.register(
		new KeybindSetting("uses", "Show uses", InputConstants.KEY_U).description("Recipes that use the hovered item."));

	/** Name of the item viewer layout, for the setup. */
	public static String itemViewerLayout() {
		return ItemListOverlay.LAYOUT.get().displayName();
	}

	/** Switches to the next item viewer layout (setup). */
	public static void cycleItemViewerLayout() {
		ItemListOverlay.Layout[] all = ItemListOverlay.Layout.values();
		ItemListOverlay.LAYOUT.set(all[(ItemListOverlay.LAYOUT.get().ordinal() + 1) % all.length]);
	}

	/** True while the item viewer is drawn on {@code screen}; the vanilla effect list is hidden then (it would overlap). */
	public static boolean itemViewerShown(AbstractContainerScreen<?> screen) {
		return ItemListOverlay.shownOn(screen);
	}

	@Override
	public void init() {
		ItemListOverlay.init();
		CraftHelper.init();

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!RECIPE_KEYS.isEnabled() || dev.janisfox.qol.ItemSearch.isTyping()) return true;
				boolean recipe = RECIPE_KEY.matches(event), uses = USES_KEY.matches(event);
				if (!recipe && !uses) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !hovered.hasItem()) return true;
				String id = RecipeItems.idOf(hovered.getItem());
				if (id.isEmpty() || RepoItems.get(id) == null) return true;
				RecipeScreen.open(id, uses);
				return false;
			});
		});

		KumoeCommands.sub(() -> item("recipe", (ctx, item) -> RecipeScreen.open(item.id(), false)));
		KumoeCommands.sub(() -> item("uses", (ctx, item) -> RecipeScreen.open(item.id(), true)));
		KumoeCommands.sub(RecipesModule::craftCommand);
	}

	private interface ItemAction {
		void run(CommandContext<FabricClientCommandSource> ctx, RepoItems.Item item);
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> item(String name, ItemAction action) {
		return ClientCommands.literal(name).then(ClientCommands.argument("item", StringArgumentType.greedyString())
			.suggests((ctx, b) -> SharedSuggestionProvider.suggest(names(b.getRemaining()), b))
			.executes(CommandSender.command(ctx -> {
				RepoItems.Item item = RecipeItems.find(StringArgumentType.getString(ctx, "item"));
				if (item == null) {
					ctx.getSource().sendError(Component.literal("[Kumoe] No item found (is the item repo loaded yet?)."));
					return 0;
				}
				action.run(ctx, item);
				return 1;
			})));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> craftCommand() {
		return ClientCommands.literal("craft")
			.then(ClientCommands.literal("clear").executes(ctx -> {
				CraftHelper.clear();
				ctx.getSource().sendFeedback(Component.literal("[Kumoe] Craft helper cleared."));
				return 1;
			}))
			.then(ClientCommands.argument("amount", IntegerArgumentType.integer(1, 100000))
				.then(ClientCommands.argument("item", StringArgumentType.greedyString())
					.suggests((ctx, b) -> SharedSuggestionProvider.suggest(names(b.getRemaining()), b))
					.executes(ctx -> startCraft(ctx, IntegerArgumentType.getInteger(ctx, "amount")))));
	}

	private static int startCraft(CommandContext<FabricClientCommandSource> ctx, int amount) {
		RepoItems.Item item = RecipeItems.find(StringArgumentType.getString(ctx, "item"));
		if (item == null || RecipeTree.recipeOf(item.id()) == null) {
			ctx.getSource().sendError(Component.literal("[Kumoe] No craftable item found."));
			return 0;
		}
		CraftHelper.set(item.id(), amount);
		if (!CRAFT_HELPER.isEnabled()) CRAFT_HELPER.setEnabled(true);
		Notify.toast("Craft helper", amount + "x " + item.name());
		return 1;
	}

	private static List<String> names(String partial) {
		List<String> out = new ArrayList<>();
		for (RepoItems.Item item : RepoItems.search(partial, 20)) out.add(item.name());
		return out;
	}
}
