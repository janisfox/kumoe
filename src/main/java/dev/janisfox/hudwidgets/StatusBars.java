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
import dev.janisfox.ui.hud.HudAnchor;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudWidget;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;

/**
 * Custom status HUD for SkyBlock: health (with absorption), mana (with overflow), defense and the XP bar as themed bars
 * above the hotbar, and the rest of the action bar (skill XP, ability names, ...) as its own line. While it is on, the
 * vanilla hearts, armor, food and air rows, the XP bar and the vanilla action bar are not drawn (see the {@code Hud}
 * mixin), so nothing is shown twice.
 *
 * <p>The numbers come from the action bar ({@link #rewrite} is called by the mixin for every overlay message). Until the
 * first action bar arrives (or outside the parts of SkyBlock that send one) health falls back to the player's own.
 */
public final class StatusBars {
	// Examples: "❤ 1,234/1,234", "1234/1234❤"
	private static final Pattern HEALTH = Patterns.compile("hudwidgets.StatusBars.HEALTH", "(?:❤\\s*([\\d,]+)/([\\d,]+)|([\\d,]+)/([\\d,]+)\\s*❤)\\s*");
	// Examples: "✎ 456/456 Mana", "456/456✎ Mana"
	private static final Pattern MANA = Patterns.compile("hudwidgets.StatusBars.MANA", "(?:✎\\s*([\\d,]+)/([\\d,]+)|([\\d,]+)/([\\d,]+)\\s*✎)(?:\\s*Mana)?\\s*");
	// Examples: "ʬ 120", "120ʬ" (overflow mana)
	private static final Pattern OVERFLOW = Patterns.compile("hudwidgets.StatusBars.OVERFLOW", "(?:ʬ\\s*([\\d,]+)|([\\d,]+)\\s*ʬ)\\s*");
	// Examples: "❈ 450 Defense", "450❈ Defense"
	private static final Pattern DEFENSE = Patterns.compile("hudwidgets.StatusBars.DEFENSE", "(?:❈\\s*([\\d,]+)|([\\d,]+)\\s*❈)\\s*Defense\\s*");
	private static final Pattern[] ALL = {HEALTH, MANA, OVERFLOW, DEFENSE};
	/** {@code current/max} anywhere, for the color fallback. */
	private static final Pattern SLASH = Patterns.compile("hudwidgets.StatusBars.SLASH", "([\\d,]+)/([\\d,]+)");
	/** Runs of spaces left where a stat was cut out. */
	private static final Pattern GAPS = Patterns.compile("hudwidgets.StatusBars.GAPS", "\\s{4,}");
	/** The vanilla action bar shows a message this long. */
	private static final long ACTION_MS = 3_000;

	public static final Feature FEATURE = Features.register(new Feature("hud.statusbars", Category.HUD, "Custom status HUD")
		.description("Replaces the vanilla hearts, armor, food, XP bar and action bar in SkyBlock with themed health, mana, "
			+ "defense and XP bars and a clean action bar line. Move them in the HUD editor.")
		.defaultEnabled(false));
	static final BoolSetting REPLACE_VANILLA = Settings.register(new BoolSetting("hud.statusbars.replace_vanilla", Category.HUD,
		"Hide the vanilla bars", true)
		.description("Do not draw the vanilla hearts, armor, food, air, XP bar and action bar while the custom HUD is shown.")
		.parent(FEATURE));
	public static final BoolSetting SHOW_XP = Settings.register(new BoolSetting("hud.statusbars.xp", Category.HUD, "Show the XP bar", true).parent(FEATURE));
	static final BoolSetting SHOW_DEFENSE = Settings.register(new BoolSetting("hud.statusbars.defense", Category.HUD, "Show defense", true).parent(FEATURE));
	static final BoolSetting SHOW_OVERFLOW = Settings.register(new BoolSetting("hud.statusbars.overflow", Category.HUD, "Show overflow mana", true).parent(FEATURE));
	public static final BoolSetting SHOW_ACTION = Settings.register(new BoolSetting("hud.statusbars.action_bar", Category.HUD,
		"Show the action bar line", true)
		.description("What is left of the action bar (skill XP, ability names, secrets, ...) as its own HUD line.").parent(FEATURE));

