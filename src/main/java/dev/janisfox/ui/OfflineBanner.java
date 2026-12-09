package dev.janisfox.ui;

import java.util.List;

import dev.janisfox.Kumoe;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.net.ServiceStatus;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small banner in the top left corner while a web service Kumoe reads from is unreachable, e.g.
 * {@code ⚠ Hypixel API unreachable (timed out) · data 12m old}. Goes away by itself once the next request works.
 * Shown on Hypixel only, toggled by {@link CoreSettings#OFFLINE_BANNER}.
 */
public final class OfflineBanner {
	private static final int MARGIN = 4, PAD = 4;

	private OfflineBanner() {}

	/** Registers the HUD layer; called once from {@code KumoeClient}. */
	public static void init() {
		HudElementRegistry.addLast(Kumoe.id("offline_banner"), (g, delta) -> render(g));
	}

	/**
	 * {@code "Hypixel API unreachable (timed out) · data 12m old"}; null when everything Kumoe needs is reachable.
	 * Optional services (with a fallback) are left out.
	 */
	public static String text() {
		List<ServiceStatus.Outage> outages = ServiceStatus.outages().stream().filter(o -> !ServiceStatus.isOptional(o.service())).toList();
		if (outages.isEmpty()) return null;
		ServiceStatus.Outage o = outages.getFirst();
		String age = o.dataAge() == null ? "no data yet" : "data " + TextUtil.formatAge(o.dataAge()) + " old";
		String more = outages.size() > 1 ? " · +" + (outages.size() - 1) + " more" : "";
		return o.service() + " unreachable (" + o.error() + ") · " + age + more;
	}

	private static void render(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (!CoreSettings.OFFLINE_BANNER.get() || !SkyBlock.onHypixel() || mc.debugEntries.isOverlayVisible()) return;
		if (!ServiceStatus.anyDown()) return;
		String text = text();
		if (text == null) return;

		Font font = mc.font;
		Theme t = Theme.hud;
		String icon = "⚠ ";
		int w = Math.min(g.guiWidth() - MARGIN * 2, font.width(icon) + font.width(text) + PAD * 2 + 2);
		int h = font.lineHeight + PAD * 2 - 1;
		int x = MARGIN, y = MARGIN;
		Draw.rect(g, x, y, w, h, t.panel());
		Draw.border(g, x, y, w, h, t.border());
		Draw.rect(g, x, y, 2, h, t.warning());
		int tx = x + PAD + 2;
		g.text(font, icon, tx, y + PAD, t.warning(), false);
		tx += font.width(icon);
		String shown = font.plainSubstrByWidth(text, x + w - PAD - tx);
		g.text(font, shown, tx, y + PAD, t.text(), false);
	}
}
