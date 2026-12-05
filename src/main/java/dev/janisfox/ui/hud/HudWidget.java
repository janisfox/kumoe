package dev.janisfox.ui.hud;

import java.util.function.BooleanSupplier;

import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A component tree drawn on the in-game HUD. Players can move, scale and toggle it in the
 * {@link HudEditorScreen}; the layout is saved by {@link HudManager}.
 *
 * <p>Position is stored as a fraction of the free screen space (0 = left/top edge, 1 = right/bottom
 * edge), so widgets stay on screen across resolutions and GUI scales.
 */
public class HudWidget {
	private final String id;
	private final Component name;
	private final UIComponent<?> content;
	private BooleanSupplier condition = () -> true;

	final float defaultX, defaultY;
	float posX, posY;
	float scale = 1f;
	boolean enabled = true;

	public HudWidget(String id, Component name, UIComponent<?> content, float defaultX, float defaultY) {
		this.id = id;
		this.name = name;
		this.content = content;
		this.defaultX = this.posX = defaultX;
		this.defaultY = this.posY = defaultY;
	}

	public HudWidget(String id, String name, UIComponent<?> content, float defaultX, float defaultY) {
		this(id, Component.literal(name), content, defaultX, defaultY);
	}

	/** Only draw while this returns true (e.g. "player is on SkyBlock", "in the Dwarven Mines"). */
	public HudWidget showWhen(BooleanSupplier condition) {
		this.condition = condition;
		return this;
	}

	public String getId() { return id; }
	public Component getName() { return name; }
	public UIComponent<?> getContent() { return content; }
	public boolean isEnabled() { return enabled; }
	public float getScale() { return scale; }

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	boolean shouldShow() {
		return enabled && condition.getAsBoolean();
	}

	void reset() {
		posX = defaultX;
		posY = defaultY;
		scale = 1f;
		enabled = true;
	}

	// ---------------------------------------------------------------- geometry (in GUI pixels)

	void layout() {
		content.setPosition(0, 0);
		content.layout();
	}

	int scaledWidth() {
		return Math.round(content.getWidth() * scale);
	}

	int scaledHeight() {
		return Math.round(content.getHeight() * scale);
	}

	int screenX(int screenWidth) {
		return Math.round(posX * Math.max(0, screenWidth - scaledWidth()));
	}

	int screenY(int screenHeight) {
		return Math.round(posY * Math.max(0, screenHeight - scaledHeight()));
	}

	/** Moves the widget so its top-left is at the given pixel position. */
	void moveTo(int px, int py, int screenWidth, int screenHeight) {
		int freeW = screenWidth - scaledWidth(), freeH = screenHeight - scaledHeight();
		posX = freeW <= 0 ? 0 : Math.clamp((float) px / freeW, 0f, 1f);
		posY = freeH <= 0 ? 0 : Math.clamp((float) py / freeH, 0f, 1f);
	}

	void render(GuiGraphicsExtractor g, int screenWidth, int screenHeight, int mouseX, int mouseY, float delta) {
		layout();
		int px = screenX(screenWidth), py = screenY(screenHeight);
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(scale);
		content.render(g, mouseX, mouseY, delta);
		g.pose().popMatrix();
	}
}
