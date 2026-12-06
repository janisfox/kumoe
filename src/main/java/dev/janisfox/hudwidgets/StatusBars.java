package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudWidget;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Health, mana, overflow mana and defense as themed bars, read from the action bar. The matching parts of the action
 * bar can be removed so they are not shown twice ({@link #rewrite}, called by the {@code Hud} mixin for every overlay
 * message; other parts such as skill XP and ability names stay).
 */
public final class StatusBars {
	// Examples: "❤ 1,234/1,234", "1234/1234❤"
	private static final Pattern HEALTH = Pattern.compile("(?:❤\\s*([\\d,]+)/([\\d,]+)|([\\d,]+)/([\\d,]+)\\s*❤)\\s*");
	// Examples: "✎ 456/456 Mana", "456/456✎ Mana"
	private static final Pattern MANA = Pattern.compile("(?:✎\\s*([\\d,]+)/([\\d,]+)|([\\d,]+)/([\\d,]+)\\s*✎)(?:\\s*Mana)?\\s*");
	// Examples: "ʬ 120", "120ʬ" (overflow mana)
	private static final Pattern OVERFLOW = Pattern.compile("(?:ʬ\\s*([\\d,]+)|([\\d,]+)\\s*ʬ)\\s*");
	// Examples: "❈ 450 Defense", "450❈ Defense"
	private static final Pattern DEFENSE = Pattern.compile("(?:❈\\s*([\\d,]+)|([\\d,]+)\\s*❈)\\s*Defense\\s*");
	private static final Pattern[] ALL = {HEALTH, MANA, OVERFLOW, DEFENSE};

	static final Feature FEATURE = Features.register(new Feature("hud.statusbars", Category.HUD, "Status bars")
		.description("Health, mana, overflow mana and defense as themed bars, read from the action bar.")
		.defaultEnabled(false));
	static final BoolSetting HIDE_ACTION_BAR = Settings.register(new BoolSetting("hud.statusbars.hide", Category.HUD, "Hide them in the action bar", true)
		.description("Remove health, mana, overflow and defense from the action bar text so they are not shown twice.").parent(FEATURE));
	static final BoolSetting SHOW_DEFENSE = Settings.register(new BoolSetting("hud.statusbars.defense", Category.HUD, "Show defense", true).parent(FEATURE));
	static final BoolSetting SHOW_OVERFLOW = Settings.register(new BoolSetting("hud.statusbars.overflow", Category.HUD, "Show overflow mana", true).parent(FEATURE));

	private static volatile int health = -1, maxHealth, mana = -1, maxMana, overflow = -1, defense = -1;
	private static volatile long seen;
	private static String healthText = "", manaText = "", overflowText = "", defenseText = "";
	private static String defenseLabel = "", overflowLabel = "";

	private StatusBars() {}

	static void init() {
		HudManager.register(new HudWidget("hud.statusbars", "Status bars", new Body(), 0.5f, 0.78f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock() && System.currentTimeMillis() - seen < 6_000));
	}

	/**
	 * Reads the stats from an action bar message and, if enabled, returns it without them. Returns the input when it
	 * has no stats or the feature is off. Called for every overlay message, so keep it cheap for non-matches.
	 */
	public static Component rewrite(Component message) {
		if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) return message;
		String plain = TextUtil.strip(message.getString());
		if (plain.indexOf('❤') < 0 && plain.indexOf('✎') < 0 && plain.indexOf('❈') < 0) return message;
		parse(plain);
		if (!HIDE_ACTION_BAR.enabled()) return message;
		return strip(message);
	}

	private static void parse(String plain) {
		Matcher m = HEALTH.matcher(plain);
		if (m.find()) {
			health = num(m.group(1) != null ? m.group(1) : m.group(3));
			maxHealth = num(m.group(2) != null ? m.group(2) : m.group(4));
			healthText = fmt(health) + "/" + fmt(maxHealth);
		}
		m = MANA.matcher(plain);
		if (m.find()) {
			mana = num(m.group(1) != null ? m.group(1) : m.group(3));
			maxMana = num(m.group(2) != null ? m.group(2) : m.group(4));
			manaText = fmt(mana) + "/" + fmt(maxMana);
		}
		m = OVERFLOW.matcher(plain);
		overflow = m.find() ? num(m.group(1) != null ? m.group(1) : m.group(2)) : -1;
		overflowText = overflow >= 0 ? fmt(overflow) : "";
		overflowLabel = overflow >= 0 ? overflowText + " overflow" : "";
		m = DEFENSE.matcher(plain);
		if (m.find()) {
			defense = num(m.group(1) != null ? m.group(1) : m.group(2));
			defenseText = fmt(defense);
			defenseLabel = defenseText + " Defense";
		}
		seen = System.currentTimeMillis();
	}

	/** The message with the stat parts cut out, keeping the styles of what is left. */
	private static Component strip(Component message) {
		// Match against the raw string so offsets line up with the visited pieces.
		String raw = message.getString();
		List<int[]> cuts = new ArrayList<>(4);
		for (Pattern p : ALL) {
			Matcher m = p.matcher(raw);
			while (m.find()) cuts.add(new int[] {m.start(), m.end()});
		}
		if (cuts.isEmpty()) return message;
		MutableComponent out = Component.empty();
		int[] pos = {0};
		message.visit((style, text) -> {
			int start = pos[0];
			int end = start + text.length();
			pos[0] = end;
			StringBuilder keep = new StringBuilder(text.length());
			for (int i = 0; i < text.length(); i++) {
				if (!cut(cuts, start + i)) keep.append(text.charAt(i));
			}
			if (!keep.isEmpty()) out.append(Component.literal(keep.toString()).withStyle(style));
			return Optional.empty();
		}, Style.EMPTY);
		return out;
	}

	private static boolean cut(List<int[]> cuts, int index) {
		for (int[] c : cuts) if (index >= c[0] && index < c[1]) return true;
		return false;
	}

	private static int num(String s) {
		try {
			return Integer.parseInt(s.replace(",", ""));
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	private static String fmt(int v) {
		return TextUtil.formatCoins(v);
	}

	/** Bars drawn from the cached values; no allocation while drawing. */
	private static final class Body extends UIComponent<Body> {
		private static final int BAR_W = 110, BAR_H = 11, GAP = 3;
		private final Anim hp = new Anim(1, 8), mp = new Anim(1, 8);

		Body() {
			this.width = BAR_W;
			this.height = BAR_H * 2 + GAP + 10;
		}

		@Override
		public void layout() {
			int rows = 2 + (SHOW_DEFENSE.enabled() || SHOW_OVERFLOW.enabled() ? 1 : 0);
			height = BAR_H * 2 + GAP + (rows > 2 ? font().lineHeight + GAP : 0);
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			float hf = maxHealth > 0 ? Math.clamp(health / (float) maxHealth, 0f, 1f) : 0.7f;
			float mf = maxMana > 0 ? Math.clamp(mana / (float) maxMana, 0f, 1f) : 0.7f;
			bar(g, y, hp.target(hf).get(), t.danger(), healthText.isEmpty() ? "Health" : healthText, t);
			bar(g, y + BAR_H + GAP, mp.target(mf).get(), t.accent(), manaText.isEmpty() ? "Mana" : manaText, t);
			int ty = y + BAR_H * 2 + GAP * 2;
			if (SHOW_DEFENSE.enabled() && !defenseText.isEmpty()) {
				g.text(font(), defenseLabel, x + 1, ty, t.textMuted(), false);
			}
			if (SHOW_OVERFLOW.enabled() && !overflowText.isEmpty()) {
				String s = overflowLabel;
				g.text(font(), s, x + width - font().width(s) - 1, ty, t.accent(), false);
			}
		}

		private void bar(GuiGraphicsExtractor g, int by, float fill, int color, String text, Theme t) {
			Draw.box(g, x, by, BAR_W, BAR_H, t.widget(), t.border());
			int fw = Math.round((BAR_W - 2) * fill);
			if (fw > 0) g.fillGradient(x + 1, by + 1, x + 1 + fw, by + BAR_H - 1, color, Colors.shade(color, 0.7f));
			g.centeredText(font(), text, x + BAR_W / 2, by + (BAR_H - font().lineHeight) / 2 + 1, t.text());
		}
	}
}
