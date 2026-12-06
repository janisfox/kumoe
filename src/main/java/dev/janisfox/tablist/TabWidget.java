package dev.janisfox.tablist;

import java.util.List;
import java.util.Locale;

import net.minecraft.network.chat.Component;

/**
 * One block of the SkyBlock tab list: a bold header and the lines below it.
 *
 * @param title header text without the trailing colon, empty for lines before the first header
 * @param lines the styled lines as the tab list shows them
 * @param plain the same lines without formatting, for matching
 * @param players true for the player list ({@code Players (20)})
 */
public record TabWidget(String title, List<Component> lines, List<String> plain, boolean players) {
	/** Case-insensitive prefix match on the title. */
	public boolean titled(String prefix) {
		return title.toLowerCase(Locale.ROOT).startsWith(prefix.toLowerCase(Locale.ROOT));
	}
}
