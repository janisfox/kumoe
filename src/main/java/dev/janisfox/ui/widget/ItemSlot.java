package dev.janisfox.ui.widget;

import java.util.function.Consumer;
import java.util.function.Supplier;

import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;

/** Inventory-style slot that renders an item with count/durability and its vanilla tooltip on hover. */
public class ItemSlot extends UIComponent<ItemSlot> {
	private final Supplier<ItemStack> stack;
	private Consumer<ItemStack> onClick;
	private boolean background = true;

	public ItemSlot(Supplier<ItemStack> stack) {
		this.stack = stack;
		this.width = 18;
		this.height = 18;
	}

	public ItemSlot(ItemStack stack) {
		this(() -> stack);
	}

	public ItemSlot onClick(Consumer<ItemStack> onClick) {
		this.onClick = onClick;
		return this;
	}

	public ItemSlot background(boolean background) {
		this.background = background;
		return this;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (onClick == null || button != 0) return false;
		onClick.accept(stack.get());
		return true;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		if (background) Draw.box(g, x, y, width, height, hovered ? t.widgetHover() : t.widget(), t.border());
		ItemStack s = stack.get();
		if (s == null || s.isEmpty()) return;
		int ix = x + (width - 16) / 2, iy = y + (height - 16) / 2;
		g.item(s, ix, iy);
		g.itemDecorations(font(), s, ix, iy);
		if (hovered) g.setTooltipForNextFrame(font(), s, mouseX, mouseY);
	}
}
