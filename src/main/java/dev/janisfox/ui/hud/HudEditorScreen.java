package dev.janisfox.ui.hud;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.IslandGroup;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Slider;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.ui.widget.Toggle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * HUD editor. Widgets live in lists at the screen edges ({@link HudAnchor}); drag a widget to another place in a list
 * or into another list and the lists reflow live. Drop it in the middle of the screen (or hold Shift) to place it
 * freely, with snapping to the screen edges, the center and other free widgets.
 *
 * <p>The sidebar lists every widget by section: the eye toggles it, a click selects it. The selected widget's inspector
 * sets its list, scale and the islands it shows on. Scroll over a widget to scale it, right-click to hide it, R to reset
 * it, arrow keys to nudge a free widget (Shift: 10 px), Ctrl+Z to undo. Changes are saved when the screen closes.
 */
public class HudEditorScreen extends UIScreen {
	static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;
	private static final int SIDEBAR_W = 178;
	private static final int SNAP = 4;

	private enum Show {
		HERE("Here"), USED("Used"), ALL("All");

		final String label;

		Show(String label) {
			this.label = label;
		}
	}

	private static Show show = Show.HERE;
	private static boolean sidebarRight = true;
	private static boolean sidebarOpen = true;

	private HudWidget selected, dragging, hoveredWidget;

	/** Layout of one widget, for undo. */
	private record WidgetState(HudAnchor anchor, int order, float x, float y, float scale, boolean enabled, Set<Island> islands) {
		static WidgetState of(HudWidget w) {
			return new WidgetState(w.anchor, w.order, w.posX, w.posY, w.scale, w.enabled,
				w.islands == null ? null : EnumSet.copyOf(w.islands));
		}

		void applyTo(HudWidget w) {
			w.anchor = anchor;
			w.order = order;
			w.posX = x;
			w.posY = y;
			w.scale = scale;
			w.enabled = enabled;
			w.islands = islands == null ? null : EnumSet.copyOf(islands);
		}
	}

	private static final int UNDO_LIMIT = 50;
	/** Layouts before each change, newest first. */
	private final Deque<Map<String, WidgetState>> undo = new ArrayDeque<>();
	/** Layout after the last recorded change. */
	private Map<String, WidgetState> lastLayout = snapshot();
	private double grabX, grabY, pressX, pressY;
	private boolean dragStarted;
	private int mouseX, mouseY;
	private String query = "";
	private HudAnchor dropAnchor;
	/** Insertion line of the current drop target: x, y, width (or null). */
	private int[] dropLine;
	private Integer snapGuideX, snapGuideY;
	private final List<HudWidget> shown = new ArrayList<>();

	public HudEditorScreen(Screen parentScreen) {
		super(Component.literal("Edit HUD"), parentScreen);
	}

	@Override
	protected boolean centerRoot() {
		return false;
	}

	// ---------------------------------------------------------------- which widgets are on the canvas

	private boolean onCanvas(HudWidget w) {
		if (w == selected || w == dragging) return true;
		if (!w.enabled) return show == Show.ALL;
		return switch (show) {
			case HERE -> w.relevantHere() || (!SkyBlock.inSkyBlock() && HudManager.seen(w));
			case USED -> w.relevantHere() || HudManager.seen(w);
			case ALL -> true;
		};
	}

	private void collect() {
		shown.clear();
		for (HudWidget w : HudManager.widgets()) if (onCanvas(w)) shown.add(w);
	}

	private HudWidget widgetAt(double mx, double my) {
		HudWidget found = null;
		for (HudWidget w : shown) {
			int x = w.screenX(width), y = w.screenY(height);
			if (mx >= x && my >= y && mx < x + w.scaledWidth() && my < y + w.scaledHeight()) found = w; // topmost = last drawn
		}
		return found;
	}

	private boolean overSidebar(double mx, double my) {
		return sidebarOpen && root != null && root.contains(mx, my);
	}

	// ---------------------------------------------------------------- sidebar

