package dev.janisfox.menus;

import dev.janisfox.config.Named;
import dev.janisfox.mixin.market.SignEditScreenAccessor;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/**
 * Searching Hypixel from a custom menu's search field. Two ways, picked in the settings:
 * <ul>
 *   <li>{@link Mode#SIGN}: one click on the menu's own search button; the sign editor Hypixel opens is pre-filled with
 *       the query and you confirm it yourself (Enter or Done). Works everywhere.</li>
 *   <li>{@link Mode#COMMAND}: sends one command ({@code /ahs <query>}, {@code /bz <query>}). One step, but Hypixel
 *       only allows these commands with an active Booster Cookie.</li>
 * </ul>
 */
public final class MenuSearch {
	public enum Mode implements Named {
		SIGN("Search sign"), COMMAND("Command (Booster Cookie)");

		private final String label;

		Mode(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	/** The sign must open this soon after the click to get the query. */
	private static final long PREFILL_WINDOW_MS = 5000;

	private static String pending;
	private static long pendingAt;

	private MenuSearch() {}

	static void init() {
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (pending == null || !(screen instanceof AbstractSignEditScreen sign)) return;
			String query = pending;
			pending = null;
			if (System.currentTimeMillis() - pendingAt > PREFILL_WINDOW_MS) return;
			SignEditScreenAccessor acc = (SignEditScreenAccessor) sign;
			acc.kumoe$messages()[0] = query;
			acc.kumoe$signField().setCursorToEnd();
		});
	}

	/**
	 * Runs one search for the player's Enter or click (must be inside a player trigger).
	 *
	 * @param command    command prefix for {@link Mode#COMMAND} (e.g. {@code /ahs}), or null if the menu has none
	 * @param signButton the menu's search button, or null
	 */
	public static void search(CustomMenuScreen screen, String query, String command, BrowserMenuScreen.Part signButton) {
		String q = query.strip();
		if (MenusModule.SEARCH_MODE.get() == Mode.COMMAND && command != null && !q.isEmpty()) {
			CommandSender.send(command + " " + q);
			return;
		}
		if (signButton == null) {
			Notify.toast("Search", "This menu has no search button" + (command == null ? "." : ". Switch Custom Menus > Search with to Command."));
			return;
		}
		pending = q.isEmpty() ? null : q;
		pendingAt = System.currentTimeMillis();
		screen.click(signButton.slot(), 0);
	}
}
