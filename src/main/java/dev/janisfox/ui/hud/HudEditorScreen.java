package dev.janisfox.ui.hud;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Drag HUD widgets to move them, scroll over one to scale it, right-click to hide/show it,
 * press R over one to reset it. Changes are saved when the screen closes.
 */
public class HudEditorScreen extends Screen {
	static final float MIN_SCALE = 0.5f, MAX_SCALE = 3f;

	private final Screen parentScreen;
	private HudWidget dragging;
	private double grabX, grabY;
	private int mouseX, mouseY;

	public HudEditorScreen(Screen parentScreen) {
		super(Component.literal("Edit HUD"));
		this.parentScreen = parentScreen;
	}

	private HudWidget widgetAt(double mx, double my) {
		HudWidget found = null;
		for (HudWidget w : HudManager.widgets()) {
			w.layout();
			int x = w.screenX(width), y = w.screenY(height);
			if (mx >= x && my >= y && mx < x + w.scaledWidth() && my < y + w.scaledHeight()) found = w; // topmost = last drawn
		}
		return found;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		super.extractRenderState(g, mouseX, mouseY, delta);
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		Theme t = Theme.current;
		HudWidget hovered = dragging != null ? dragging : widgetAt(mouseX, mouseY);

		for (HudWidget w : HudManager.widgets()) {
			w.render(g, width, height, Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, delta);
			int x = w.screenX(width), y = w.screenY(height), ww = w.scaledWidth(), wh = w.scaledHeight();
			if (!w.isEnabled()) Draw.rect(g, x, y, ww, wh, 0xB0000000);
			int border = w == hovered ? t.accent() : w.isEnabled() ? Colors.withAlpha(t.text(), 0x80) : t.danger();
			Draw.border(g, x - 1, y - 1, ww + 2, wh + 2, border);
			if (w == hovered) {
				String info = w.getName().getString() + String.format(" (%.0f%%)", w.getScale() * 100) + (w.isEnabled() ? "" : " [hidden]");
				int ty = y - 11 >= 0 ? y - 11 : y + wh + 3;
				g.text(font, info, x, ty, t.text(), true);
			}
		}

		String help = "Drag to move · Scroll to scale · Right-click to hide · R to reset";
		g.centeredText(font, help, width / 2, height - 14, t.textMuted());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		HudWidget w = widgetAt(event.x(), event.y());
		if (w != null) {
			if (event.button() == 0) {
				dragging = w;
				grabX = event.x() - w.screenX(width);
				grabY = event.y() - w.screenY(height);
			} else if (event.button() == 1) {
				w.setEnabled(!w.isEnabled());
			}
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging != null) {
			dragging.moveTo((int) Math.round(event.x() - grabX), (int) Math.round(event.y() - grabY), width, height);
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging != null && event.button() == 0) {
			dragging = null;
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
		HudWidget w = widgetAt(mx, my);
		if (w == null) return false;
		// Keep the widget's top-left anchored while scaling.
		int x = w.screenX(width), y = w.screenY(height);
		w.scale = Math.clamp(Math.round((w.scale + (float) Math.signum(scrollY) * 0.1f) * 10) / 10f, MIN_SCALE, MAX_SCALE);
		w.moveTo(x, y, width, height);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_R) {
			HudWidget w = widgetAt(mouseX, mouseY);
			if (w != null) {
				w.reset();
				return true;
			}
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		HudManager.save();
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