	private static volatile int health = -1, maxHealth, mana = -1, maxMana, overflow = -1, defense = -1;
	private static volatile long seen;
	private static String healthText = "", manaText = "", defenseText = "", overflowText = "";
	private static String healthShort = "", manaShort = "";
	private static Component action = Component.empty();
	private static FormattedCharSequence actionSeq = FormattedCharSequence.EMPTY;
	private static long actionAt;

	private StatusBars() {}

	static void init() {
		HudManager.register(new HudWidget("hud.statusbars", "Status bars", new Bars(), 0.5f, 0.9f)
			.dock(HudAnchor.BOTTOM, 0)
			.showWhen(StatusBars::active));
		HudManager.register(new HudWidget("hud.statusbars.action", "Action bar", new ActionLine(), 0.5f, 0.85f)
			.dock(HudAnchor.BOTTOM, 5)
			.group("hud.statusbars")
			.showWhen(() -> active() && SHOW_ACTION.get()
				&& (System.currentTimeMillis() - actionAt < ACTION_MS || Minecraft.getInstance().gui.screen() instanceof HudEditorScreen)));
		HudManager.setBottomReserve(() -> hidesVanilla() ? 26 : -1);
	}

	/** The custom HUD is on and the player is in SkyBlock. */
	private static boolean active() {
		return FEATURE.isEnabled() && SkyBlock.inSkyBlock();
	}

	/** True while the vanilla health / armor / food / air rows and the XP bar must not be drawn. */
	public static boolean hidesVanilla() {
		return active() && REPLACE_VANILLA.get();
	}

	/** True while the vanilla action bar must not be drawn (its text is shown by the custom line, if enabled). */
	public static boolean hidesActionBar() {
		return hidesVanilla();
	}

