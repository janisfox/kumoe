package dev.janisfox.ui.hud;

import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * A component tree drawn on the in-game HUD. Players can move, scale and toggle it in the {@link HudEditorScreen}; the
 * layout is saved by {@link HudManager}.
 *
 * <p>A widget is either docked to a list {@link HudAnchor} (the default: it is stacked with the other widgets of that
 * list and never overlaps them) or {@link HudAnchor#FREE free}, placed at a fraction of the free screen space (0 =
 * left/top edge, 1 = right/bottom edge) so it stays on screen across resolutions and GUI scales.
 *
 * <p>The player can also limit a widget to some islands; outside them it is hidden like any other widget whose
 * {@link #showWhen condition} is false.
 */
public class HudWidget {
	/** Content that can be widened so the widgets of a list share one width. */
	public interface Stretchable {
		/** Minimum width in unscaled pixels for the next layout, 0 for the natural width. */
		void stretch(int width);
	}

	private final String id;
	private final Component name;
	private final UIComponent<?> content;
	private BooleanSupplier condition = () -> true;

	// defaults (code / HudDefaults)
	final float defaultX, defaultY;
	HudAnchor defaultAnchor;
	int defaultOrder;
	Set<Island> defaultIslands;
	boolean defaultEnabled = true;
	String group = "";

	// player state (hud.json)
	HudAnchor anchor;
	int order;
	float posX, posY;
	float scale = 1f;
	boolean enabled = true;
	/** Islands the widget is limited to; null means everywhere. */
	Set<Island> islands;

	// per frame
	int layoutX, layoutY;
	long lastShown;

	public HudWidget(String id, Component name, UIComponent<?> content, float defaultX, float defaultY) {
		this.id = id;
		this.name = name;
		this.content = content;
		this.defaultX = this.posX = defaultX;
		this.defaultY = this.posY = defaultY;
		this.defaultAnchor = this.anchor = HudDefaults.anchorFor(defaultX, defaultY);
		this.defaultOrder = this.order = Math.round(defaultY * 1000);
		this.group = id.contains(".") ? id.substring(0, id.indexOf('.')) : id;
	}

	public HudWidget(String id, String name, UIComponent<?> content, float defaultX, float defaultY) {
		this(id, Component.literal(name), content, defaultX, defaultY);
	}

	// ---------------------------------------------------------------- configuration (call before registering)

	/** Only draw while this returns true (e.g. "player is on SkyBlock", "in the Dwarven Mines"). */
	public HudWidget showWhen(BooleanSupplier condition) {
		this.condition = condition;
		return this;
	}

	/** Default list and position in it (lower orders are closer to the list's start). */
	public HudWidget dock(HudAnchor anchor, int order) {
		this.defaultAnchor = this.anchor = anchor;
		this.defaultOrder = this.order = order;
		return this;
	}

	/** Default islands; the player can change them in the HUD editor. */
	public HudWidget islands(Collection<Island> islands) {
		this.defaultIslands = islands == null || islands.isEmpty() ? null : EnumSet.copyOf(islands);
		this.islands = copy(defaultIslands);
		return this;
	}

	/** Hidden until the player turns it on (in the HUD editor or the setup). */
	public HudWidget hiddenByDefault() {
		this.defaultEnabled = this.enabled = false;
		return this;
	}

	/** Section the widget is listed under in the HUD editor; defaults to the id prefix. */
	public HudWidget group(String group) {
		this.group = group;
		return this;
	}

	// ---------------------------------------------------------------- state

	public String getId() { return id; }

	private String sourceName;

	/** {@code "HUD widget <id>"}, for error reports and the profiler (built once, not every frame). */
	public String sourceName() {
		if (sourceName == null) sourceName = "HUD widget " + id;
		return sourceName;
	}
	public Component getName() { return name; }
	public UIComponent<?> getContent() { return content; }
	public boolean isEnabled() { return enabled; }
	public float getScale() { return scale; }
	public HudAnchor anchor() { return anchor; }
	public int order() { return order; }
	public String group() { return group; }
	public boolean defaultEnabled() { return defaultEnabled; }
	/** Islands the widget is limited to, or null for everywhere. */
	public Set<Island> islands() { return islands; }

	public void setEnabled(boolean enabled) {
		this.enabled = enabled;
	}

	public void setScale(float scale) {
		this.scale = Math.clamp(Math.round(scale * 10) / 10f, HudEditorScreen.MIN_SCALE, HudEditorScreen.MAX_SCALE);
	}

	public void setIslands(Set<Island> islands) {
		this.islands = islands == null || islands.isEmpty() ? null : EnumSet.copyOf(islands);
	}

	/** Moves the widget into a list, at the end. */
	public void setAnchor(HudAnchor anchor) {
		if (this.anchor == anchor) return;
		this.anchor = anchor;
		this.order = HudManager.nextOrder(anchor);
	}

	/** True if the island filter allows the current island. */
	boolean islandAllowed() {
		if (islands == null) return true;
		return islands.contains(SkyBlock.island());
	}

	/** The widget's own condition and the island filter, ignoring whether the player hid it. */
	boolean relevantHere() {
		return islandAllowed() && condition.getAsBoolean();
	}

	boolean shouldShow() {
		return enabled && relevantHere();
	}

	void reset() {
		anchor = defaultAnchor;
		order = defaultOrder;
		posX = defaultX;
		posY = defaultY;
		scale = 1f;
		enabled = defaultEnabled;
		islands = copy(defaultIslands);
	}

	private static Set<Island> copy(Set<Island> s) {
		return s == null ? null : EnumSet.copyOf(s);
	}

	// ---------------------------------------------------------------- geometry (in GUI pixels)

	void stretch(int unscaledWidth) {
		if (content instanceof Stretchable s) s.stretch(unscaledWidth);
	}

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
		if (anchor.isList()) return layoutX;
		return Math.round(posX * Math.max(0, screenWidth - scaledWidth()));
	}

	int screenY(int screenHeight) {
		if (anchor.isList()) return layoutY;
		return Math.round(posY * Math.max(0, screenHeight - scaledHeight()));
	}

	/** Moves the widget so its top-left is at the given pixel position (free widgets only). */
	void moveTo(int px, int py, int screenWidth, int screenHeight) {
		int freeW = screenWidth - scaledWidth(), freeH = screenHeight - scaledHeight();
		posX = freeW <= 0 ? 0 : Math.clamp((float) px / freeW, 0f, 1f);
		posY = freeH <= 0 ? 0 : Math.clamp((float) py / freeH, 0f, 1f);
	}

	/** Draws at the position computed by the last {@link HudLayout#arrange} (lists) or the stored one (free). */
	void render(GuiGraphicsExtractor g, int screenWidth, int screenHeight, int mouseX, int mouseY, float delta) {
		layout();
		int px = screenX(screenWidth), py = screenY(screenHeight);
		g.pose().pushMatrix();
		g.pose().translate(px, py);
		g.pose().scale(scale);
		try {
			content.render(g, mouseX, mouseY, delta);
		} finally {
			g.pose().popMatrix();
		}
	}
}
