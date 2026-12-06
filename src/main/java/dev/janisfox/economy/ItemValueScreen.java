package dev.janisfox.economy;

import java.util.List;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.ItemValue.Part;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Full value breakdown of one item, grouped by source (base, enchants, stars, gems, ...), with each source's share of
 * the total. Opened by the item value key over a hovered item. Shows every component regardless of the per-component
 * tooltip toggles, so the numbers can be compared with the tooltip.
 */
public final class ItemValueScreen extends UIScreen {
	private final ItemStack stack;

	private ItemValueScreen(Screen parent, ItemStack stack) {
		super(Component.literal("Item value"), parent);
		this.stack = stack.copy();
	}

	/** Opens the screen for {@code stack} over {@code parent}; does nothing for items without an estimate. */
	public static void open(Screen parent, ItemStack stack) {
		if (stack == null || stack.isEmpty()) return;
		ItemValue.Estimate est = ItemValue.estimate(stack);
		if (est == null || est.total() <= 0) return;
		Minecraft.getInstance().gui.setScreen(new ItemValueScreen(parent, stack));
	}

	@Override
	protected UIComponent<?> build() {
		Theme t = Theme.current;
		ItemValue.Estimate est = ItemValue.estimate(stack);
		Panel panel = new Panel("Item value").width(260);
		panel.add(Box.row().gap(6).add(
			new ItemSlot(stack),
			new Label(stack.getHoverName()).fill()));
		if (est == null) {
			panel.add(new Label("§7No value data for this item."));
		} else {
			double total = est.total();
			panel.add(Spacer.divider());
			List<Part> parts = est.parts();
			for (Part p : parts) {
				boolean counted = ValueSettings.includes(p.kind());
				int pct = total > 0 ? (int) Math.round(p.value() / total * 100) : 0;
				int color = counted ? t.text() : t.textDisabled();
				Box row = Box.row().gap(4).add(
					new Label(p.kind().label).color(counted ? t.textMuted() : t.textDisabled()),
					new Label("").fill(),
					new Label(TextUtil.formatCoins(p.value())).color(color),
					new Label(pct + "%").color(t.textMuted()));
				panel.add(row.fill());
				if (!p.label().isEmpty() && p.kind() != ItemValue.Kind.BASE) {
					panel.add(new Label(p.label()).color(t.textDisabled()));
				}
			}
			panel.add(Spacer.divider());
			panel.add(Box.row().gap(4).add(
				new Label("Total").color(t.accent()),
				new Label("").fill(),
				new Label(TextUtil.formatCoins(total) + " coins").color(t.text())).fill());
			if (ValueSettings.npcOnly()) panel.add(new Label("NPC prices only (Ironman / Stranded)").color(t.textMuted()));
			else panel.add(new Label("Auction basis: " + ValueSettings.BASIS.get().displayName()).color(t.textMuted()));
			panel.add(new Label("Applied upgrades count at " + ValueSettings.UPGRADE_PERCENT.get() + "% of their price").color(t.textMuted()));
		}
		panel.add(new Button("Close", b -> onClose()).accent().fill());
		return panel;
	}
}
