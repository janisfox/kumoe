package dev.janisfox.ui;

import java.util.List;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Base class of every UI element.
 *
 * <p>Positions are absolute GUI coordinates; they are assigned by the parent {@link UIContainer}
 * during {@link #layout()}. Width and height are the component's preferred size, except along an
 * axis where {@link #fill()} lets the parent stretch it.
 *
 * <p>Configuration methods are fluent and return the concrete type, e.g.
 * {@code new Button(...).size(80, 20).tooltip("Hi")}.
 */
public abstract class UIComponent<S extends UIComponent<S>> {
	protected int x, y, width, height;
	protected UIContainer<?> parent;
	protected boolean hovered;
	protected boolean focused;

	private boolean visible = true;
	private boolean enabled = true;
	private boolean fill;
	private Supplier<List<Component>> tooltip;

	@SuppressWarnings("unchecked")
	protected final S self() {
		return (S) this;
	}

	// ---------------------------------------------------------------- configuration

	public S size(int width, int height) {
		this.width = width;
		this.height = height;
		return self();
	}

	public S width(int width) {
		this.width = width;
		return self();
	}

	public S height(int height) {
		this.height = height;
		return self();
	}

	/** Positions the component. Only meaningful for roots and children of {@link Layout#FREE} containers. */
	public S pos(int x, int y) {
		this.x = x;
		this.y = y;
		return self();
	}

	/** Stretch along the parent's cross axis (column) or share the leftover space (row). */
	public S fill() {
		this.fill = true;
		return self();
	}

	public S visible(boolean visible) {
		this.visible = visible;
		return self();
	}

	public S enabled(boolean enabled) {
		this.enabled = enabled;
		return self();
	}

	public S tooltip(String... lines) {
		List<Component> list = java.util.Arrays.stream(lines).map(Component::literal).map(c -> (Component) c).toList();
		this.tooltip = () -> list;
		return self();
	}

	public S tooltip(Component... lines) {
		List<Component> list = List.of(lines);
		this.tooltip = () -> list;
		return self();
	}

	/** Tooltip computed every time it is shown (e.g. live stats). */
	public S tooltip(Supplier<List<Component>> tooltip) {
		this.tooltip = tooltip;
		return self();
	}

	// ---------------------------------------------------------------- state

	public int getX() { return x; }
	public int getY() { return y; }
	public int getWidth() { return width; }
	public int getHeight() { return height; }
	public boolean isVisible() { return visible; }
	public boolean isFill() { return fill; }
	public boolean isHovered() { return hovered; }
	public boolean isFocused() { return focused; }
	public UIContainer<?> getParent() { return parent; }

	/** Enabled only if this and every ancestor is enabled. */
	public boolean isEnabled() {
		return enabled && (parent == null || parent.isEnabled());
	}

	public void setPosition(int x, int y) {
		this.x = x;
		this.y = y;
	}

	/** Moves this component (and, for containers, its whole subtree) without re-running layout. */
	public void translate(int dx, int dy) {
		x += dx;
		y += dy;
	}

	public boolean contains(double mx, double my) {
		return mx >= x && my >= y && mx < x + width && my < y + height;
	}

	/** Whether clicking this component should give it keyboard focus. */
	public boolean isFocusable() {
		return false;
	}

	protected void onFocusChanged(boolean focused) {}

	final void setFocusedInternal(boolean focused) {
		if (this.focused != focused) {
			this.focused = focused;
			onFocusChanged(focused);
		}
	}

	protected static Font font() {
		return Minecraft.getInstance().font;
	}

	protected static Theme theme() {
		return Theme.current;
	}

	// ---------------------------------------------------------------- rendering

	/** Recomputes size/positions of children. Leaves don't need to override this. */
	public void layout() {}

	public final void render(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (!visible) {
			hovered = false;
			return;
		}
		hovered = contains(mouseX, mouseY);
		draw(g, mouseX, mouseY, delta);
		if (hovered && tooltip != null && showTooltip()) {
			List<Component> lines = tooltip.get();
			if (lines != null && !lines.isEmpty()) g.setComponentTooltipForNextFrame(font(), lines, mouseX, mouseY);
		}
	}

	/** Containers suppress their own tooltip while a child is hovered. */
	protected boolean showTooltip() {
		return true;
	}

	protected abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta);

	// ---------------------------------------------------------------- input
	// Each handler returns true if the event was consumed.

	/** Returns the deepest component under the mouse that wants this click, or null. */
	public UIComponent<?> mouseClicked(double mx, double my, int button) {
		if (isVisible() && isEnabled() && contains(mx, my) && onClick(mx, my, button)) return this;
		return null;
	}

	/** Called for the component that consumed the press. */
	protected boolean onClick(double mx, double my, int button) {
		return false;
	}

	/** Sent to the component that consumed the press, while the button is held. */
	public void onDrag(double mx, double my, int button, double dx, double dy) {}

	/** Sent to the component that consumed the press. */
	public void onRelease(double mx, double my, int button) {}

	public boolean mouseScrolled(double mx, double my, double amount) {
		return false;
	}

	/** Sent to the focused component. */
	public boolean keyPressed(KeyEvent event) {
		return false;
	}

	/** Sent to the focused component. */
	public boolean charTyped(CharacterEvent event) {
		return false;
	}
}