	@Override
	protected UIComponent<?> build() {
		if (!sidebarOpen) return toolbar();
		int h = height - 8;
		Panel panel = new Panel(Component.literal("HUD")).width(SIDEBAR_W).height(h);
		panel.pos(sidebarRight ? width - SIDEBAR_W - 4 : 4, 4);

		Box top = Box.row().gap(3).add(
			new Button(show.label, b -> {
				show = Show.values()[(show.ordinal() + 1) % Show.values().length];
				refresh();
			}).height(14).tooltip("Which widgets are on the canvas:", "Here: the ones that show on this island",
				"Used: also every widget you have seen before", "All: every widget, also hidden ones").fill(),
			new Button(sidebarRight ? "◀" : "▶", b -> {
				sidebarRight = !sidebarRight;
				refresh();
			}).size(16, 14).tooltip("Move the sidebar to the other side"),
			new Button("✕", b -> {
				sidebarOpen = false;
				refresh();
			}).size(16, 14).tooltip("Hide the sidebar (Tab)"));
		panel.add(top.fill());

		Box body = Box.column().gap(2).scrollable();
		if (selected != null) inspector(body, selected);
		else widgetList(body);
		panel.add(body.fill().height(h - 60));

		Box bottom = Box.row().gap(3).add(
			new Button("Reset all", b -> confirmReset(b)).height(16).tooltip("Put every widget back into the default layout.").fill(),
			new Button("Done", b -> onClose()).accent().height(16).fill());
		panel.add(bottom.fill());
		return panel;
	}

	private boolean resetArmed;

	private void confirmReset(Button b) {
		if (!resetArmed) {
			resetArmed = true;
			b.text(Component.literal("Sure?"));
			return;
		}
		resetArmed = false;
		HudManager.resetAll();
		selected = null;
		refresh();
	}

	/** Collapsed sidebar: a small button to open it again. */
	private UIComponent<?> toolbar() {
		Box b = Box.row().gap(3).add(new Button("☰ HUD", x -> {
			sidebarOpen = true;
			refresh();
		}).height(16));
		b.pos(sidebarRight ? width - 60 : 4, 4);
		return b;
	}

	private void widgetList(Box body) {
		TextField search = new TextField().placeholder("Search widgets...").setText(query).onChange(s -> {
			query = s;
			refreshKeepFocus();
		});
		body.add(search.fill());
		String q = query.toLowerCase(Locale.ROOT).strip();
		Map<String, List<HudWidget>> groups = new LinkedHashMap<>();
		for (String g : HudDefaults.GROUPS.keySet()) groups.put(g, new ArrayList<>());
		for (HudWidget w : HudManager.widgets()) {
			if (!q.isEmpty() && !w.getName().getString().toLowerCase(Locale.ROOT).contains(q)) continue;
			groups.computeIfAbsent(w.group, k -> new ArrayList<>()).add(w);
		}
		for (var e : groups.entrySet()) {
			if (e.getValue().isEmpty()) continue;
			List<HudWidget> list = e.getValue();
			list.sort(Comparator.comparing((HudWidget w) -> !w.relevantHere()).thenComparing(w -> w.getName().getString()));
			body.add(new Label(HudDefaults.GROUPS.getOrDefault(e.getKey(), e.getKey())).color(() -> Theme.current.accent()));
			for (HudWidget w : list) body.add(new Row(w).fill());
		}
	}

