package dev.janisfox.hudwidgets;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Lets the player move parts of the vanilla HUD in the HUD editor: the action bar, the held item name and the hotbar
 * and the XP / contextual bar (the health row is not movable). Each part gets a placeholder widget; while the widget is drawn it
 * records where the editor put it, and the {@code Hud} mixin translates the vanilla part by the difference to the
 * widget's default position ({@link #begin} / {@link #end}). The offset applies from the frame after the widget
 * moved. A part is untouched while its toggle is off or the widget is hidden.
 */
public final class VanillaHud {
	public enum Part {
		ACTION_BAR("Action bar", 170, 12, 0.5f, 0.72f),
		ITEM_NAME("Held item name", 120, 10, 0.5f, 0.77f),
		HOTBAR("Hotbar", 182, 22, 0.5f, 1f),
		XP_BAR("XP bar", 182, 5, 0.5f, 0.91f);

		final String label;
		final int w, h;
		final float defX, defY;
		boolean pushed;
		float offX, offY;
		long seen;

		Part(String label, int w, int h, float defX, float defY) {
			this.label = label;
			this.w = w;
			this.h = h;
			this.defX = defX;
			this.defY = defY;
		}
	}

	static final Feature FEATURE = Features.register(new Feature("hud.movable_vanilla", Category.HUD, "Movable vanilla HUD")
		.description("Move the action bar, the held item name, the hotbar and the XP bar in the HUD editor. The widgets of the parts you want to move must be placed first.")
		.defaultEnabled(false));
	static final BoolSetting ACTION_BAR = part("action_bar", Part.ACTION_BAR);
	static final BoolSetting ITEM_NAME = part("item_name", Part.ITEM_NAME);
	static final BoolSetting HOTBAR = part("hotbar", Part.HOTBAR);
	static final BoolSetting XP_BAR = part("xp_bar", Part.XP_BAR);

	private VanillaHud() {}

	private static BoolSetting part(String id, Part part) {
		return Settings.register(new BoolSetting("hud.movable_vanilla." + id, Category.HUD, "Move the " + part.label.toLowerCase(), true).parent(FEATURE));
	}

	static void init() {
		for (Part p : Part.values()) {
			HudManager.register(new HudWidget("hud.vanilla." + p.name().toLowerCase(), p.label + " (vanilla)", new Body(p), p.defX, p.defY)
				.showWhen(() -> FEATURE.isEnabled() && enabled(p)));
		}
	}

	private static boolean enabled(Part p) {
		return switch (p) {
			case ACTION_BAR -> ACTION_BAR.enabled();
			case ITEM_NAME -> ITEM_NAME.enabled();
			case HOTBAR -> HOTBAR.enabled();
			case XP_BAR -> XP_BAR.enabled();
		};
	}

	/** Called by the mixin before the vanilla part is drawn: shifts the pose if the part was moved. */
	public static void begin(Part part, GuiGraphicsExtractor g) {
		part.pushed = false;
		if (!FEATURE.isEnabled() || !enabled(part) || System.currentTimeMillis() - part.seen > 500) return;
		if (part.offX == 0 && part.offY == 0) return;
		g.pose().pushMatrix();
		g.pose().translate(part.offX, part.offY);
		part.pushed = true;
	}

	/** Called by the mixin after the vanilla part was drawn. */
	public static void end(Part part, GuiGraphicsExtractor g) {
		if (part.pushed) {
			g.pose().popMatrix();
			part.pushed = false;
		}
	}

	/** Placeholder at the part's default size; records its screen position while it is drawn. */
	private static final class Body extends UIComponent<Body> {
		private final Part part;

		Body(Part part) {
			this.part = part;
			this.width = part.w;
			this.height = part.h;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			var pose = g.pose();
			float px = pose.m20(), py = pose.m21();
			float defPx = part.defX * Math.max(0, g.guiWidth() - width);
			float defPy = part.defY * Math.max(0, g.guiHeight() - height);
			part.offX = Math.round(px - defPx);
			part.offY = Math.round(py - defPy);
			part.seen = System.currentTimeMillis();
			if (Minecraft.getInstance().gui.screen() instanceof HudEditorScreen) {
				Theme t = theme();
				Draw.border(g, x, y, width, height, t.border());
				g.centeredText(font(), part.label, x + width / 2, y + (height - font().lineHeight) / 2 + 1, t.textMuted());
			}
		}
	}
}
