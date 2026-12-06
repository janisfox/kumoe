package dev.janisfox.ui;

import dev.janisfox.util.CommandSender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Screen that hosts a component tree.
 *
 * <pre>{@code
 * public class MyScreen extends UIScreen {
 *     public MyScreen() { super("My Screen"); }
 *
 *     @Override
 *     protected UIComponent<?> build() {
 *         return new Panel("Hello").add(new Button("Close", b -> onClose()).fill());
 *     }
 * }
 * Minecraft.getInstance().gui.setScreen(new MyScreen());
 * }</pre>
 *
 * The root is centered unless {@link #centerRoot()} returns false. Layout runs every frame, so
 * components can be added/removed or resized at any time.
 */
public abstract class UIScreen extends Screen {
	private final Screen parentScreen;
	protected UIComponent<?> root;
	private UIComponent<?> focused;
	private UIComponent<?> pressed;
	private int pressedButton;
	private double lastMouseX, lastMouseY;

	protected UIScreen(Component title, Screen parentScreen) {
		super(title);
		this.parentScreen = parentScreen;
	}

	protected UIScreen(String title) {
		this(Component.literal(title), null);
	}

	/** Builds the component tree. Called on open and on every resize. */
	protected abstract UIComponent<?> build();

	protected boolean centerRoot() {
		return true;
	}

	@Override
	protected void init() {
		setFocus(null);
		pressed = null;
		root = build();
	}

	private void layoutRoot() {
		if (root == null) return;
		root.layout();
		if (centerRoot()) {
			int nx = (width - root.getWidth()) / 2, ny = (height - root.getHeight()) / 2;
			if (nx != root.getX() || ny != root.getY()) {
				root.translate(nx - root.getX(), ny - root.getY());
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		layoutRoot();
		if (root != null) root.render(g, mouseX, mouseY, delta);
	}

	public void setFocus(UIComponent<?> component) {
		if (focused == component) return;
		if (focused != null) focused.setFocusedInternal(false);
		focused = component;
		if (focused != null) focused.setFocusedInternal(true);
	}

	public UIComponent<?> getFocus() {
		return focused;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		// A click on a component is a player trigger (CommandSender allows one message per click).
		UIComponent<?>[] result = new UIComponent<?>[1];
		if (root != null) CommandSender.trigger(() -> result[0] = root.mouseClicked(event.x(), event.y(), event.button()));
		UIComponent<?> hit = result[0];
		setFocus(hit != null && hit.isFocusable() ? hit : null);
		if (hit != null) {
			pressed = hit;
			pressedButton = event.button();
			lastMouseX = event.x();
			lastMouseY = event.y();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (pressed != null && event.button() == pressedButton) {
			pressed.onDrag(event.x(), event.y(), event.button(), event.x() - lastMouseX, event.y() - lastMouseY);
			lastMouseX = event.x();
			lastMouseY = event.y();
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (pressed != null && event.button() == pressedButton) {
			UIComponent<?> p = pressed;
			pressed = null;
			p.onRelease(event.x(), event.y(), event.button());
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		if (root != null && root.mouseScrolled(mx, my, scrollY)) return true;
		return super.mouseScrolled(mx, my, scrollX, scrollY);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (focused != null) {
			if (event.isEscape()) {
				setFocus(null);
				return true;
			}
			boolean[] handled = new boolean[1];
			CommandSender.trigger(() -> handled[0] = focused.keyPressed(event));
			if (handled[0]) return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (focused != null && focused.charTyped(event)) return true;
		return super.charTyped(event);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parentScreen);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
