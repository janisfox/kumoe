package dev.janisfox.scoreboard;

import java.util.List;

import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.hud.HudWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Draws the custom scoreboard: a header with the board title (and profile type), then the rows of
 * {@link CustomScoreboard} as a table (muted labels on the left, colored values right-aligned) or inline
 * ({@code Label: value}), with dividers between sections. The text is turned into draw-ready sequences only when the
 * rows change.
 */
final class ScoreboardBody extends UIComponent<ScoreboardBody> implements HudWidget.Stretchable {
	private static final int PAD = 5, LINE = 10, DIVIDER = 5, COL_GAP = 10;

	private int builtVersion = -1;
	private boolean builtInline, builtHeader;
	private String builtTitle = "";
	private FormattedCharSequence title, badge;
	private int titleW, badgeW;
	private FormattedCharSequence[] labels = new FormattedCharSequence[0], values = new FormattedCharSequence[0];
	private int[] labelW = new int[0], valueW = new int[0];
	private boolean[] divider = new boolean[0];
	private int count, contentW, stretch;

	@Override
	public void stretch(int width) {
		this.stretch = width;
	}

	@Override
	public void layout() {
		rebuild();
		boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
		if (count == 0 && !editor) {
			width = height = 0;
			return;
		}
		int h = PAD * 2 - 1;
		if (builtHeader) h += LINE + 4;
		if (count == 0) h += LINE;
		for (int i = 0; i < count; i++) h += divider[i] ? DIVIDER : LINE;
		width = Math.max(Math.max(contentW, builtHeader ? titleW + badgeW + COL_GAP : 0), 90) + PAD * 2;
		width = Math.max(width, stretch);
		height = h;
	}

	private void rebuild() {
		boolean inline = ScoreboardModule.ALIGN.get() == ScoreboardModule.Align.INLINE;
		boolean header = ScoreboardModule.HEADER.get();
		String rawTitle = SkyBlock.scoreboardTitle();
		if (builtVersion == CustomScoreboard.version() && builtInline == inline && builtHeader == header && rawTitle.equals(builtTitle)) return;
		builtVersion = CustomScoreboard.version();
		builtInline = inline;
		builtHeader = header;
		builtTitle = rawTitle;

		// "SKYBLOCK CO-OP" / "SKYBLOCK ♲": the name in the accent color, the profile type as a muted badge
		String name = rawTitle.isEmpty() ? "SKYBLOCK" : rawTitle;
		String extra = "";
		int sp = name.indexOf(' ');
		if (sp > 0) {
			extra = name.substring(sp + 1).strip();
			name = name.substring(0, sp);
		}
		title = Component.literal(name).withStyle(s -> s.withBold(true)).getVisualOrderText();
		titleW = font().width(title);
		badge = Component.literal(extra).getVisualOrderText();
		badgeW = extra.isEmpty() ? 0 : font().width(badge);

		List<ScoreboardElement.Row> rows = CustomScoreboard.rows();
		count = rows.size();
		if (labels.length < count) {
			labels = new FormattedCharSequence[count];
			values = new FormattedCharSequence[count];
			labelW = new int[count];
			valueW = new int[count];
			divider = new boolean[count];
		}
		int maxLabel = 0, maxValue = 0, maxFull = 0;
		for (int i = 0; i < count; i++) {
			ScoreboardElement.Row r = rows.get(i);
			divider[i] = r == null;
			if (r == null) continue;
			if (r.label() == null) {
				labels[i] = null;
				values[i] = r.value().getVisualOrderText();
				valueW[i] = font().width(values[i]);
				maxFull = Math.max(maxFull, valueW[i]);
			} else if (inline) {
				labels[i] = null;
				values[i] = Component.literal("§7").append(r.label()).append("§7: §r").append(r.value()).getVisualOrderText();
				valueW[i] = font().width(values[i]);
				maxFull = Math.max(maxFull, valueW[i]);
			} else {
				labels[i] = r.label().getVisualOrderText();
				values[i] = r.value().getVisualOrderText();
				labelW[i] = font().width(labels[i]);
				valueW[i] = font().width(values[i]);
				maxLabel = Math.max(maxLabel, labelW[i]);
				maxValue = Math.max(maxValue, valueW[i]);
			}
		}
		contentW = Math.max(maxFull, maxLabel > 0 ? maxLabel + COL_GAP + maxValue : maxValue);
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (width == 0) return;
		Theme t = theme();
		Draw.rect(g, x, y, width, height, t.panel());
		int ty = y + PAD;
		if (builtHeader) {
			Draw.rect(g, x, y, width, PAD + LINE + 2, t.panelHeader());
			g.text(font(), title, x + PAD, ty, t.accent(), false);
			if (badgeW > 0) g.text(font(), badge, x + width - PAD - badgeW, ty, t.textMuted(), false);
			ty += LINE + 2;
			Draw.rect(g, x, ty - 1, width, 1, t.border());
			ty += 3;
		}
		Draw.border(g, x, y, width, height, t.border());
		if (count == 0) {
			g.text(font(), "Custom scoreboard", x + PAD, ty, t.textMuted(), false);
			return;
		}
		int right = x + width - PAD;
		for (int i = 0; i < count; i++) {
			if (divider[i]) {
				Draw.rect(g, x + PAD, ty + 1, width - PAD * 2, 1, dev.janisfox.ui.Colors.withAlpha(t.border(), 0x90));
				ty += DIVIDER;
				continue;
			}
			if (labels[i] == null) {
				g.text(font(), values[i], x + PAD, ty, t.text(), false);
			} else {
				g.text(font(), labels[i], x + PAD, ty, t.textMuted(), false);
				g.text(font(), values[i], right - valueW[i], ty, t.text(), false);
			}
			ty += LINE;
		}
	}
}
