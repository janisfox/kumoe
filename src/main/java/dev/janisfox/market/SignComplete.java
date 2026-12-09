package dev.janisfox.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.mixin.market.SignEditScreenAccessor;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/**
 * Search autocomplete in the sign editor that Bazaar and auction house searches open: suggestions under the sign, Tab
 * fills in the first one. It only edits the text you are typing; you still confirm the sign yourself. Also feeds the
 * suggestions of {@link SignInput}'s text box.
 */
public final class SignComplete {
	public static final Feature FEATURE = Features.register(new Feature("market.signcomplete", Category.BAZAAR_AH, "Search autocomplete")
		.description("Suggests Bazaar and auction item names while you type a search in the sign editor. Press Tab to fill in the first suggestion."));

	private static final int MAX = 6;
	private static String lastBuilt = null;
	private static List<String> suggestions = List.of();

	private SignComplete() {}

	/**
	 * Adds the suggestions to a vanilla sign editor that a Bazaar or auction menu opened. {@link SignInput} decides when;
	 * with its text box enabled the suggestions show in the box instead.
	 */
	static void attach(AbstractSignEditScreen sign) {
		if (!FEATURE.isEnabled()) return;
		BazaarData.preload();
		lastBuilt = null;
		suggestions = List.of();
		SignEditScreenAccessor acc = (SignEditScreenAccessor) sign;
		ScreenKeyboardEvents.allowKeyPress(sign).register((s, event) -> {
			if (event.key() != InputConstants.KEY_TAB || suggestions.isEmpty() || acc.kumoe$line() != 0) return true;
			acc.kumoe$messages()[0] = suggestions.get(0);
			acc.kumoe$signField().setCursorToEnd();
			lastBuilt = null;
			return false;
		});
		ScreenEvents.afterForeground(sign).register((s, g, mx, my, tp) -> {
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
	}

	/** Up to six Bazaar / auction item names starting with {@code typed}; empty for fewer than two letters. */
	static List<String> build(String typed) {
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