	private void inspector(Box body, HudWidget w) {
		body.add(Box.row().gap(3).add(
			new Button("‹", b -> {
				selected = null;
				refresh();
			}).size(14, 14).tooltip("Back to the list"),
			new Label(w.getName()).color(() -> Theme.current.accent()).fill()).fill());
		body.add(new Label(w.relevantHere() ? "§aActive here" : "§7Not active here right now").fill());
		body.add(new Toggle("Visible", w.enabled, v -> w.enabled = v).fill());

		body.add(Spacer.divider().fill(), new Label("§7List"));
		Box anchors = Box.row().gap(2);
		for (HudAnchor a : HudAnchor.values()) {
			anchors.add(new Button((a == w.anchor ? "§l" : "§7") + a.glyph, b -> {
				w.setAnchor(a);
				if (a == HudAnchor.FREE) w.moveTo(w.layoutX, w.layoutY, width, height);
				refresh();
			}).height(14).tooltip(a.label + (a == HudAnchor.FREE ? ": place anywhere" : " list")).fill());
		}
		body.add(anchors.fill());
		body.add(new Slider("Scale", MIN_SCALE, MAX_SCALE, 0.1, w.scale, v -> w.setScale((float) v))
			.format(v -> String.format(Locale.ROOT, "%.0f%%", v * 100)).fill());

		body.add(Spacer.divider().fill(), new Label("§7Show on"));
		Island here = SkyBlock.island();
		Box quick = Box.row().gap(2).add(
			new Button(w.islands == null ? "§aEverywhere" : "Everywhere", b -> {
				w.setIslands(null);
				refresh();
			}).height(14).fill());
		if (here != Island.NONE) {
			quick.add(new Button("Only " + shortName(here), b -> {
				w.setIslands(EnumSet.of(here));
				refresh();
			}).height(14).tooltip("Show this widget only on " + here.displayName).fill());
		}
		body.add(quick.fill());
		Box groupRow = null;
		int inRow = 0;
		for (IslandGroup g : IslandGroup.values()) {
			if (groupRow == null || inRow == 2) {
				groupRow = Box.row().gap(2);
				body.add(groupRow.fill());
				inRow = 0;
			}
			boolean all = w.islands != null && w.islands.containsAll(g.islands());
			groupRow.add(new Button((all ? "§a✔ " : "") + g.label, b -> {
				Set<Island> s = w.islands == null ? EnumSet.noneOf(Island.class) : EnumSet.copyOf(w.islands);
				if (all) s.removeAll(g.islands());
				else s.addAll(g.islands());
				w.setIslands(s);
				refresh();
			}).height(14).fill());
			inRow++;
		}
		body.add(new Label("§8Islands").fill());
		for (Island i : IslandGroup.selectable()) {
			boolean on = w.islands != null && w.islands.contains(i);
			body.add(new Toggle(i.displayName, on, v -> {
				Set<Island> s = w.islands == null ? EnumSet.noneOf(Island.class) : EnumSet.copyOf(w.islands);
				if (v) s.add(i);
				else s.remove(i);
				w.setIslands(s);
			}).fill());
		}
		body.add(Spacer.divider().fill(), new Button("Reset widget", b -> {
			w.reset();
			refresh();
		}).height(16).fill());
	}

	private static String shortName(Island i) {
		String n = i.displayName.replace("The ", "");
		return n.length() > 12 ? n.substring(0, 11) + "…" : n;
	}

	private void refresh() {
		if (Minecraft.getInstance().gui.screen() == this) {
			setFocus(null);
			root = build();
		}
	}

	/** Rebuilds without losing the search field's focus. */
	private void refreshKeepFocus() {
		root = build();
		UIComponent<?> field = findField(root);
		if (field != null) setFocus(field);
	}

	private static UIComponent<?> findField(UIComponent<?> c) {
		if (c instanceof TextField) return c;
		if (c instanceof UIContainer<?> box) {
			for (UIComponent<?> ch : box.children()) {
				UIComponent<?> f = findField(ch);
				if (f != null) return f;
			}
		}
		return null;
	}

	/** One widget in the sidebar list: status dot, name, list glyph and an eye toggle. */
	private final class Row extends UIComponent<Row> {
		private final HudWidget w;