	/**
	 * Reads the stats from an action bar message and keeps the rest for the custom action bar line. Returns the message
	 * unchanged: when the custom HUD is on the vanilla action bar is not drawn at all. Called for every overlay message,
	 * so keep it cheap for non-matches.
	 */
	public static Component rewrite(Component message) {
		String legacy = legacy(message);
		record(legacy);
		if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) return message;
		String plain = TextUtil.strip(legacy);
		boolean symbols = plain.indexOf('❤') >= 0 || plain.indexOf('✎') >= 0 || plain.indexOf('❈') >= 0;
		boolean stats = symbols ? parse(plain) | parseByColor(legacy) : parseByColor(legacy);
		Component rest = stats ? strip(message) : message;
		if (!TextUtil.strip(rest.getString()).isBlank()) {
			action = rest;
			actionSeq = rest.getVisualOrderText();
			actionAt = System.currentTimeMillis();
		}
		return message;
	}

	/** Reads the stats by their symbols. True if anything was found. */
	private static boolean parse(String plain) {
		boolean found = false;
		Matcher m = HEALTH.matcher(plain);
		if (m.find()) {
			setHealth(num(m.group(1) != null ? m.group(1) : m.group(3)), num(m.group(2) != null ? m.group(2) : m.group(4)));
			found = true;
		}
		m = MANA.matcher(plain);
		if (m.find()) {
			setMana(num(m.group(1) != null ? m.group(1) : m.group(3)), num(m.group(2) != null ? m.group(2) : m.group(4)));
			found = true;
		}
		m = OVERFLOW.matcher(plain);
		overflow = m.find() ? num(m.group(1) != null ? m.group(1) : m.group(2)) : -1;
		overflowText = overflow > 0 ? fmt(overflow) + " ʬ" : "";
		m = DEFENSE.matcher(plain);
		if (m.find()) {
			defense = num(m.group(1) != null ? m.group(1) : m.group(2));
			defenseText = "❈ " + fmt(defense);
			found = true;
		}
		if (found) {
			seen = System.currentTimeMillis();
			lastSource = "symbols";
		}
		return found;
	}

	/**
	 * Fallback when the symbols are missing or different (resource pack glyphs, changed format): SkyBlock colors the
	 * stats, so a red or gold (absorption) {@code current/max} is health and an aqua one is mana. Only fills what the
	 * symbol pass did not find in this message.
	 */
	private static boolean parseByColor(String legacy) {
		StringBuilder plain = new StringBuilder(legacy.length());
		char[] colorAt = new char[legacy.length() + 1];
		char color = 'f';
		for (int i = 0; i < legacy.length(); i++) {
			char c = legacy.charAt(i);
			if (c == '§' && i + 1 < legacy.length()) {
				char code = Character.toLowerCase(legacy.charAt(++i));
				if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f')) color = code;
				else if (code == 'r') color = 'f';
				continue;
			}
			colorAt[plain.length()] = color;
			plain.append(c);
		}
		boolean healthDone = false, manaDone = false, found = false;
		Matcher m = SLASH.matcher(plain);
		while (m.find()) {
			char col = colorAt[m.start()];
			if (!healthDone && (col == 'c' || col == '6' || col == '4')) {
				if (!HEALTH.matcher(plain).find()) setHealth(num(m.group(1)), num(m.group(2)));
				healthDone = found = true;
			} else if (!manaDone && (col == 'b' || col == '3')) {
				if (!MANA.matcher(plain).find()) setMana(num(m.group(1)), num(m.group(2)));
				manaDone = found = true;
			}
		}
		if (found && !"symbols".equals(lastSource)) lastSource = "colors";
		if (found) seen = System.currentTimeMillis();
		return found;
	}

	private static void setHealth(int h, int max) {
		health = h;
		maxHealth = max;
		healthText = fmt(h) + "/" + fmt(max);
		healthShort = compact(h) + "/" + compact(max);
	}

	private static void setMana(int m, int max) {
		mana = m;
		maxMana = max;
		manaText = fmt(m) + "/" + fmt(max);
		manaShort = compact(m) + "/" + compact(max);
	}

	/** RGB of the legacy colors {@code §0} to {@code §f}. */
	private static final int[] LEGACY_RGB = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
		0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

	/** The text with its colors as legacy {@code §} codes, whether the server sent codes or styled components. */
	static String legacy(Component c) {
		StringBuilder sb = new StringBuilder();
		c.visit((style, text) -> {
			net.minecraft.network.chat.TextColor col = style.getColor();
			if (col != null) {
				int rgb = col.getValue() & 0xFFFFFF;
				for (int i = 0; i < LEGACY_RGB.length; i++) {
					if (LEGACY_RGB[i] == rgb) {
						sb.append('§').append("0123456789abcdef".charAt(i));
						break;
					}
				}
			}
			sb.append(text);
			return Optional.empty();
		}, Style.EMPTY);
		return sb.toString();
	}

	// ---------------------------------------------------------------- debugging (/km debug actionbar)

	private static final String[] RECENT = new String[6];
	private static int recentCount;
	private static long calls;
	private static String lastSource = "none";

	private static void record(String legacy) {
		calls++;
		if (recentCount > 0 && legacy.equals(RECENT[(recentCount - 1) % RECENT.length])) return;
		RECENT[recentCount++ % RECENT.length] = legacy;
	}

	/** Recent distinct action bars (oldest first) and what was read from them, for the debug command. */
	public static List<String> debugDump() {
		List<String> out = new ArrayList<>();
		out.add("action bar messages seen: " + calls + ", feature on: " + FEATURE.isEnabled() + ", in SkyBlock: " + SkyBlock.inSkyBlock());
		out.add("parsed by: " + lastSource + ", age: " + (seen == 0 ? "never" : (System.currentTimeMillis() - seen) + " ms"));
		out.add("health " + health + "/" + maxHealth + ", mana " + mana + "/" + maxMana + ", overflow " + overflow + ", defense " + defense);
		int n = Math.min(recentCount, RECENT.length);
		for (int i = recentCount - n; i < recentCount; i++) out.add("raw: " + escape(RECENT[i % RECENT.length]));
		return out;
	}

	/** {@code §} as {@code &}, everything outside printable ASCII as {@code \\uXXXX}, so odd glyphs are visible. */
	private static String escape(String s) {
		StringBuilder sb = new StringBuilder(s.length() + 16);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§') sb.append('&');
			else if (c >= 32 && c < 127) sb.append(c);
			else sb.append(String.format(java.util.Locale.ROOT, "\\u%04X", (int) c));
		}
		return sb.toString();
	}

	/**
	 * The message with the stat parts cut out, keeping the styles of what is left. The patterns run on the text without
	 * formatting codes (Hypixel colors parts of a stat separately, e.g. {@code "§a450§a❈ Defense"}) and the matches are
	 * mapped back to the raw text, so the codes inside a stat go with it.
	 */
	private static Component strip(Component message) {
		String raw = message.getString();
		StringBuilder plain = new StringBuilder(raw.length());
		int[] toRaw = new int[raw.length() + 1];
		for (int i = 0; i < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c == '§' && i + 1 < raw.length()) {
				i++;
				continue;
			}
			toRaw[plain.length()] = i;
			plain.append(c);
		}
		List<int[]> cuts = new ArrayList<>(4);
		for (Pattern p : ALL) {
			Matcher m = p.matcher(plain);
			while (m.find()) {
				if (m.end() > m.start()) cuts.add(new int[] {toRaw[m.start()], toRaw[m.end() - 1] + 1});
			}
		}
		if (cuts.isEmpty()) return message;
		List<Object[]> parts = new ArrayList<>();
		int[] pos = {0};
		message.visit((style, text) -> {
			int start = pos[0];
			pos[0] = start + text.length();
			StringBuilder keep = new StringBuilder(text.length());
			for (int i = 0; i < text.length(); i++) {
				if (!cut(cuts, start + i)) keep.append(text.charAt(i));
			}
			String k = GAPS.matcher(keep).replaceAll("   ");
			if (!k.isEmpty()) parts.add(new Object[] {style, k});
			return Optional.empty();
		}, Style.EMPTY);
		// drop the gaps the removed parts leave at the ends
		while (!parts.isEmpty() && TextUtil.strip((String) parts.getFirst()[1]).isBlank()) parts.removeFirst();
		while (!parts.isEmpty() && TextUtil.strip((String) parts.getLast()[1]).isBlank()) parts.removeLast();
		if (parts.isEmpty()) return Component.empty();
		parts.getFirst()[1] = ((String) parts.getFirst()[1]).stripLeading();
		parts.getLast()[1] = ((String) parts.getLast()[1]).stripTrailing();
		MutableComponent out = Component.empty();
		for (Object[] p : parts) out.append(Component.literal((String) p[1]).withStyle((Style) p[0]));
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
		return String.format(java.util.Locale.ROOT, "%,d", v);
	}

	/** {@code 950}, {@code 12.3k}, {@code 1.2M}: for labels that do not fit with full numbers. */
	private static String compact(int v) {
		if (Math.abs(v) < 1000) return String.valueOf(v);
		if (Math.abs(v) < 1_000_000) return trim(v / 1000.0) + "k";
		return trim(v / 1_000_000.0) + "M";
	}

	private static String trim(double d) {
		String s = String.format(java.util.Locale.ROOT, d >= 100 ? "%.0f" : "%.1f", d);
		return s.endsWith(".0") ? s.substring(0, s.length() - 2) : s;
	}

	/** Colors with a meaning of their own (not the accent): health red, mana blue, absorption gold, XP green. */
	private static final int HEALTH_COLOR = 0xFFE5484D, ABSORB_COLOR = 0xFFF5B83D, MANA_COLOR = 0xFF4F9DF7,
		OVERFLOW_COLOR = 0xFF9AD8FF, XP_COLOR = 0xFF7BD36A, DEFENSE_COLOR = 0xFF6FCF97;

	/**
	 * Health and mana side by side (like the vanilla heart and food rows) with defense and overflow mana as small labels
	 * above them, and the XP bar with the level at its end below. Every label has its own spot, so nothing overlaps
	 * whatever the numbers; values that do not fit their bar are shortened (12.3k). Bars animate towards their value.
	 */
	private static final class Bars extends UIComponent<Bars> {
		private static final int W = 182, BAR_H = 11, XP_H = 5, XP_ROW = 8, GAP = 2;
		private final Anim hp = new Anim(1, 8), mp = new Anim(1, 8), xp = new Anim(0, 8);
		private String levelText = "";
		private int lastLevel = -1;

		Bars() {
			this.width = W;
			this.height = BAR_H;
		}

		private int infoHeight() {
			boolean fresh = System.currentTimeMillis() - seen < 10_000;
			boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
			boolean def = SHOW_DEFENSE.get() && (editor || fresh && !defenseText.isEmpty());
			boolean over = SHOW_OVERFLOW.get() && (editor || fresh && !overflowText.isEmpty());
			return def || over ? font().lineHeight + 1 : 0;
		}

		@Override
		public void layout() {
			width = W;
			height = infoHeight() + BAR_H + (SHOW_XP.get() ? GAP + XP_ROW : 0);
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			LocalPlayer player = Minecraft.getInstance().player;
			boolean fresh = System.currentTimeMillis() - seen < 10_000;
			boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
			int half = (W - GAP) / 2;
			int mx = x + W - half;

			// defense above health, overflow mana above mana
			int info = infoHeight();
			if (info > 0) {
				int ty = y;
				if (SHOW_DEFENSE.get()) {
					String d = fresh && !defenseText.isEmpty() ? defenseText : editor ? "❈ Defense" : "";
					if (!d.isEmpty()) g.text(font(), d, x + 1, ty, DEFENSE_COLOR, true);
				}
				if (SHOW_OVERFLOW.get()) {
					String o = fresh && !overflowText.isEmpty() ? overflowText : editor ? "Overflow ʬ" : "";
					if (!o.isEmpty()) g.text(font(), o, x + W - 1 - font().width(o), ty, OVERFLOW_COLOR, true);
				}
			}
			int by = y + info;

			// health (falls back to the player's own when no action bar was read yet)
			float hf, absorb = 0;
			String hText;
			if (fresh && maxHealth > 0) {
				hf = Math.clamp(health / (float) maxHealth, 0f, 1f);
				absorb = health > maxHealth ? Math.clamp((health - maxHealth) / (float) maxHealth, 0f, 1f) : 0;
				hText = fits(healthText, half) ? healthText : healthShort;
			} else if (player != null) {
				float max = Math.max(1f, player.getMaxHealth());
				hf = Math.clamp(player.getHealth() / max, 0f, 1f);
				absorb = Math.clamp(player.getAbsorptionAmount() / max, 0f, 1f);
				hText = Math.round((player.getHealth() + player.getAbsorptionAmount()) / max * 100) + "%";
			} else {
				hf = 1f;
				hText = "Health";
			}
			bar(g, x, by, half, hp.target(hf).get(), HEALTH_COLOR, t);
			if (absorb > 0) fillEnd(g, x, by, half, absorb, ABSORB_COLOR);
			centered(g, hText, x, by, half, 0xFFFFFFFF);

			// mana (empty with a muted label until the action bar says otherwise)
			boolean manaKnown = fresh && maxMana > 0;
			float mf = manaKnown ? Math.clamp(mana / (float) maxMana, 0f, 1f) : 0f;
			bar(g, mx, by, half, mp.target(mf).get(), MANA_COLOR, t);
			String mText = manaKnown ? (fits(manaText, half) ? manaText : manaShort) : "Mana";
			centered(g, mText, mx, by, half, manaKnown ? 0xFFFFFFFF : t.textMuted());

			// XP bar with the level at its right end
			if (SHOW_XP.get() && player != null) {
				int xy = by + BAR_H + GAP;
				int level = player.experienceLevel;
				if (level != lastLevel) {
					lastLevel = level;
					levelText = level > 0 ? String.valueOf(level) : "";
				}
				int lw = levelText.isEmpty() ? 0 : font().width(levelText) + 4;
				int barY = xy + (XP_ROW - XP_H) / 2;
				Draw.box(g, x, barY, W - lw, XP_H, t.panel(), t.border());
				fill(g, x, barY, W - lw, XP_H, xp.target(Math.clamp(player.experienceProgress, 0f, 1f)).get(), XP_COLOR);
				if (lw > 0) g.text(font(), levelText, x + W - lw + 3, xy, XP_COLOR, true);
			}
		}

		private boolean fits(String s, int barW) {
			return font().width(s) <= barW - 6;
		}

		private void bar(GuiGraphicsExtractor g, int bx, int by, int bw, float f, int color, Theme t) {
			Draw.box(g, bx, by, bw, BAR_H, t.panel(), t.border());
			fill(g, bx, by, bw, BAR_H, f, color);
		}

		private void fill(GuiGraphicsExtractor g, int bx, int by, int bw, int bh, float f, int color) {
			int fw = Math.round((bw - 2) * f);
			if (fw <= 0) return;
			g.fillGradient(bx + 1, by + 1, bx + 1 + fw, by + bh - 1, Colors.shade(color, 1.1f), Colors.shade(color, 0.75f));
			Draw.rect(g, bx + 1, by + 1, fw, 1, Colors.withAlpha(0xFFFFFF, 0x30));
		}

		/** Absorption: the extra health over the right end of the full health bar. */
		private void fillEnd(GuiGraphicsExtractor g, int bx, int by, int bw, float f, int color) {
			int fw = Math.round((bw - 2) * f);
			if (fw <= 0) return;
			int right = bx + bw - 1;
			g.fillGradient(right - fw, by + 1, right, by + BAR_H - 1, Colors.shade(color, 1.1f), Colors.shade(color, 0.75f));
		}

		/** Label centered in a bar, vertically in the middle of the glyphs. */
		private void centered(GuiGraphicsExtractor g, String s, int bx, int by, int bw, int color) {
			int w = font().width(s);
			g.text(font(), s, bx + (bw - w) / 2, by + 2, color, true);
		}
	}

	/** The rest of the action bar as a single centered line on a small panel. */
	private static final class ActionLine extends UIComponent<ActionLine> {
		private static final int PAD = 4;

		@Override
		public void layout() {
			boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
			int w = action.getString().isBlank() && editor ? font().width("Action bar") : font().width(actionSeq);
			width = w + PAD * 2;
			height = font().lineHeight + PAD;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			long age = System.currentTimeMillis() - actionAt;
			float fade = age > ACTION_MS - 500 ? Math.clamp((ACTION_MS - age) / 500f, 0f, 1f) : 1f;
			boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
			if (editor && action.getString().isBlank()) {
				Draw.box(g, x, y, width, height, t.panel(), t.border());
				g.text(font(), "Action bar", x + PAD, y + PAD / 2 + 1, t.textMuted(), false);
				return;
			}
			if (fade <= 0.05f && !editor) return;
			int a = Math.round(255 * (editor ? 1f : fade));
			Draw.rect(g, x, y, width, height, Colors.withAlpha(t.panel(), Math.round(Colors.alpha(t.panel()) * fade)));
			g.text(font(), actionSeq, x + PAD, y + PAD / 2 + 1, Colors.withAlpha(0xFFFFFF, Math.max(a, 5)), true);
		}
	}
}
