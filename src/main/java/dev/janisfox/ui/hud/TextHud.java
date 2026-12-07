package dev.janisfox.ui.hud;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import dev.janisfox.Kumoe;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Builder for the most common HUD widget: a themed panel with an optional title and a few lines of text. The lines
 * come from a supplier that is re-evaluated at most every N client ticks (default 10) and only while the widget is
 * visible; between refreshes nothing is allocated per frame.
 *
 * <pre>{@code
 * TextHud.of("economy.purse", "Purse", () -> List.of(
 *         Component.literal("Purse: " + TextUtil.formatCoins(purse)),
 *         Component.literal("§7" + TextUtil.formatCoinsShort(rate.perHour()) + "/h")))
 *     .title("Purse")
 *     .refreshTicks(20)
 *     .at(0.02f, 0.30f)
 *     .showWhen(() -> SkyBlock.inSkyBlock() && FEATURE.isEnabled())
 *     .register();
 * }</pre>
 *
 * Lines may use formatting codes / styles; unstyled text uses the theme text color. An empty list hides the widget
 * (it still shows a placeholder in the HUD editor so it can be moved) and frees its slot in its HUD list. Gate the
 * widget with a {@code Feature} through {@link #showWhen}; the default list and order come from {@link HudDefaults}
 * (or {@link #dock}), and the player can move, scale and limit it to islands in the HUD editor.
 */
public final class TextHud {
	private static final int PAD = 5;
	private static int ticks;
	private static boolean tickHooked;
	private static long lastErrorLog;

	private final String id;
	private final String name;
	private final Supplier<List<Component>> lines;
	private Component title;
	private int refreshTicks = 10;
	private float x = 0.02f, y = 0.3f;
	private BooleanSupplier showWhen = () -> true;
	private int minWidth;
	private HudAnchor dock;
	private int dockOrder;
	private java.util.Collection<dev.janisfox.skyblock.Island> islands;
	private boolean hidden;

	private TextHud(String id, String name, Supplier<List<Component>> lines) {
		this.id = id;
		this.name = name;
		this.lines = lines;
	}

	/**
	 * @param id    unique HUD widget id (also the key in {@code hud.json}), e.g. {@code "economy.purse"}
	 * @param name  name shown in the HUD editor
	 * @param lines produces the text lines; called on the client thread at most every {@link #refreshTicks} ticks
	 */
	public static TextHud of(String id, String name, Supplier<List<Component>> lines) {
		return new TextHud(id, name, lines);
	}

	/** Header line drawn in the accent color above a divider. */
	public TextHud title(String title) {
		this.title = Component.literal(title);
		return this;
	}

	/** Minimum ticks (20 per second) between two evaluations of the supplier. Default 10. */
	public TextHud refreshTicks(int ticks) {
		this.refreshTicks = Math.max(1, ticks);
		return this;
	}

	/** Default position as a fraction of the free screen space (0 = left/top edge, 1 = right/bottom edge). */
	public TextHud at(float x, float y) {
		this.x = x;
		this.y = y;
		return this;
	}

	/** Only draw while this returns true. Evaluated every frame, so keep it cheap. */
	public TextHud showWhen(BooleanSupplier condition) {
		this.showWhen = condition;
		return this;
	}

	/** Minimum inner width in pixels, to stop the panel from jittering as values change. */
	public TextHud minWidth(int width) {
		this.minWidth = width;
		return this;
	}

	/** Default list (see {@link HudAnchor}) and position in it; otherwise derived from {@link #at}. */
	public TextHud dock(HudAnchor anchor, int order) {
		this.dock = anchor;
		this.dockOrder = order;
		return this;
	}

	/** Default islands the widget is limited to; the player can change them in the HUD editor. */
	public TextHud islands(dev.janisfox.skyblock.Island... islands) {
		this.islands = java.util.List.of(islands);
		return this;
	}

	/** Start hidden; the player turns it on in the HUD editor or the setup. */
	public TextHud hiddenByDefault() {
		this.hidden = true;
		return this;
	}

	/** Creates the widget without registering it. */
	public HudWidget build() {
		hookTicks();
		HudWidget w = new HudWidget(id, name, new Body(this), x, y).showWhen(showWhen);
		if (dock != null) w.dock(dock, dockOrder);
		if (islands != null) w.islands(islands);
		if (hidden) w.hiddenByDefault();
		return w;
	}

	/** Creates the widget and registers it with {@link HudManager}. */
	public HudWidget register() {
		return HudManager.register(build());
	}

	private static void hookTicks() {
		if (tickHooked) return;
		tickHooked = true;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> ticks++);
	}

	private static final class Body extends UIComponent<Body> implements HudWidget.Stretchable {
		private final TextHud cfg;
		private FormattedCharSequence[] seqs = new FormattedCharSequence[0];
		private FormattedCharSequence titleSeq;
		private int titleWidth;
		private int lineCount;
		private int contentWidth;
		private int lastRefresh = Integer.MIN_VALUE / 2;
		private boolean placeholder;
		private int stretch;

		Body(TextHud cfg) {
			this.cfg = cfg;
			if (cfg.title != null) titleSeq = cfg.title.getVisualOrderText();
		}

		@Override
		public void stretch(int width) {
			this.stretch = width;
		}

		@Override
		public void layout() {
			if (ticks - lastRefresh >= cfg.refreshTicks) refresh();
			boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
			if (lineCount == 0 && !editor) {
				width = 0;
				height = 0;
				return;
			}
			placeholder = lineCount == 0;
			int lh = font().lineHeight;
			int n = Math.max(1, lineCount);
			width = Math.max(cfg.minWidth, Math.max(contentWidth, titleWidth)) + PAD * 2;
			if (placeholder) width = Math.max(width, font().width(cfg.name) + PAD * 2);
			width = Math.max(width, stretch);
			height = PAD * 2 + n * (lh + 1) - 1 + (titleSeq != null ? lh + 4 : 0);
		}

		private void refresh() {
			lastRefresh = ticks;
			List<Component> list;
			try {
				list = cfg.lines.get();
			} catch (RuntimeException e) {
				long now = System.currentTimeMillis();
				if (now - lastErrorLog > 10_000) {
					lastErrorLog = now;
					Kumoe.LOGGER.error("HUD widget {} failed to build its lines", cfg.id, e);
				}
				list = null;
			}
			int count = list == null ? 0 : list.size();
			if (seqs.length != count) seqs = new FormattedCharSequence[count];
			contentWidth = 0;
			for (int i = 0; i < count; i++) {
				seqs[i] = list.get(i).getVisualOrderText();
				contentWidth = Math.max(contentWidth, font().width(seqs[i]));
			}
			lineCount = count;
			titleWidth = titleSeq == null ? 0 : font().width(titleSeq);
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			if (width == 0) return;
			Theme t = theme();
			Draw.rect(g, x, y, width, height, t.panel());
			Draw.border(g, x, y, width, height, t.border());
			int ty = y + PAD;
			if (titleSeq != null) {
				g.text(font(), titleSeq, x + PAD, ty, t.accent(), false);
				ty += font().lineHeight + 1;
				Draw.rect(g, x + PAD, ty, width - PAD * 2, 1, t.border());
				ty += 3;
			}
			if (placeholder) {
				g.text(font(), cfg.name, x + PAD, ty, t.textMuted(), false);
				return;
			}
			for (int i = 0; i < lineCount; i++) {
				g.text(font(), seqs[i], x + PAD, ty, t.text(), false);
				ty += font().lineHeight + 1;
			}
		}
	}
}
