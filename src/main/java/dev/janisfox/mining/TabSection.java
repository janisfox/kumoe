package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import dev.janisfox.skyblock.SkyBlock;

/**
 * Reads a widget section out of the tab list: a header line such as {@code "Commissions:"} followed by its rows.
 * Rows are taken while they satisfy the given predicate, so the section ends at the next header or unrelated line.
 */
final class TabSection {
	private TabSection() {}

	/**
	 * @param header header text without the trailing colon, case-insensitive ({@code "Commissions"})
	 * @param row    whether a (trimmed) line belongs to the section
	 * @return the trimmed rows, empty if the header is not in the tab list
	 */
	static List<String> read(String header, Predicate<String> row) {
		List<String> tab = SkyBlock.tabLines();
		List<String> out = new ArrayList<>();
		String wanted = header + ":";
		boolean inside = false;
		for (String raw : tab) {
			String line = raw.trim();
			if (!inside) {
				if (line.equalsIgnoreCase(wanted)) inside = true;
				continue;
			}
			if (row.test(line)) out.add(line);
			else break;
		}
		return out;
	}
}
