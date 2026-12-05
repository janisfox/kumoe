package dev.janisfox.screen;

import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.ProgressBar;
import dev.janisfox.ui.widget.Slider;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.ui.widget.Toggle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Showcase of every UI widget. Open from the menu or with {@code /kumoe showcase}. */
public class ShowcaseScreen extends UIScreen {
	private static boolean featureEnabled = true;
	private static double range = 16;

	public ShowcaseScreen(Screen parent) {
		super(Component.literal("UI Showcase"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		Box features = Box.column().gap(4).size(200, 90).scrollable();
		for (int i = 1; i <= 12; i++) {
			int n = i;
			features.add(new Toggle("Feature " + n, n % 3 == 0, v -> {}).fill());
		}

		Box slots = Box.row().gap(2).add(
			new ItemSlot(new ItemStack(Items.DIAMOND_SWORD)),
			new ItemSlot(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 16)),
			new ItemSlot(new ItemStack(Items.ENDER_PEARL, 7)),
			new ItemSlot(ItemStack.EMPTY)
		);

		return new Panel("UI Showcase").width(220).add(
			new Label("§7A UI library for SkyBlock mods.").fill(),
			Spacer.divider(),
			new Toggle("Enable feature", featureEnabled, v -> featureEnabled = v).fill(),
			new Slider("Range", 1, 64, 1, range, v -> range = v).format(v -> (int) v + " blocks").fill(),
			new TextField().placeholder("Search items...").fill(),
			new ProgressBar(() -> (System.currentTimeMillis() % 5000) / 5000f)
				.text(() -> Component.literal("Farming XP")).fill(),
			slots,
			Spacer.divider(),
			features.fill(),
			new Button("Done", b -> onClose()).accent().fill()
		);
	}
}
