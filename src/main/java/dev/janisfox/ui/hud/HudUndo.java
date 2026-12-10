package dev.janisfox.ui.hud;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import dev.janisfox.skyblock.Island;

/**
 * Undo history of the HUD editor: whole-layout snapshots, newest first. {@link #checkpoint()} records the layout
 * before the last change and is called at the start of every click, scroll and key press, so every way of changing a
 * widget (dragging, the sidebar, keys, "Reset all") becomes one undo step without hooking each of them.
 */
final class HudUndo {
	private static final int LIMIT = 50;

	/** Layout of one widget. */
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

	/** Layouts before each change, newest first. */
	private final Deque<Map<String, WidgetState>> undo = new ArrayDeque<>();
	/** Layout after the last recorded change. */
	private Map<String, WidgetState> lastLayout = snapshot();

	private static Map<String, WidgetState> snapshot() {
		Map<String, WidgetState> out = new LinkedHashMap<>();
		for (HudWidget w : HudManager.widgets()) out.put(w.getId(), WidgetState.of(w));
		return out;
	}

	void checkpoint() {
		Map<String, WidgetState> now = snapshot();
		if (now.equals(lastLayout)) return;
		undo.push(lastLayout);
		while (undo.size() > LIMIT) undo.removeLast();
		lastLayout = now;
	}

	/** Restores the layout before the last change; false if there is nothing to undo. */
	boolean undo() {
		checkpoint();
		Map<String, WidgetState> previous = undo.poll();
		if (previous == null) return false;
		for (HudWidget w : HudManager.widgets()) {
			WidgetState st = previous.get(w.getId());
			if (st != null) st.applyTo(w);
		}
		lastLayout = previous;
		return true;
	}
}
