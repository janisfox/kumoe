package dev.janisfox.inventory;

import dev.janisfox.inventory.InventoryButtons.Btn;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Editor for the inventory buttons: one row per button with item id, command and offset (x, y) from the top-left of the
 * inventory window (negative y is above it). Changes apply as you type.
 */
public final class ButtonEditorScreen extends UIScreen {
	private static final int W = 400;

	private final Box rows = Box.column().gap(3).scrollable().size(W - 10, 180).padding(2);

	public ButtonEditorScreen(Screen parent) {
		super(Component.literal("Inventory buttons"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		fill();
		Label hint = new Label("Icon is an item id (minecraft:chest). X / Y move the button relative to the inventory's top-left corner.")
			.color(() -> Theme.current.textMuted());
		Button add = new Button("Add button", b -> {
			Btn n = new Btn();
			n.x = 0;
			n.y = -20;
			InventoryButtons.buttons().add(n);
			InventoryButtons.changed();
			fill();
		}).accent().size(90, 18);
		Button reset = new Button("Reset to default row", b -> {
			InventoryButtons.buttons().clear();
			InventoryButtons.buttons().addAll(InventoryButtons.defaults());
			InventoryButtons.changed();
			fill();
		}).size(120, 18).tooltip("Ender chest, storage, Bazaar, Auction House, pets, wardrobe, skills, collections and crafting below the inventory.");
		return new Panel("Inventory buttons").padding(8).gap(5).add(hint, rows, Box.row().gap(6).add(add, reset));
	}

	private void fill() {
		rows.clear();
		for (Btn b : InventoryButtons.buttons()) rows.add(row(b));
	}

	private UIComponent<?> row(Btn b) {
		TextField icon = new TextField().placeholder("Item id").width(110).maxLength(64);
		icon.setText(b.icon);
		icon.onChange(s -> {
			b.icon = s;
			InventoryButtons.changed();
		});
		TextField cmd = new TextField().placeholder("/command").width(120).maxLength(128);
		cmd.setText(b.command);
		cmd.onChange(s -> {
			b.command = s;
			InventoryButtons.changed();
		});
		TextField x = number(b.x, v -> b.x = v);
		TextField y = number(b.y, v -> b.y = v);
		Button remove = new Button("X", btn -> {
			InventoryButtons.buttons().remove(b);
			InventoryButtons.changed();
			fill();
		}).size(18, 18);
		return Box.row().gap(3).add(new ItemSlot(() -> InventoryButtons.iconOf(b.icon)).size(18, 18), icon, cmd, x, y, remove);
	}

	private static TextField number(int value, java.util.function.IntConsumer set) {
		TextField f = new TextField().width(34).maxLength(4).filter(s -> s.matches("-?\\d*"));
		f.setText(String.valueOf(value));
		f.onChange(s -> {
			try {
				set.accept(Integer.parseInt(s));
				InventoryButtons.changed();
			} catch (NumberFormatException ignored) {
				// partial input such as "-"
			}
		});
		return f;
	}
}
