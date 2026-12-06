package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.price.ItemValue.Part;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

/**
 * The "Est. value" tooltip block, appended by {@link dev.janisfox.price.PriceTooltip}:
 *
 * <pre>
 * Est. value 12.3M
 *   Base item      8M
 *   Enchants       2.1M
 *   Stars          1.4M
 * </pre>
 *
 * The breakdown shows while Shift is held (or always, depending on the setting).
 */
public final class ValueTooltip {
	private ValueTooltip() {}

	/** Lines to append (without a leading blank line), empty if disabled or the item has no value. */
	public static List<Component> lines(ItemStack stack) {
		Component sack = SackValue.tooltip(stack);
		if (!ValueSettings.ITEM_VALUE.isEnabled()) return sack == null ? List.of() : List.of(sack);
		List<Component> value = valueLines(stack);
		Component avg = averageLine(stack);
		if (avg == null && sack == null) return value;
		List<Component> out = new ArrayList<>(value.size() + 2);
		out.addAll(value);
		if (avg != null) out.add(avg);
		if (sack != null) out.add(sack);
		return out;
	}

	/** {@code Avg BIN (3d)  1.2M · 14 sold}, or null without data. */
	private static Component averageLine(ItemStack stack) {
		if (!ValueSettings.AVG_LINE.get() || ValueSettings.npcOnly()) return null;
		PriceKeys keys = PriceKeys.of(stack);
		if (keys == null) return null;
		Prices.Average a = Prices.average(keys.auction(), 3);
		if (a == null || a.price() <= 0) return null;
		Theme t = Theme.current;
		MutableComponent line = Component.literal("Avg BIN (3d) ").withColor(t.textMuted() & 0xFFFFFF);
		line.append(Component.literal(TextUtil.formatCoinsShort(a.price())).withColor(t.text() & 0xFFFFFF));
		if (a.volume() > 0) {
			line.append(Component.literal("  " + TextUtil.formatCoinsShort(Math.round(a.volume())) + " sold").withColor(t.textMuted() & 0xFFFFFF));
		}
		return line;
	}

	private static List<Component> valueLines(ItemStack stack) {
		ItemValue.Estimate est = ItemValue.estimate(stack);
		if (est == null) return List.of();
		double total = est.total(ValueSettings.ENABLED);
		if (total <= 0) return List.of();

		Theme t = Theme.current;
		boolean showParts = Minecraft.getInstance().hasShiftDown() || !ValueSettings.SHIFT_BREAKDOWN.get();
		List<Part> parts = new ArrayList<>(est.parts().size());
		for (Part p : est.parts()) if (ValueSettings.includes(p.kind())) parts.add(p);

		int count = Math.max(1, stack.getCount());
		MutableComponent head = bold("Est. value").withColor(t.accent() & 0xFFFFFF);
		if (count > 1) head.append(Component.literal(" ×" + count).withColor(t.textMuted() & 0xFFFFFF));
		head.append(Component.literal("  "));
		head.append(bold(TextUtil.formatCoinsShort(total)).withColor(t.text() & 0xFFFFFF));

		List<Component> out = new ArrayList<>(parts.size() + 1);
		out.add(head);
		if (parts.size() > 1 || (parts.size() == 1 && parts.get(0).kind() != ItemValue.Kind.BASE)) {
			if (showParts) {
				for (Part p : parts) {
					MutableComponent line = Component.literal("  " + p.kind().label + " ").withColor(t.textMuted() & 0xFFFFFF);
					line.append(Component.literal(TextUtil.formatCoinsShort(p.value())).withColor(t.text() & 0xFFFFFF));
					if (!p.label().isEmpty() && p.kind() != ItemValue.Kind.BASE) {
						line.append(Component.literal("  " + p.label()).withColor(t.textDisabled() & 0xFFFFFF));
					}
					out.add(line);
				}
			} else {
				out.add(Component.literal("  Hold Shift for breakdown").withColor(t.textDisabled() & 0xFFFFFF));
			}
		}
		return out;
	}

	private static MutableComponent bold(String s) {
		return Component.literal(s).withStyle(Style.EMPTY.withBold(true));
	}
}
