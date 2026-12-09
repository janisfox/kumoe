package dev.janisfox.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.mixin.market.SignEditScreenAccessor;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/**
 * Search autocomplete in the sign editor that Bazaar and auction house searches open: suggestions under the sign, Tab
 * fills in the first one. It only edits the text you are typing; you still confirm the sign yourself.
 */
public final class SignComplete {
	public static final Feature FEATURE = Features.register(new Feature("market.signcomplete", Category.BAZAAR_AH, "Search autocomplete")
		.description("Suggests Bazaar and auction item names while you type a search in the sign editor. Press Tab to fill in the first suggestion."));

	private static final int MAX = 6;
	private static final long CONTEXT_MS = 4000;
	private static long lastMarketScreen;
	private static String lastBuilt = null;
	private static List<String> suggestions = List.of();

	private SignComplete() {}

	static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof MenuAccess<?>) {
				// container screens and Kumoe's custom menus (custom Bazaar / Auction House) alike
				String t = dev.janisfox.util.TextUtil.strip(screen.getTitle().getString()).toLowerCase(Locale.ROOT);
				if (t.contains("bazaar") || t.contains("auction") || t.contains("search")) lastMarketScreen = System.currentTimeMillis();
				return;
			}
			if (!(screen instanceof AbstractSignEditScreen sign) || !FEATURE.isEnabled()) return;
			if (System.currentTimeMillis() - lastMarketScreen > CONTEXT_MS) return;
			BazaarData.preload();
			lastBuilt = null;
			suggestions = List.of();
			SignEditScreenAccessor acc = (SignEditScreenAccessor) sign;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (event.key() != GLFW.GLFW_KEY_TAB || suggestions.isEmpty() || acc.kumoe$line() != 0) return true;
				acc.kumoe$messages()[0] = suggestions.get(0);
				acc.kumoe$signField().setCursorToEnd();
				lastBuilt = null;
				return false;
			});
			ScreenEvents.afterForeground(screen).register((s, g, mx, my, tp) -> {
				if (acc.kumoe$line() != 0) return;
				String typed = acc.kumoe$messages()[0];
				if (typed == null) typed = "";
				if (!typed.equals(lastBuilt)) {
					lastBuilt = typed;
					suggestions = build(typed);
				}
				if (suggestions.isEmpty()) return;
				Theme t = Theme.current;
				var font = Minecraft.getInstance().font;
				int bw = 120;
				int x = s.width / 2 - bw / 2, y = s.height / 2 + 70;
				Draw.box(g, x, y, bw, 6 + suggestions.size() * 11 + 10, t.panel(), t.border());
				for (int i = 0; i < suggestions.size(); i++) {
					g.text(font, font.plainSubstrByWidth(suggestions.get(i), bw - 8), x + 4, y + 4 + i * 11, i == 0 ? t.accent() : t.text(), false);
				}
				g.text(font, "Tab to complete", x + 4, y + 6 + suggestions.size() * 11, t.textMuted(), false);
			});
		});
	}

	private static List<String> build(String typed) {
		String q = typed.strip().toLowerCase(Locale.ROOT);
		if (q.length() < 2) return List.of();
		List<String> out = new ArrayList<>();
		for (String id : BazaarData.all().keySet()) {
			String name = BazaarData.displayName(id);
			if (name.toLowerCase(Locale.ROOT).startsWith(q) && !name.equalsIgnoreCase(typed.strip())) out.add(name);
		}
		if (out.size() < MAX) {
			for (String key : BazaarData.completionKeys()) {
				if (out.size() >= MAX * 4) break;
				String name = BazaarData.prettify(key);
				if (name.toLowerCase(Locale.ROOT).startsWith(q) && !name.equalsIgnoreCase(typed.strip()) && !out.contains(name)) out.add(name);
			}
		}
		out.sort(String::compareTo);
		return out.size() > MAX ? new ArrayList<>(out.subList(0, MAX)) : out;
	}
}
