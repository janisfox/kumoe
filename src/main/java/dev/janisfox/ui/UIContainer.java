package dev.janisfox.ui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A component that holds and lays out children.
 *
 * <ul>
 *   <li>{@link Layout#COLUMN}: children stacked top to bottom; {@code fill()} children stretch to the full width.</li>
 *   <li>{@link Layout#ROW}: children left to right; {@code fill()} children share the leftover width.</li>
 *   <li>{@link Layout#FREE}: children keep the {@code pos()} they had when added, relative to the container.</li>
 * </ul>
 *
 * Unless given an explicit size, a container sizes itself to its content. It can optionally clip
 * and scroll its content vertically ({@link #scrollable()}).
 */
public abstract class UIContainer<S extends UIContainer<S>> extends UIComponent<S> {
	private static final int SCROLLBAR_WIDTH = 4;

	protected final List<UIComponent<?>> children = new ArrayList<>();
	private final Map<UIComponent<?>, int[]> freeOffsets = new IdentityHashMap<>();

	private Layout layout = Layout.COLUMN;
	private Align align = Align.START;
	private int padding;
	private int gap = 2;
	private boolean autoWidth = true;
	private boolean autoHeight = true;
	private boolean clip;
	private boolean scrollable;

	// Set when a parent stretches this container; overrides auto-sizing on that axis.
	boolean widthAssigned;

	private final Anim scroll = new Anim(0, 20);
	private float scrollTarget;
	private int contentHeight;
	private boolean draggingScrollbar;

	protected UIContainer(Layout layout) {
		this.layout = layout;
	}

	// ---------------------------------------------------------------- configuration

	public S layout(Layout layout) {
		this.layout = layout;
		return self();
	}

	/** Cross-axis alignment of children that don't {@code fill()}. */
	public S align(Align align) {
		this.align = align;
		return self();
	}

	public S padding(int padding) {
		this.padding = padding;
		return self();
	}

	public S gap(int gap) {
		this.gap = gap;
		return self();
	}

	@Override
	public S size(int width, int height) {
		autoWidth = false;
		autoHeight = false;
		return super.size(width, height);
	}

	@Override
	public S width(int width) {
		autoWidth = false;
		return super.width(width);
	}

	@Override
	public S height(int height) {
		autoHeight = false;
		return super.height(height);
	}

	/** Clip children to the container bounds. */
	public S clip() {
		this.clip = true;
		return self();
	}

	/** Clip and allow vertical scrolling. Requires a fixed {@link #height(int)}. */
	public S scrollable() {
		this.clip = true;
		this.scrollable = true;
		return self();
	}

	public S add(UIComponent<?>... components) {
		for (UIComponent<?> c : components) {
			if (c.parent != null) c.parent.remove(c);
			c.parent = this;
			children.add(c);
			freeOffsets.put(c, new int[] {c.x, c.y});
		}
		return self();
	}

	public S remove(UIComponent<?> component) {
		if (children.remove(component)) {
			component.parent = null;
			freeOffsets.remove(component);
		}
		return self();
	}

	public S clear() {
		for (UIComponent<?> c : children) c.parent = null;
		children.clear();
		freeOffsets.clear();
		return self();
	}

	public List<UIComponent<?>> children() {
		return Collections.unmodifiableList(children);
	}

	/** Lower bound for the auto-sized width. */
	protected int minWidth() {
		return 0;
	}

	/** Extra space reserved at the top (e.g. a panel title). */
	protected int headerHeight() {
		return 0;
	}

	public void scrollTo(float offset) {
		scrollTarget = Math.clamp(offset, 0, maxScroll());
		scroll.target(scrollTarget);
	}

	/** Current scroll target in pixels (0 = top). */
	public float scrollOffset() {
		return scrollTarget;
	}

	/**
	 * Jumps to {@code offset} without animating, e.g. to restore the position of a rebuilt list. Unlike
	 * {@link #scrollTo} it can be called before the first layout; the next layout clamps it to the content.
	 */
	public void restoreScroll(float offset) {
		scrollTarget = Math.max(0, offset);
		scroll.snap(scrollTarget);
	}

	// ---------------------------------------------------------------- layout

	private int innerTop() {
		return y + headerHeight() + padding;
	}

	private int viewportHeight() {
		return height - headerHeight() - padding * 2;
	}

	private int maxScroll() {
		return Math.max(0, contentHeight - viewportHeight());
	}

	private static void prepare(UIComponent<?> c) {
		if (c instanceof UIContainer<?> box && c.isFill()) box.widthAssigned = false;
		c.layout();
	}

	private static void assignWidth(UIComponent<?> c, int width) {
		c.width = width;
		if (c instanceof UIContainer<?> box) box.widthAssigned = true;
	}

	@Override
	public void translate(int dx, int dy) {
		super.translate(dx, dy);
		for (UIComponent<?> c : children) c.translate(dx, dy);
	}

	/** Lays out a child once at its current position and then shifts its subtree to the final position. */
	private static void place(UIComponent<?> c, int nx, int ny) {
		int dx = nx - c.x, dy = ny - c.y;
		if (dx != 0 || dy != 0) c.translate(dx, dy);
	}

	@Override
	public void layout() {
		List<UIComponent<?>> visible = new ArrayList<>(children.size());
		for (UIComponent<?> c : children) if (c.isVisible()) visible.add(c);
		int scrollOffset = scrollable ? Math.round(scroll.get()) : 0;
		int scrollbarSpace = scrollable && maxScroll() > 0 ? SCROLLBAR_WIDTH + 2 : 0;

		switch (layout) {
			case COLUMN -> {
				// Natural width is only needed to size an auto-width container; otherwise each child is laid out once.
				boolean measure = autoWidth && !widthAssigned;
				if (measure) {
					int natural = 0;
					for (UIComponent<?> c : visible) {
						prepare(c);
						natural = Math.max(natural, c.width);
					}
					width = Math.max(minWidth(), natural + padding * 2 + scrollbarSpace);
				}
				int inner = width - padding * 2 - scrollbarSpace;

				int cy = innerTop() - scrollOffset;
				int start = cy;
				for (UIComponent<?> c : visible) {
					if (c.isFill()) {
						assignWidth(c, inner);
						c.layout();
					} else if (!measure) {
						c.layout();
					}
					int cx = x + padding + switch (align) {
						case START -> 0;
						case CENTER -> (inner - c.width) / 2;
						case END -> inner - c.width;
					};
					place(c, cx, cy);
					cy += c.height + gap;
				}
				contentHeight = visible.isEmpty() ? 0 : cy - gap - start;
			}
			case ROW -> {
				int fixed = 0, natural = 0, fills = 0, tallest = 0;
				for (UIComponent<?> c : visible) {
					if (c.isFill()) {
						fills++;
						if (c instanceof UIContainer<?> box) box.widthAssigned = false;
						if (autoWidth && !widthAssigned) {
							c.layout();
							natural += c.width;
						}
					} else {
						c.layout();
						natural += c.width;
						fixed += c.width;
					}
				}
				int gaps = Math.max(0, visible.size() - 1) * gap;
				if (autoWidth && !widthAssigned) width = Math.max(minWidth(), natural + gaps + padding * 2);
				int inner = width - padding * 2;
				int share = fills == 0 ? 0 : Math.max(0, (inner - fixed - gaps) / fills);

				for (UIComponent<?> c : visible) {
					if (c.isFill()) {
						assignWidth(c, share);
						c.layout();
					}
					tallest = Math.max(tallest, c.height);
				}
				contentHeight = tallest;
				int innerH = autoHeight ? tallest : viewportHeight();

				int cx = x + padding;
				for (UIComponent<?> c : visible) {
					int cy = innerTop() - scrollOffset + switch (align) {
						case START -> 0;
						case CENTER -> (innerH - c.height) / 2;
						case END -> innerH - c.height;
					};
					place(c, cx, cy);
					cx += c.width + gap;
				}
			}
			case FREE -> {
				int maxX = 0, maxY = 0;
				for (UIComponent<?> c : visible) {
					int[] off = freeOffsets.getOrDefault(c, new int[2]);
					c.setPosition(x + padding + off[0], innerTop() + off[1] - scrollOffset);
					c.layout();
					maxX = Math.max(maxX, off[0] + c.width);
					maxY = Math.max(maxY, off[1] + c.height);
				}
				if (autoWidth && !widthAssigned) width = Math.max(minWidth(), maxX + padding * 2);
				contentHeight = maxY;
			}
		}

		if (autoHeight) height = contentHeight + headerHeight() + padding * 2;
		if (scrollable) {
			scrollTarget = Math.clamp(scrollTarget, 0, maxScroll());
			scroll.target(scrollTarget);
		}
	}

	// ---------------------------------------------------------------- rendering

	/** Area children are clipped to and receive mouse events in. */
	private boolean inViewport(double mx, double my) {
		return !clip || (mx >= x && mx < x + width && my >= y + headerHeight() && my < y + height);
	}

	@Override
	protected final void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		drawBackground(g, mouseX, mouseY, delta);

		boolean mouseInside = inViewport(mouseX, mouseY);
		int cmx = mouseInside ? mouseX : Integer.MIN_VALUE / 2;
		int cmy = mouseInside ? mouseY : Integer.MIN_VALUE / 2;

		if (clip) g.enableScissor(x, y + headerHeight(), x + width, y + height);
		int top = y + headerHeight(), bottom = y + height;
		for (UIComponent<?> c : children) {
			// Cull rows outside the clip rectangle: nothing of them would be visible.
			if (clip && (c.y + c.height < top || c.y > bottom)) {
				c.hovered = false;
				continue;
			}
			c.render(g, cmx, cmy, delta);
		}
		if (clip) g.disableScissor();

		if (scrollable && maxScroll() > 0) drawScrollbar(g, mouseX, mouseY);
		drawForeground(g, mouseX, mouseY, delta);
	}

	protected void drawBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

	protected void drawForeground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

	private int[] scrollbarThumb() {
		int trackY = y + headerHeight() + padding;
		int trackH = viewportHeight();
		int thumbH = Math.max(10, trackH * trackH / Math.max(1, contentHeight));
		int thumbY = trackY + Math.round((trackH - thumbH) * (scroll.get() / Math.max(1, maxScroll())));
		return new int[] {x + width - SCROLLBAR_WIDTH - 1, thumbY, SCROLLBAR_WIDTH, thumbH};
	}

	private void drawScrollbar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		int[] t = scrollbarThumb();
		Draw.rect(g, t[0], y + headerHeight() + padding, t[2], viewportHeight(), Colors.withAlpha(theme().widget(), 0x80));
		boolean hot = draggingScrollbar || (mouseX >= t[0] && mouseX < t[0] + t[2] && mouseY >= t[1] && mouseY < t[1] + t[3]);
		Draw.rect(g, t[0], t[1], t[2], t[3], hot ? theme().accent() : theme().border());
	}

	@Override
	protected boolean showTooltip() {
		for (UIComponent<?> c : children) if (c.isHovered()) return false;
		return true;
	}

	// ---------------------------------------------------------------- input

	@Override
	public UIComponent<?> mouseClicked(double mx, double my, int button) {
		if (!isVisible() || !isEnabled() || !contains(mx, my)) return null;
		if (inViewport(mx, my)) {
			for (int i = children.size() - 1; i >= 0; i--) {
				UIComponent<?> hit = children.get(i).mouseClicked(mx, my, button);
				if (hit != null) return hit;
			}
		}
		return onClick(mx, my, button) ? this : null;
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button == 0 && scrollable && maxScroll() > 0 && mx >= x + width - SCROLLBAR_WIDTH - 2) {
			draggingScrollbar = true;
			onDrag(mx, my, button, 0, 0);
			return true;
		}
		return false;
	}

	@Override
	public void onDrag(double mx, double my, int button, double dx, double dy) {
		if (!draggingScrollbar) return;
		int[] t = scrollbarThumb();
		int trackY = y + headerHeight() + padding;
		float progress = (float) ((my - trackY - t[3] / 2.0) / Math.max(1, viewportHeight() - t[3]));
		scrollTarget = Math.clamp(progress, 0f, 1f) * maxScroll();
		scroll.snap(scrollTarget);
	}

	@Override
	public void onRelease(double mx, double my, int button) {
		draggingScrollbar = false;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double amount) {
		if (!isVisible() || !contains(mx, my)) return false;
		if (inViewport(mx, my)) {
			for (int i = children.size() - 1; i >= 0; i--) {
				if (children.get(i).mouseScrolled(mx, my, amount)) return true;
			}
		}
		if (scrollable && maxScroll() > 0) {
			scrollTo(scrollTarget - (float) amount * 20);
			return true;
		}
		return false;
	}

	public enum Layout { COLUMN, ROW, FREE }

	public enum Align { START, CENTER, END }
}
