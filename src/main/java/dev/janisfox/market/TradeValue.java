package dev.janisfox.market;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.economy.ValueSettings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.ItemValue;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/**
 * Trade window value: estimated worth of both sides (items by {@link ItemValue}, plus coins) and a warning when the
 * trade is lopsided. {@link #read} is also used by the scam protection's trade warnings.
 */
public final class TradeValue {
	public static final Feature FEATURE = Features.register(new Feature("market.trade", Category.BAZAAR_AH, "Trade window value")
		.description("Shows the estimated value of both sides in the trade window and warns when you give much more than you get."));
	public static final IntSetting RATIO = Settings.register(
		new IntSetting("market.trade.ratio", Category.BAZAAR_AH, "Lopsided when you give", 150, 110, 1000)
			.step(10).format(v -> v + "% of what you get").parent(FEATURE));

	// Example title: "You                  Steve"
	private static final Pattern TITLE = Patterns.compile("market.TradeValue.TITLE", "^You\\s{2,}(\\S+)$");
	// Example item name: "Coins: 1,500,000" or "1.5M coins"
	private static final Pattern COINS = Patterns.compile("market.TradeValue.COINS", "(?i)([\\d,.]+)\\s*([kmb])?\\s*coins|coins:?\\s*([\\d,.]+)\\s*([kmb])?");

	/** Values of both sides; {@code partner} is the other player. */
	public record Sides(String partner, double mine, double theirs, int myItems, int theirItems) {
		public boolean lopsided(double ratio) {
			return mine > 1_000_000 && mine > theirs * ratio;
		}
	}

	private TradeValue() {}

	static void init() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!FEATURE.isEnabled()) return;
			Sides s = read(screen);
			if (s == null) return;
			Theme t = Theme.current;
			var font = Minecraft.getInstance().font;
			int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4, y = ContainerHooks.top(screen);
			boolean bad = s.lopsided(RATIO.get() / 100.0);
			Draw.box(g, x, y, 140, bad ? 56 : 44, t.panel(), bad ? t.danger() : t.border());
			g.text(font, "Trade value", x + 6, y + 5, t.accent(), false);
			g.text(font, "You give  " + TextUtil.formatCoinsShort(s.mine()), x + 6, y + 17, t.text(), false);
			g.text(font, "You get   " + TextUtil.formatCoinsShort(s.theirs()), x + 6, y + 29, t.text(), false);
			if (bad) g.text(font, "Lopsided trade!", x + 6, y + 42, t.danger(), false);
		});
	}

	/** Reads the open trade window, or null when {@code screen} is not one. Cheap enough to call every frame. */
	public static Sides read(AbstractContainerScreen<?> screen) {
		Matcher tm = TITLE.matcher(ContainerHooks.title(screen).strip());
		if (!tm.matches()) return null;
		double mine = 0, theirs = 0;
		int mi = 0, ti = 0;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (!s.hasItem() || s.index >= 36) continue;
			int col = s.index % 9;
			boolean left = col < 4, right = col > 4;
			if (!left && !right) continue;
			double v = valueOf(s);
			if (v <= 0) continue;
			if (left) {
				mine += v;
				mi++;
			} else {
				theirs += v;
				ti++;
			}
		}
		return new Sides(tm.group(1), mine, theirs, mi, ti);
	}

	private static double valueOf(Slot s) {
		var stack = s.getItem();
		String name = TextUtil.strip(stack.getHoverName().getString());
		if (name.toLowerCase(Locale.ROOT).contains("coins")) {
			Matcher m = COINS.matcher(name);
			if (m.find()) {
				String num = m.group(1) != null ? m.group(1) : m.group(3);
				String suf = m.group(2) != null ? m.group(2) : m.group(4);
				double v = TextUtil.parseNumber(num);
				if (suf != null) v *= switch (suf.toLowerCase(Locale.ROOT)) {
					case "k" -> 1e3;
					case "m" -> 1e6;
					default -> 1e9;
				};
				return v;
			}
		}
		ItemValue.Estimate e = ItemValue.estimate(stack);
		return e == null ? 0 : e.total(ValueSettings.ENABLED);
	}
}
