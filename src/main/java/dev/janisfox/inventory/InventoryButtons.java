package dev.janisfox.inventory;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.DataStore;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Buttons around the player inventory that run one command per click (e.g. {@code /pets}, {@code /wardrobe}). Each
 * button has an item icon, a command and a position relative to the top-left corner of the inventory window; they are
 * edited in {@link ButtonEditorScreen} ({@code /kumoe buttons}). The default set is a row of shortcuts right below
 * the inventory (ender chest, storage, Bazaar, Auction House, ...).
 */
public final class InventoryButtons {
	public static final Feature BUTTONS = Features.register(new Feature("inventory.buttons", Category.INVENTORY, "Inventory buttons")
		.description("A row of shortcut buttons below the inventory (ender chest, storage, Bazaar, Auction House, pets, ...). "
			+ "One click runs one command. Edit, add or move them with /kumoe buttons."));

	public static final int SIZE = 18;

	/** One configured button. */
	public static final class Btn {
		/** Shown in the tooltip; the command is shown when empty. */
		public String name = "";
		public String icon = "minecraft:chest";
		public String command = "/";
		public int x = 0;
		public int y = -20;
	}

	public static final class Data {
		public List<Btn> buttons = new ArrayList<>();
		/** 2 once the old single ender chest default was replaced by the button row. */
		public int defaults;
	}

	/** Inventory window height; the default row sits right below it. */
	private static final int BELOW = 166 + 3;

	private static DataStore<Data> store;

	private InventoryButtons() {}

	public static void init() {
		store = DataStore.of("inventory_buttons", Data.class, Data::new);
		Data d = store.get();
		if (d.defaults < 2) {
			// Replace the old default (one ender chest button above the inventory, under the search bar).
			boolean oldDefault = d.buttons.size() == 1 && d.buttons.get(0).command.equals("/ec") && d.buttons.get(0).y == -20;
			if (d.buttons.isEmpty() || oldDefault) {
				d.buttons.clear();
				d.buttons.addAll(defaults());
			}
			d.defaults = 2;
			store.markDirty();
		}
		dev.janisfox.qol.ItemSearch.setReservedBelow(s -> BUTTONS.isEnabled() && s instanceof InventoryScreen ? reservedBelow() : 0);

		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (BUTTONS.isEnabled() && screen instanceof InventoryScreen) draw(screen, g, mx, my);
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof InventoryScreen inv)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!BUTTONS.isEnabled() || event.button() != 0) return true;
				Btn hit = at(inv, event.x(), event.y());
				if (hit == null || hit.command.isBlank() || hit.command.equals("/")) return true;
				CommandSender.trigger(() -> CommandSender.send(hit.command));
				return false;
			});
		});
	}

	static List<Btn> buttons() {
		return store.get().buttons;
	}

	static void changed() {
		store.markDirty();
	}

	/** The default row below the inventory, spread over the window's width. */
	static List<Btn> defaults() {
		String[][] row = {
			{"Ender Chest", "minecraft:ender_chest", "/ec"},
			{"Storage", "minecraft:chest", "/storage"},
			{"Bazaar", "minecraft:emerald", "/bz"},
			{"Auction House", "minecraft:gold_ingot", "/ah"},
			{"Pets", "minecraft:bone", "/pets"},
			{"Wardrobe", "minecraft:leather_chestplate", "/wardrobe"},
			{"Skills", "minecraft:diamond_sword", "/skills"},
			{"Collections", "minecraft:painting", "/collection"},
			{"Crafting", "minecraft:crafting_table", "/craft"},
		};
		List<Btn> out = new ArrayList<>(row.length);
		for (int i = 0; i < row.length; i++) {
			Btn b = defaultButton(row[i][1], row[i][2], Math.round(i * (176 - SIZE) / (float) (row.length - 1)), BELOW);
			b.name = row[i][0];
			out.add(b);
		}
		return out;
	}

	/** How far buttons reach below the inventory window (0 if none are below it). */
	private static int reservedBelow() {
		int max = 0;
		for (Btn b : buttons()) if (b.y >= 160) max = Math.max(max, b.y + SIZE - 166 + 2);
		return max;
	}

	private static Btn defaultButton(String icon, String command, int x, int y) {
		Btn b = new Btn();
		b.icon = icon;
		b.command = command;
		b.x = x;
		b.y = y;
		return b;
	}

	/** The item shown for {@code icon} (an item id), a barrier-free fallback when unknown. */
	static ItemStack iconOf(String icon) {
		Identifier id = Identifier.tryParse(icon == null ? "" : icon.strip());
		if (id == null) return new ItemStack(Items.PAPER);
		return BuiltInRegistries.ITEM.getOptional(id).map(ItemStack::new).orElseGet(() -> new ItemStack(Items.PAPER));
	}

	private static Btn at(AbstractContainerScreen<?> screen, double mx, double my) {
		int left = ContainerHooks.left(screen), top = ContainerHooks.top(screen);
		for (Btn b : buttons()) {
			int x = left + b.x, y = top + b.y;
			if (mx >= x && mx < x + SIZE && my >= y && my < y + SIZE) return b;
		}
		return null;
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		Theme t = Theme.current;
		int left = ContainerHooks.left(screen), top = ContainerHooks.top(screen);
		Btn hover = null;
		for (Btn b : buttons()) {
			int x = left + b.x, y = top + b.y;
			boolean over = mx >= x && mx < x + SIZE && my >= y && my < y + SIZE;
			Draw.box(g, x, y, SIZE, SIZE, over ? t.widgetHover() : t.panel(), over ? t.accent() : t.border());
			if (over) Draw.rect(g, x + 1, y + SIZE - 2, SIZE - 2, 1, t.accent());
			g.item(iconOf(b.icon), x + 1, y + 1);
			if (over) hover = b;
		}
		if (hover != null) {
			if (hover.name == null || hover.name.isBlank()) g.setTooltipForNextFrame(Component.literal(hover.command), mx, my);
			else g.setTooltipForNextFrame(List.of(Component.literal(hover.name).getVisualOrderText(),
				Component.literal("§7" + hover.command).getVisualOrderText()), mx, my);
		}
	}

	/** Opens the editor on the client thread. */
	public static void openEditor() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(new ButtonEditorScreen(null)));
	}
}
