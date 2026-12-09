package dev.janisfox.qol;

import java.util.List;

import dev.janisfox.config.DoubleSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.resources.Identifier;

/**
 * Scaled and scrollable tooltips. {@code GuiGraphicsExtractorMixin} hands every tooltip to {@link #render}, which
 * re-implements vanilla's {@code GuiGraphicsExtractor.tooltip} with a scale factor and a vertical scroll offset, and
 * returns false (vanilla draws it) while neither applies.
 */
public final class TooltipTweaks {
	public static final Feature SCALE = Features.register(new Feature("qol.tooltip_scale", Category.QOL, "Tooltip scale")
		.description("Draw item tooltips bigger or smaller.").defaultEnabled(false));

	public static final DoubleSetting SCALE_VALUE = Settings.register(
		new DoubleSetting("qol.tooltip_scale.value", Category.QOL, "Scale", 1.0, 0.5, 1.5, 0.05)
			.format(v -> Math.round(v * 100) + "%").parent(SCALE));

	public static final Feature SCROLL = Features.register(new Feature("qol.tooltip_scroll", Category.QOL, "Scrollable tooltips")
		.description("Scroll tooltips taller than the screen with the mouse wheel."));

	private static final int MARGIN = 4, STEP = 14;

	private static double scroll;
	private static int maxScroll;
	private static long key;
	private static long lastTall;

	private TooltipTweaks() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) ->
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, dx, dy) -> {
				if (!SCROLL.isEnabled() || System.currentTimeMillis() - lastTall > 150 || maxScroll <= 0 || dy == 0) return true;
				scroll = Math.clamp(scroll - Math.signum(dy) * STEP, 0, maxScroll);
				return false;
			}));
	}

	/**
	 * @param titleGap whether the first line is set apart from the rest by a small gap, like vanilla does
	 * @return true if the tooltip was drawn here and vanilla must skip it.
	 */
	public static boolean render(GuiGraphicsExtractor g, Font font, List<ClientTooltipComponent> lines, int xo, int yo,
			ClientTooltipPositioner positioner, Identifier style, boolean titleGap) {
		float scale = SCALE.isEnabled() ? SCALE_VALUE.get().floatValue() : 1f;
		boolean scrollOn = SCROLL.isEnabled();
		if (Math.abs(scale - 1f) < 0.005f && !scrollOn) return false;

		int w = 0, h = titleGap && lines.size() == 1 ? -2 : 0;
		long sig = lines.size();
		for (int i = 0; i < lines.size(); i++) {
			ClientTooltipComponent line = lines.get(i);
			int lw = line.getWidth(font);
			if (lw > w) w = lw;
			h += line.getHeight(font);
			sig = sig * 31 + lw * (i + 7L);
		}

		int sw = (int) (g.guiWidth() / scale), sh = (int) (g.guiHeight() / scale);
		boolean tall = scrollOn && h > sh - 2 * MARGIN;
		if (!tall && Math.abs(scale - 1f) < 0.005f) return false;

		int x, y;
		if (tall) {
			// Reset the scroll when a different tooltip shows up or after a pause.
			long now = System.currentTimeMillis();
			if (sig != key || now - lastTall > 300) scroll = 0;
			key = sig;
			lastTall = now;
			maxScroll = h - (sh - 2 * MARGIN);
			scroll = Math.clamp(scroll, 0, maxScroll);
			var pos = positioner.positionTooltip(sw, sh, (int) (xo / scale), (int) (yo / scale), w, Math.min(h, sh - 2 * MARGIN));
			x = pos.x();
			y = MARGIN - (int) scroll;
		} else {
			maxScroll = 0;
			var pos = positioner.positionTooltip(sw, sh, (int) (xo / scale), (int) (yo / scale), w, h);
			x = pos.x();
			y = pos.y();
		}

		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
		TooltipRenderUtil.extractTooltipBackground(g, x, y, w, h, style);
		int localY = y;
		for (int i = 0; i < lines.size(); i++) {
			ClientTooltipComponent line = lines.get(i);
			line.extractText(g, font, x, localY);
			localY += line.getHeight(font) + (titleGap && i == 0 ? 2 : 0);
		}
		localY = y;
		for (int i = 0; i < lines.size(); i++) {
			ClientTooltipComponent line = lines.get(i);
			line.extractImage(font, x, localY, w, h, g);
			localY += line.getHeight(font) + (titleGap && i == 0 ? 2 : 0);
		}
		g.pose().popMatrix();
		return true;
	}
}
