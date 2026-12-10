package dev.janisfox.ui.hud;

import java.util.ArrayList;
import java.util.List;

/** Snapping of free widgets in the HUD editor: edges and centres snap to the screen margins, the screen centre and other free widgets. */
final class HudSnap {
	/** Snap distance in pixels. */
	static final int DISTANCE = 4;

	/** Snapped position and the guide lines to draw (null where nothing snapped). */
	record Result(int x, int y, Integer guideX, Integer guideY) {}

	private HudSnap() {}

	static Result snap(HudWidget w, int x, int y, int width, int height, List<HudWidget> shown) {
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
		int[] dx = nearest(xs, new int[] {x, x + ww / 2, x + ww});
		int[] dy = nearest(ys, new int[] {y, y + wh / 2, y + wh});
		boolean snapX = Math.abs(dx[0]) <= DISTANCE, snapY = Math.abs(dy[0]) <= DISTANCE;
		return new Result(snapX ? x + dx[0] : x, snapY ? y + dy[0] : y, snapX ? dx[1] : null, snapY ? dy[1] : null);
	}

	/** Smallest offset from any edge to any guide: {offset, guide}. */
	private static int[] nearest(List<Integer> guides, int[] edges) {
		int best = DISTANCE + 1, guide = 0;
		for (int g : guides) {
			for (int edge : edges) {
				int d = g - edge;
				if (Math.abs(d) < Math.abs(best)) {
					best = d;
					guide = g;
				}
			}
		}
		return new int[] {best, guide};
	}
}