		Row(HudWidget w) {
			this.w = w;
			height(13);
			tooltip(() -> List.of(w.getName(),
				Component.literal(w.relevantHere() ? "§aActive here" : "§7Not active here right now"),
				Component.literal("§7List: " + w.anchor.label + (w.islands == null ? "" : " · " + w.islands.size() + " island(s)")),
				Component.literal("§8Click to edit · eye to show/hide")));
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (mx >= x + width - 14) w.enabled = !w.enabled;
			else {
				selected = w;
				refresh();
			}
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mx, int my, float delta) {
			Theme t = theme();
			if (hovered) Draw.rect(g, x, y, width, height, t.widgetHover());
			Draw.rect(g, x + 2, y + 5, 3, 3, w.relevantHere() ? t.success() : t.border());
			int color = w.enabled ? t.text() : t.textDisabled();
			String name = w.getName().getString();
			int max = width - 34;
			if (font().width(name) > max) name = font().plainSubstrByWidth(name, max - 6) + "…";
			g.text(font(), name, x + 8, y + 3, color, false);
			g.text(font(), w.anchor.glyph, x + width - 26, y + 3, t.textMuted(), false);
			g.text(font(), w.enabled ? "◉" : "○", x + width - 12, y + 3, w.enabled ? t.accent() : t.textDisabled(), false);
		}
	}

	// ---------------------------------------------------------------- canvas

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (Minecraft.getInstance().level == null) super.extractBackground(g, mouseX, mouseY, delta);
		else g.fill(0, 0, width, height, 0x38000000); // keep the world visible behind the widgets
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		Theme t = Theme.current;
		collect();
		if (dragging != null && dragStarted) updateDrop(mouseX, mouseY);
		HudLayout.arrange(shown, width, height, HudManager.EQUAL_WIDTHS.get());

		if (dragging != null && dragStarted) drawZones(g, t);
		hoveredWidget = dragging != null ? dragging : overSidebar(mouseX, mouseY) ? null : widgetAt(mouseX, mouseY);

		for (HudWidget w : shown) {
			if (w == dragging && dragStarted && w.anchor.isList()) {
				// the slot it would drop into, then the widget itself under the cursor
				Draw.rect(g, w.layoutX, w.layoutY, w.scaledWidth(), w.scaledHeight(), Colors.withAlpha(t.accent(), 0x30));
				Draw.border(g, w.layoutX, w.layoutY, w.scaledWidth(), w.scaledHeight(), Colors.withAlpha(t.accent(), 0x90));
				continue;
			}
			drawWidget(g, w, w.screenX(width), w.screenY(height), delta, t);
		}
		if (dragging != null && dragStarted && dragging.anchor.isList()) {
			int x = (int) Math.round(mouseX - grabX), y = (int) Math.round(mouseY - grabY);
			drawWidget(g, dragging, x, y, delta, t);
		}
		if (snapGuideX != null) Draw.rect(g, snapGuideX, 0, 1, height, Colors.withAlpha(t.accent(), 0xA0));
		if (snapGuideY != null) Draw.rect(g, 0, snapGuideY, width, 1, Colors.withAlpha(t.accent(), 0xA0));

		if (hoveredWidget != null && !(dragging != null && dragStarted)) {
			HudWidget w = hoveredWidget;
			String info = w.getName().getString() + String.format(Locale.ROOT, " · %s · %.0f%%", w.anchor.label, w.scale * 100)
				+ (w.enabled ? "" : " · hidden");
			int x = w.screenX(width), y = w.screenY(height);
			int ty = y - 11 >= 0 ? y - 11 : y + w.scaledHeight() + 3;
			int tw = font.width(info);
			int tx = Math.clamp(x, 2, Math.max(2, width - tw - 2));
			Draw.rect(g, tx - 2, ty - 2, tw + 4, 12, 0xC0000000);
			g.text(font, info, tx, ty, t.text(), false);
		}

		if (shown.isEmpty()) {
			g.centeredText(font, "No widgets on this island yet. Use the sidebar to show more.", width / 2, height / 2 - 4, t.textMuted());
		}
		// one line when it fits next to the sidebar, otherwise two
		int left = sidebarOpen && !sidebarRight ? SIDEBAR_W + 8 : 0;
		int avail = width - (sidebarOpen ? SIDEBAR_W + 8 : 0);
		String help1 = "Drag into a list · Shift: place freely · Scroll: scale · Right-click: hide";
		String help2 = "R: reset · Ctrl+Z: undo · Arrows: nudge · Tab: sidebar";
		String one = help1 + " · " + help2;
		List<String> helpLines = font.width(one) + 8 <= avail ? List.of(one) : List.of(help1, help2);
		int hy = height - 12 * helpLines.size();
		for (String line : helpLines) {
			int hw = font.width(line);
			g.text(font, line, Math.max(left + 2, left + (avail - hw) / 2), hy, t.textMuted(), false);
			hy += 12;
		}

