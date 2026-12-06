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
 * edited in {@link ButtonEditorScreen} ({@code /kumoe buttons}).
 */
public final class InventoryButtons {
	public static final Feature BUTTONS = Features.register(new Feature("inventory.buttons", Category.INVENTORY, "Inventory buttons")
		.description("Shows your own command buttons around the inventory. One click runs one command. Edit with /kumoe buttons."));

	public static final int SIZE = 18;

	/** One configured button. */
	public static final class Btn {
		public String icon = "minecraft:chest";
		public String command = "/";
		public int x = 0;
		public int y = -20;
	}

	public static final class Data {
		public List<Btn> buttons = new ArrayList<>();
	}

	private static DataStore<Data> store;

	private InventoryButtons() {}

	public static void init() {
		store = DataStore.of("inventory_buttons", Data.class, Data::new);
		if (store.get().buttons.isEmpty()) store.get().buttons.add(defaultButton("minecraft:ender_chest", "/ec", 0, -20));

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
			Draw.box(g, x, y, SIZE, SIZE, over ? t.widgetHover() : t.widget(), over ? t.accent() : t.border());
			g.item(iconOf(b.icon), x + 1, y + 1);
			if (over) hover = b;
		}
		if (hover != null) g.setTooltipForNextFrame(Component.literal(hover.command), mx, my);
	}

	/** Opens the editor on the client thread. */
	public static void openEditor() {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(new ButtonEditorScreen(null)));
	}
}
