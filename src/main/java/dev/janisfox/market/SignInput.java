package dev.janisfox.market;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.mixin.market.SignEditScreenAccessor;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.util.Patterns;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Replaces the sign editor that Hypixel menus open for typing (Bazaar and auction searches, amounts and prices, party
 * finder notes and filters, ...) with a normal text box. The sign screen is kept alive in the background: its update
 * packet is held back ({@code SignEditScreenMixin}) until the box closes, then sent with the typed text on the first
 * line and Hypixel's prompt lines untouched. Escape sends an empty line, which Hypixel treats as cancelled.
 */
public final class SignInput {
	public static final Feature FEATURE = Features.register(new Feature("market.signinput", Category.QOL, "Text box instead of signs")
		.description("When a Hypixel menu asks you to type something on a sign (Bazaar or auction search, amounts, party finder), "
			+ "shows a normal text box instead. Enter confirms, Escape cancels."));

	/** A sign opened this soon after a menu closed was opened by that menu. */
	private static final long MENU_MS = 2000;
	private static final Pattern PROMPT_MARKER = Patterns.compile("market.SignInput.PROMPT_MARKER", "^\\^+$");
	private static final Pattern NUMERIC_PROMPT = Patterns.compile("market.SignInput.NUMERIC_PROMPT", "amount|price|bid|coins|quantity|number|how many", Pattern.CASE_INSENSITIVE);

	private static String lastMenuTitle = "";
	private static long lastMenuClosed;
	/** The sign screen whose update packet is being held back while the text box is open. */
	private static AbstractSignEditScreen held;

	private SignInput() {}

	static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (screen instanceof AbstractContainerScreen<?> c) {
				// Stamped on close, not open: the player may look at the menu for a while before clicking "Search".
				ScreenEvents.remove(screen).register(s -> {
					lastMenuTitle = ContainerHooks.title(c);
					lastMenuClosed = System.currentTimeMillis();
				});
				return;
			}
			if (!(screen instanceof AbstractSignEditScreen sign) || screen == held) return;
			String menu = recentMenu();
			SignEditScreenAccessor acc = (SignEditScreenAccessor) sign;
			String prompt = prompt(acc.kumoe$messages());
			boolean fromMenu = menu != null || hasPromptMarker(acc.kumoe$messages());
			boolean market = menu != null && isMarketMenu(menu);
			if (FEATURE.isEnabled() && SkyBlock.onHypixel() && fromMenu) {
				held = sign;
				client.gui.setScreen(new InputScreen(sign, menu, prompt, market && !NUMERIC_PROMPT.matcher(prompt).find()));
				return;
			}
			if (market && !NUMERIC_PROMPT.matcher(prompt).find()) SignComplete.attach(sign);
		});
	}

	/** Whether {@code sign}'s update packet is being held back by the text box. */
	public static boolean isHeld(AbstractSignEditScreen sign) {
		return sign == held;
	}

	/** Title of the menu that was closed just now (the one that opened a sign), or null. */
	static String recentMenu() {
		return System.currentTimeMillis() - lastMenuClosed <= MENU_MS ? lastMenuTitle : null;
	}

	static boolean isMarketMenu(String title) {
		String t = title.toLowerCase(Locale.ROOT);
		return t.contains("bazaar") || t.contains("auction") || t.contains("search");
	}

	private static boolean hasPromptMarker(String[] lines) {
		for (String l : lines) if (l != null && PROMPT_MARKER.matcher(l.strip()).matches()) return true;
		return false;
	}

	/** Hypixel's instructions on lines 2 to 4 ({@code "Enter query"}), without the {@code ^^^^} marker. */
	static String prompt(String[] lines) {
		List<String> parts = new ArrayList<>();
		for (int i = 1; i < lines.length; i++) {
			String l = lines[i] == null ? "" : lines[i].strip();
			if (!l.isEmpty() && !PROMPT_MARKER.matcher(l).matches()) parts.add(l);
		}
		return String.join(" ", parts);
	}

	/** The replacement box. Closing it in any way sends the sign exactly once. */
	private static final class InputScreen extends UIScreen {
		private final AbstractSignEditScreen sign;
		private final SignEditScreenAccessor acc;
		private final String menu;
		private final String prompt;
		private final boolean suggest;
		private final TextField field;
		private final Box suggestionBox = Box.column().gap(1);
		private List<String> suggestions = List.of();
		private String builtFor;
		private String result = "";
		private boolean sent;

		InputScreen(AbstractSignEditScreen sign, String menu, String prompt, boolean suggest) {
			super(Component.literal(prompt.isEmpty() ? "Enter text" : prompt), null);
			this.sign = sign;
			this.acc = (SignEditScreenAccessor) sign;
			this.menu = menu;
			this.prompt = prompt;
			this.suggest = suggest;
			if (suggest) BazaarData.preload();
			var font = Minecraft.getInstance().font;
			// Same limit as the sign line: Hypixel only reads what fits on it.
			int maxWidth = acc.kumoe$sign().getMaxTextLineWidth();
			String initial = acc.kumoe$messages()[0];
			this.field = new TextField()
				.placeholder(prompt.isEmpty() ? "Type here" : prompt)
				.filter(s -> font.width(s) <= maxWidth)
				.onSubmit(this::submit)
				.width(200);
			field.setText(initial == null ? "" : initial);
		}

		@Override
		protected UIComponent<?> build() {
			builtFor = null;
			Panel panel = new Panel(title).padding(8).gap(5);
			if (menu != null && !menu.isBlank()) panel.add(new Label(menu).color(() -> Theme.current.textMuted()));
			panel.add(field);
			if (suggest) panel.add(suggestionBox);
			panel.add(Box.row().gap(4).add(
				new Button("Done", b -> submit(field.getText())).accent().size(98, 18),
				new Button("Cancel", b -> cancel()).size(98, 18)));
			panel.add(new Label(suggest ? "Enter to confirm, Tab to complete, Esc to cancel" : "Enter to confirm, Esc to cancel")
				.color(() -> Theme.current.textMuted()));
			setFocus(field);
			return panel;
		}

		@Override
		public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			if (suggest) refreshSuggestions();
			super.extractRenderState(g, mouseX, mouseY, delta);
		}

		private void refreshSuggestions() {
			String typed = field.getText();
			if (typed.equals(builtFor)) return;
			builtFor = typed;
			suggestions = SignComplete.build(typed);
			suggestionBox.clear();
			for (String s : suggestions) suggestionBox.add(new Button(s, b -> submit(s)).size(200, 14));
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (event.isEscape()) {
				cancel();
				return true;
			}
			if (event.key() == InputConstants.KEY_TAB && !suggestions.isEmpty()) {
				field.setText(suggestions.get(0));
				return true;
			}
			if (getFocus() == null && event.key() != InputConstants.KEY_RETURN) setFocus(field);
			return super.keyPressed(event);
		}

		private void submit(String text) {
			result = text == null ? "" : text;
			Minecraft.getInstance().gui.setScreen(null);
		}

		private void cancel() {
			result = "";
			Minecraft.getInstance().gui.setScreen(null);
		}

		@Override
		public void onClose() {
			cancel();
		}

		/** Also runs when the server replaces the screen (new menu, teleport): the sign is answered either way. */
		@Override
		public void removed() {
			if (sent) return;
			sent = true;
			acc.kumoe$messages()[0] = result;
			if (held == sign) held = null;
			sign.removed();
		}
	}
}