		if (root != null) {
			// sidebar (or its open button) on top of the widgets
			root.layout();
			root.render(g, mouseX, mouseY, delta);
		}
	}

	private void drawWidget(GuiGraphicsExtractor g, HudWidget w, int x, int y, float delta, Theme t) {
		g.pose().pushMatrix();
		g.pose().translate(x, y);
		g.pose().scale(w.scale);
		w.layout();
		w.getContent().setPosition(0, 0);
		Theme prev = Theme.beginHud();
		try {
			w.getContent().render(g, Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, delta);
		} finally {
			Theme.endHud(prev);
		}
		g.pose().popMatrix();
		int ww = w.scaledWidth(), wh = w.scaledHeight();
		if (!w.enabled) Draw.rect(g, x, y, ww, wh, 0xB0000000);
		else if (!w.relevantHere()) Draw.rect(g, x, y, ww, wh, 0x60000000);
		int border = w == selected || w == hoveredWidget ? t.accent() : w.enabled ? Colors.withAlpha(t.text(), 0x50) : t.danger();
		Draw.border(g, x - 1, y - 1, ww + 2, wh + 2, border);
	}

	/** Translucent drop zones of the lists while dragging; the active one is highlighted. */
	private void drawZones(GuiGraphicsExtractor g, Theme t) {
		int zw = zoneW(), th = zoneTop(), bh = zoneBottom();
		zone(g, t, 0, 0, zw, height, HudAnchor.LEFT);
		zone(g, t, width - zw, 0, zw, height, HudAnchor.RIGHT);
		zone(g, t, zw, 0, width - 2 * zw, th, HudAnchor.TOP);
		zone(g, t, zw, bh, width - 2 * zw, height - bh, HudAnchor.BOTTOM);
		if (dropLine != null) Draw.rect(g, dropLine[0], dropLine[1], dropLine[2], 2, t.accent());
	}

	private void zone(GuiGraphicsExtractor g, Theme t, int x, int y, int w, int h, HudAnchor a) {
		boolean active = dropAnchor == a;
		Draw.rect(g, x, y, w, h, Colors.withAlpha(t.accent(), active ? 0x28 : 0x0C));
		String label = a.glyph + " " + a.label;
		g.centeredText(font, label, x + w / 2, y + h / 2 - 4, Colors.withAlpha(t.text(), active ? 0xE0 : 0x60));
	}

	private int zoneW() { return Math.max(60, width / 5); }
	private int zoneTop() { return Math.max(30, height / 5); }
	private int zoneBottom() { return height - Math.max(40, height / 4); }

	private HudAnchor zoneAt(double mx, double my, boolean shift) {
		if (shift) return HudAnchor.FREE;
		if (mx < zoneW()) return HudAnchor.LEFT;
		if (mx >= width - zoneW()) return HudAnchor.RIGHT;
		if (my < zoneTop()) return HudAnchor.TOP;
		if (my >= zoneBottom()) return HudAnchor.BOTTOM;
		return HudAnchor.FREE;
	}

	/**
	 * Works out where the dragged widget would land and moves it there (so the lists reflow live): into a list next to
	 * the nearest widget of that list, or to a free position with snapping.
	 */
	private void updateDrop(int mx, int my) {
		HudWidget w = dragging;
		boolean shift = Minecraft.getInstance().hasShiftDown();
		dropAnchor = zoneAt(mx, my, shift);
		dropLine = null;
		snapGuideX = snapGuideY = null;
		if (dropAnchor == HudAnchor.FREE) {
			w.anchor = HudAnchor.FREE;
			w.layout();
			int x = (int) Math.round(mx - grabX), y = (int) Math.round(my - grabY);
			int[] snapped = snap(w, x, y);
			w.moveTo(snapped[0], snapped[1], width, height);
			return;
		}
		// lay out the target list without the dragged widget and find the nearest neighbour
		List<HudWidget> others = new ArrayList<>();
		for (HudWidget o : shown) if (o != w) others.add(o);
		HudLayout.arrange(others, width, height, HudManager.EQUAL_WIDTHS.get());
		HudWidget nearest = null;
		double best = Double.MAX_VALUE;
		for (HudWidget o : others) {
			if (o.anchor != dropAnchor || o.scaledHeight() <= 0) continue;
			double cx = o.layoutX + o.scaledWidth() / 2.0, cy = o.layoutY + o.scaledHeight() / 2.0;
			double d = Math.abs(cx - mx) * 0.5 + Math.abs(cy - my);
			if (d < best) {
				best = d;
				nearest = o;
			}
		}
		w.anchor = dropAnchor;
		if (nearest == null) {
			w.order = dropAnchor == HudAnchor.BOTTOM ? -1_000_000 : HudManager.nextOrder(dropAnchor);
			return;
		}
		boolean upward = dropAnchor == HudAnchor.BOTTOM;
		boolean before = upward ? my > nearest.layoutY + nearest.scaledHeight() / 2.0 : my < nearest.layoutY + nearest.scaledHeight() / 2.0;
		w.order = nearest.order + (before ? -1 : 1);
		int lineY = (before ^ upward) ? nearest.layoutY - 2 : nearest.layoutY + nearest.scaledHeight() + 1;
		dropLine = new int[] {nearest.layoutX, lineY, nearest.scaledWidth()};
	}

	/** Snaps a free widget's edges to the screen margins, the screen center and the edges of other free widgets. */
	private int[] snap(HudWidget w, int x, int y) {
		int ww = w.scaledWidth(), wh = w.scaledHeight();
		List<Integer> xs = new ArrayList<>(List.of(HudLayout.MARGIN, width - HudLayout.MARGIN, width / 2));
		List<Integer> ys = new ArrayList<>(List.of(HudLayout.MARGIN, height - HudLayout.MARGIN, height / 2));
		for (HudWidget o : shown) {
			if (o == w || o.anchor.isList()) continue;
			int ox = o.screenX(width), oy = o.screenY(height);
			xs.add(ox);
			xs.add(ox + o.scaledWidth());
			ys.add(oy);
			ys.add(oy + o.scaledHeight());
		}
		int bestDx = SNAP + 1, bestDy = SNAP + 1, sx = x, sy = y;
		for (int gx : xs) {
			for (int edge : new int[] {x, x + ww / 2, x + ww}) {
				int d = gx - edge;
				if (Math.abs(d) < Math.abs(bestDx)) {
					bestDx = d;
					snapGuideX = gx;
				}
			}
		}
		for (int gy : ys) {
			for (int edge : new int[] {y, y + wh / 2, y + wh}) {
				int d = gy - edge;
				if (Math.abs(d) < Math.abs(bestDy)) {
					bestDy = d;
					snapGuideY = gy;
				}
			}
		}
		if (Math.abs(bestDx) <= SNAP) sx = x + bestDx;
		else snapGuideX = null;
		if (Math.abs(bestDy) <= SNAP) sy = y + bestDy;
		else snapGuideY = null;
		return new int[] {sx, sy};
	}

	/** Renumbers a list so orders are spaced by 10 again (keeps hidden widgets in their relative place). */
	private static void renumber(HudAnchor anchor) {
		if (!anchor.isList()) return;
		List<HudWidget> list = new ArrayList<>();
		for (HudWidget w : HudManager.widgets()) if (w.anchor == anchor) list.add(w);
		list.sort(Comparator.comparingInt(HudWidget::order).thenComparing(HudWidget::getId));
		int o = 10;
		for (HudWidget w : list) {
			w.order = o;
			o += 10;
		}
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		checkpoint();
		if (overSidebar(event.x(), event.y()) || (!sidebarOpen && root != null && root.contains(event.x(), event.y()))) {
			return super.mouseClicked(event, doubleClick);
		}
		setFocus(null);
		HudWidget w = widgetAt(event.x(), event.y());
		if (w == null) {
			if (selected != null && event.button() == 0) {
				selected = null;
				refresh();
			}
			return true;
		}
		if (event.button() == 0) {
			dragging = w;
			dragStarted = false;
			pressX = event.x();
			pressY = event.y();
			grabX = event.x() - w.screenX(width);
			grabY = event.y() - w.screenY(height);
			if (selected != w) {
				selected = w;
				refresh();
			}
		} else if (event.button() == 1) {
			w.enabled = !w.enabled;
			refresh();
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			if (!dragStarted && Math.hypot(event.x() - pressX, event.y() - pressY) > 3) dragStarted = true;
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null && event.button() == 0) {
			if (dragStarted) {
				updateDrop((int) event.x(), (int) event.y());
				renumber(dragging.anchor);
			}
			dragging = null;
			dragStarted = false;
			dropAnchor = null;
			dropLine = null;
			snapGuideX = snapGuideY = null;
			refresh();
			return true;
		}
		return super.mouseReleased(event);
	}

	// ---------------------------------------------------------------- undo

	private static Map<String, WidgetState> snapshot() {
		Map<String, WidgetState> out = new LinkedHashMap<>();
		for (HudWidget w : HudManager.widgets()) out.put(w.getId(), WidgetState.of(w));
		return out;
	}

	/**
	 * Records the layout before the last change. Called at the start of every click, scroll and key press, so every way
	 * of changing a widget (dragging, the sidebar, keys, "Reset all") becomes one undo step without hooking each of them.
	 */
	private void checkpoint() {
		Map<String, WidgetState> now = snapshot();
		if (now.equals(lastLayout)) return;
		undo.push(lastLayout);
		while (undo.size() > UNDO_LIMIT) undo.removeLast();
		lastLayout = now;
	}

	private boolean undo() {
		checkpoint();
		Map<String, WidgetState> previous = undo.poll();
		if (previous == null) return false;
		for (HudWidget w : HudManager.widgets()) {
			WidgetState st = previous.get(w.getId());
			if (st != null) st.applyTo(w);
		}
		lastLayout = previous;
		refresh();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		checkpoint();
		if (overSidebar(mx, my)) return super.mouseScrolled(mx, my, scrollX, scrollY);
		HudWidget w = widgetAt(mx, my);
		if (w == null) return false;
		int x = w.screenX(width), y = w.screenY(height);
		w.setScale(w.scale + (float) Math.signum(scrollY) * 0.1f);
		if (!w.anchor.isList()) w.moveTo(x, y, width, height); // keep the top-left in place
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		checkpoint();
		if (getFocus() == null) {
			int key = event.key();
			if (key == InputConstants.KEY_Z && event.hasControlDownWithQuirk()) {
				undo();
				return true;
			}
			HudWidget target = hoveredWidget != null ? hoveredWidget : selected;
			if (key == InputConstants.KEY_TAB) {
				sidebarOpen = !sidebarOpen;
				refresh();
				return true;
			}
			if (key == InputConstants.KEY_R && target != null) {
				target.reset();
				refresh();
				return true;
			}
			if ((key == InputConstants.KEY_DELETE || key == InputConstants.KEY_H) && target != null) {
				target.enabled = !target.enabled;
				refresh();
				return true;
			}
			if (selected != null && !selected.anchor.isList()) {
				int step = event.hasShiftDown() ? 10 : 1;
				int dx = key == InputConstants.KEY_LEFT ? -step : key == InputConstants.KEY_RIGHT ? step : 0;
				int dy = key == InputConstants.KEY_UP ? -step : key == InputConstants.KEY_DOWN ? step : 0;
				if (dx != 0 || dy != 0) {
					selected.moveTo(selected.screenX(width) + dx, selected.screenY(height) + dy, width, height);
					return true;
				}
			}
			if (event.isEscape() && selected != null) {
				selected = null;
				refresh();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		HudManager.save();
	}
}
