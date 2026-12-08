package dev.janisfox.ui.hud;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.mixin.hud.BossHealthOverlayAccessor;
import dev.janisfox.scoreboard.ScoreboardModule;
import net.minecraft.client.Minecraft;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;

/**
 * Places the widgets of every list {@link HudAnchor}. Runs once per frame on the widgets that will be drawn, so a widget
 * that hides itself (no lines, wrong island, turned off) frees its slot immediately and the rest of the list closes up.
 *
 * <p>The lists keep clear of vanilla HUD parts: the left column wraps before the chat area, the right column starts below
 * the status effect icons and jumps over the vanilla sidebar, the top list starts below boss bars and the bottom list
 * sits above the hotbar, health and action bar.
 */
final class HudLayout {
	static final int MARGIN = 4;
	static final int GAP = 3;
	/** Height kept free at the bottom-left for chat. */
	private static final int CHAT_RESERVE = 118;
	/** Distance from the bottom edge to the bottom of the bottom list (hotbar 22, health/food rows, action bar). */
	private static final int BOTTOM_RESERVE = 76;

	/** Vertical span the right list must not cover, or null. */
	record Zone(int top, int bottom) {}

	/** Replaces {@link #BOTTOM_RESERVE} while it returns 0 or more (the custom status HUD hides the vanilla rows). */
	static java.util.function.IntSupplier bottomOverride = () -> -1;

	private HudLayout() {}

	private static int bottomReserve() {
		int r = bottomOverride.getAsInt();
		return r >= 0 ? r : BOTTOM_RESERVE;
	}

	/**
	 * Computes {@link HudWidget#layoutX}/{@code layoutY} of every list widget in {@code widgets} (which must already be
	 * filtered to the ones that will be drawn) and stretches the widgets of a list to a shared width when enabled.
	 */
	static void arrange(List<HudWidget> widgets, int sw, int sh, boolean equalWidths) {
		Map<HudAnchor, List<HudWidget>> byAnchor = new EnumMap<>(HudAnchor.class);
		for (HudWidget w : widgets) {
			if (!w.anchor.isList()) continue;
			w.stretch(0);
			w.layout();
			if (w.scaledHeight() <= 0 || w.scaledWidth() <= 0) continue;
			byAnchor.computeIfAbsent(w.anchor, a -> new ArrayList<>()).add(w);
		}
		Comparator<HudWidget> byOrder = Comparator.comparingInt(HudWidget::order).thenComparing(HudWidget::getId);
		for (var e : byAnchor.entrySet()) {
			List<HudWidget> list = e.getValue();
			list.sort(byOrder);
			switch (e.getKey()) {
				case LEFT -> columns(list, MARGIN, sh - CHAT_RESERVE, sw, false, null, equalWidths);
				case RIGHT -> columns(list, topOfRight(), sh - MARGIN, sw, true, sidebarZone(sh), equalWidths);
				case TOP -> centered(list, topOfTop(), sw, false, equalWidths);
				case BOTTOM -> centered(list, sh - bottomReserve(), sw, true, equalWidths);
				default -> {}
			}
		}
	}

	/** Fills columns top-down; a new column starts when the next widget would pass {@code limit}. */
	private static void columns(List<HudWidget> list, int top, int limit, int sw, boolean fromRight, Zone skip, boolean equal) {
		limit = Math.max(limit, top + 60);
		List<List<HudWidget>> cols = new ArrayList<>();
		List<int[]> ys = new ArrayList<>();
		List<HudWidget> col = new ArrayList<>();
		List<Integer> colYs = new ArrayList<>();
		int y = top;
		// extra columns may use at most half the screen, so the left and right lists never grow into each other
		int budget = sw / 2 - MARGIN - GAP, used = 0, curW = 0;
		for (HudWidget w : list) {
			int h = w.scaledHeight();
			if (skip != null && y < skip.bottom() && y + h > skip.top()) y = skip.bottom() + GAP;
			boolean room = used + curW + GAP + w.scaledWidth() <= budget;
			if (y + h > limit && !col.isEmpty() && room) {
				used += curW + GAP;
				curW = 0;
				cols.add(col);
				ys.add(colYs.stream().mapToInt(Integer::intValue).toArray());
				col = new ArrayList<>();
				colYs = new ArrayList<>();
				y = top;
				if (skip != null && y < skip.bottom() && y + h > skip.top()) y = skip.bottom() + GAP;
			}
			col.add(w);
			colYs.add(y);
			curW = Math.max(curW, w.scaledWidth());
			y += h + GAP;
		}
		if (!col.isEmpty()) {
			cols.add(col);
			ys.add(colYs.stream().mapToInt(Integer::intValue).toArray());
		}
		int x = fromRight ? sw - MARGIN : MARGIN;
		for (int c = 0; c < cols.size(); c++) {
			List<HudWidget> cl = cols.get(c);
			int colW = 0;
			for (HudWidget w : cl) colW = Math.max(colW, w.scaledWidth());
			if (equal) stretchAll(cl, colW);
			int[] cy = ys.get(c);
			for (int i = 0; i < cl.size(); i++) {
				HudWidget w = cl.get(i);
				w.layoutX = fromRight ? x - w.scaledWidth() : x;
				w.layoutY = cy[i];
			}
			x += fromRight ? -(colW + GAP) : colW + GAP;
		}
	}

	private static void centered(List<HudWidget> list, int start, int sw, boolean upward, boolean equal) {
		int colW = 0;
		for (HudWidget w : list) colW = Math.max(colW, w.scaledWidth());
		if (equal) stretchAll(list, colW);
		int y = start;
		for (HudWidget w : list) {
			int h = w.scaledHeight();
			if (upward) y -= h;
			w.layoutX = (sw - w.scaledWidth()) / 2;
			w.layoutY = y;
			y += upward ? -GAP : h + GAP;
		}
	}

	private static void stretchAll(List<HudWidget> list, int width) {
		for (HudWidget w : list) {
			if (w.scaledWidth() >= width || !(w.getContent() instanceof HudWidget.Stretchable)) continue;
			w.stretch((int) Math.floor(width / w.scale));
			w.layout();
		}
	}

	/** Below the status effect icons (one row for beneficial, a second for harmful effects). */
	private static int topOfRight() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return MARGIN;
		boolean good = false, bad = false;
		for (MobEffectInstance e : mc.player.getActiveEffects()) {
			if (!e.showIcon()) continue;
			if (e.getEffect().value().isBeneficial()) good = true;
			else bad = true;
		}
		return bad ? 52 + MARGIN : good ? 26 + MARGIN : MARGIN;
	}

	/** Below the boss bars (19 px each, starting at y 12). */
	private static int topOfTop() {
		Minecraft mc = Minecraft.getInstance();
		int bars;
		try {
			bars = ((BossHealthOverlayAccessor) mc.gui.hud.getBossOverlay()).kumoe$events().size();
		} catch (RuntimeException e) {
			bars = 0;
		}
		return bars == 0 ? MARGIN : 12 + bars * 19;
	}

	/** Where vanilla draws the sidebar (centered on the right edge, a third below the middle), when it is drawn. */
	private static Zone sidebarZone(int sh) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || ScoreboardModule.hidesVanilla()) return null;
		Objective obj = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		if (obj == null) return null;
		int lines = Math.min(15, mc.level.getScoreboard().listPlayerScores(obj).size());
		int h = lines * 9;
		int bottom = sh / 2 + h / 3;
		return new Zone(bottom - h - 10 - 2, bottom + 2);
	}
}
