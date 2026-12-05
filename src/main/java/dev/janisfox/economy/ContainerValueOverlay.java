package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.Prices;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Panel beside an open container with the total value of its items and the most valuable ones. Placed left of the
 * container window (right of it if the screen is too narrow). The value is only recomputed when the slot contents,
 * the prices or the settings change, never per frame.
 */
final class ContainerValueOverlay {
	private static final int PAD = 5;
	private static final int ROW = 11;
	private static final int MAX_NAME = 110;

	private record Row(FormattedCharSequence name, String value) {}

	private static AbstractContainerScreen<?> lastScreen;
	private static long lastKey = Long.MIN_VALUE;
	private static String totalText = "";
	private static String countText = "";
	private static List<Row> rows = List.of();
	private static int panelW, panelH;
	private static boolean visible;

	private ContainerValueOverlay() {}

	static void init() {
		ContainerHooks.onRender(ContainerValueOverlay::render);
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!ValueSettings.CONTAINER_VALUE.isEnabled() || !SkyBlock.inSkyBlock()) return;
		boolean inv = ValueSettings.INCLUDE_INVENTORY.get();
		List<Slot> slots = screen.getMenu().slots;
		long key = Prices.stamp() * 31 + (inv ? 1 : 0) + ValueSettings.TOP_ITEMS.get() * 7L;
		for (Slot s : slots) {
			if (!inv && !ContainerHooks.isContainerSlot(s)) continue;
			ItemStack st = s.getItem();
			key = key * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st) * 17L + st.getCount());
		}
		if (screen != lastScreen || key != lastKey) {
			lastScreen = screen;
			lastKey = key;
			rebuild(slots, inv);
		}
		if (!visible) return;

		int x = ContainerHooks.left(screen) - panelW - 4;
		if (x < 2) {
			x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
			if (x + panelW > g.guiWidth() - 2) x = 2;
		}
		int y = Math.max(2, Math.min(ContainerHooks.top(screen), g.guiHeight() - panelH - 2));

		Theme t = Theme.current;
		Font font = Minecraft.getInstance().font;
		Draw.box(g, x, y, panelW, panelH, t.panel(), t.border());
		int cy = y + PAD;
		g.text(font, "Value", x + PAD, cy, t.accent());
		g.text(font, countText, x + panelW - PAD - font.width(countText), cy, t.textMuted());
		cy += ROW;
		g.text(font, totalText, x + PAD, cy, t.text());
		cy += ROW + 2;
		for (Row r : rows) {
			g.text(font, r.name(), x + PAD, cy, t.textMuted());
			g.text(font, r.value(), x + panelW - PAD - font.width(r.value()), cy, t.text());
			cy += ROW;
		}
	}

	private record Valued(ItemStack stack, double value) {}

	private static void rebuild(List<Slot> slots, boolean includeInventory) {
		List<Valued> items = new ArrayList<>();
		double total = 0;
		for (Slot s : slots) {
			if (!includeInventory && !ContainerHooks.isContainerSlot(s)) continue;
			ItemStack st = s.getItem();
			if (st.isEmpty()) continue;
			ItemValue.Estimate est = ItemValue.estimate(st);
			if (est == null) continue;
			double v = est.total(ValueSettings.ENABLED);
			if (v <= 0) continue;
			total += v;
			items.add(new Valued(st, v));
		}
		visible = !items.isEmpty();
		if (!visible) {
			rows = List.of();
			return;
		}
		items.sort(Comparator.comparingDouble(Valued::value).reversed());
		Font font = Minecraft.getInstance().font;
		totalText = TextUtil.formatCoins(total) + " coins";
		countText = items.size() + (items.size() == 1 ? " item" : " items");

		int top = Math.min(ValueSettings.TOP_ITEMS.get(), items.size());
		List<Row> out = new ArrayList<>(top);
		int width = Math.max(font.width(totalText), font.width("Value") + 12 + font.width(countText));
		for (int i = 0; i < top; i++) {
			Valued v = items.get(i);
			Component name = v.stack().getHoverName();
			String valueText = TextUtil.formatCoinsShort(v.value());
			FormattedCharSequence seq = Language.getInstance().getVisualOrder(font.substrByWidth(name, MAX_NAME));
			Row row = new Row(seq, valueText);
			out.add(row);
			width = Math.max(width, Math.min(MAX_NAME, font.width(name)) + 10 + font.width(valueText));
		}
		rows = out;
		panelW = width + PAD * 2;
		panelH = PAD * 2 + ROW * 2 + 2 + out.size() * ROW;
	}
}
