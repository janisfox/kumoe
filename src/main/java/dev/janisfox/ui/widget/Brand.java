package dev.janisfox.ui.widget;

import dev.janisfox.Kumoe;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Brand header of Kumoe's main screens (nyxyl style): the pixel cloud logo, the wordmark at
 * display size in the accent color, and a short muted line under it. Fills the width it is given.
 */
public class Brand extends UIComponent<Brand> {
	private static final Identifier TEXTURE = Kumoe.id("textures/gui/logo.png");
	/** The logo is 48x48 pixel art; it is drawn at 48 or 24 so its pixels stay square. */
	private static final int GAP = 8;
	private static final String VERSION = FabricLoader.getInstance().getModContainer(Kumoe.MOD_ID)
		.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");

	private final String tagline;
	private boolean version = true;
	private int logo = 48;

	public Brand(String tagline) {
		this.tagline = tagline;
		this.height = logo + 4;
	}

	/** Smaller logo (24px) for narrow panels. */
	public Brand compact() {
		this.logo = 24;
		return this;
	}

	/** Hide the version shown at the right edge. */
	public Brand noVersion() {
		this.version = false;
		return this;
	}

	@Override
	public void layout() {
		if (!isFill()) width = logo + GAP + Math.max(font().width("kumoe") * 2, font().width(tagline));
		height = logo + 4;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		int lx = x, ly = y + 2;
		int accent = t.accent();
		g.blit(TEXTURE, lx, ly, lx + logo, ly + logo, 0f, 1f, 0f, 1f);

		int tx = x + logo + GAP;
		int ty = y + Math.max(0, (logo + 4 - (font().lineHeight * 3 + 3)) / 2);
		g.pose().pushMatrix();
		g.pose().translate(tx, ty);
		g.pose().scale(2f);
		g.text(font(), "kumoe", 0, 0, accent, true);
		g.pose().popMatrix();
		g.text(font(), tagline, tx, ty + font().lineHeight * 2 + 3, t.textMuted(), false);
		if (version) {
			String v = "v" + VERSION;
			g.text(font(), v, x + width - font().width(v), ty, t.textDisabled(), false);
		}
	}
}
