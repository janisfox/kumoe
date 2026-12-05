package dev.janisfox.tracker;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import dev.janisfox.ui.hud.HudWidget;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Renders a {@link ProfitTracker} as a {@link TextHud}: one line per item or counter, then coins, the total and the
 * profit per hour. Registered under the HUD id {@code tracker.<id>}, so players move it in the HUD editor like any
 * other widget. Lines are rebuilt twice a second, not per frame.
 */
public final class TrackerHud {
	private static final int MAX_LINES = 14;

	private TrackerHud() {}

	/** Registers the widget at the default position (left, middle). */
	public static HudWidget register(ProfitTracker tracker, BooleanSupplier showWhen) {
		return register(tracker, showWhen, 0.02f, 0.4f);
	}

	/**
	 * @param showWhen gate, e.g. {@code () -> FEATURE.isEnabled() && SkyBlock.isOn(...)}; evaluated every frame
	 * @param x        default horizontal position (0 to 1, see {@link TextHud#at})
	 * @param y        default vertical position
	 */
	public static HudWidget register(ProfitTracker tracker, BooleanSupplier showWhen, float x, float y) {
		return TextHud.of("tracker." + tracker.id(), tracker.name() + " tracker", () -> lines(tracker))
			.title(tracker.name())
			.refreshTicks(10)
			.at(x, y)
			.showWhen(() -> showWhen.getAsBoolean() && !tracker.isEmpty())
			.register();
	}

	private static List<Component> lines(ProfitTracker tracker) {
		List<ProfitTracker.Line> all = tracker.lines();
		List<Component> out = new ArrayList<>(Math.min(all.size(), MAX_LINES) + 4);
		out.add(Component.literal("§8" + tracker.view().displayName()));
		int shown = 0;
		for (ProfitTracker.Line line : all) {
			if (shown++ >= MAX_LINES) break;
			String amount = TextUtil.formatCoinsShort(line.amount());
			if (line.item()) {
				String value = line.priced() ? " §6" + TextUtil.formatCoinsShort(line.value()) : " §8?";
				out.add(Component.literal(ProfitTracker.color(line.key()) + line.label() + " §7x" + amount + value));
			} else if (line.key().equals("coins")) {
				out.add(Component.literal("§7Coins §6" + amount));
			} else {
				out.add(Component.literal("§7" + line.label() + " §f" + amount));
			}
		}
		if (all.size() > MAX_LINES) out.add(Component.literal("§8+" + (all.size() - MAX_LINES) + " more"));
		out.add(Component.literal("§7Total §6" + TextUtil.formatCoinsShort(tracker.totalValue())));
		if (tracker.view() == ProfitTracker.View.SESSION) {
			out.add(Component.literal("§7Per hour §6" + TextUtil.formatCoinsShort(tracker.perHour())
				+ (tracker.isPaused() ? " §8(paused)" : "")));
		}
		return out;
	}
}
