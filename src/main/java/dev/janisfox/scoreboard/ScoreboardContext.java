package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;

/**
 * The sidebar lines of one refresh. Elements claim the lines they understand; whatever nobody claimed is handed to
 * the pass-through element. Tab list lines are read-only (never claimed).
 */
public final class ScoreboardContext {
	private final List<String> lines;
	private final boolean[] used;

	ScoreboardContext(List<String> lines) {
		this.lines = lines;
		this.used = new boolean[lines.size()];
	}

	/** Claims and returns the first unclaimed sidebar line matching {@code p} completely, or null. */
	public Matcher claim(Pattern p) {
		for (int i = 0; i < lines.size(); i++) {
			if (used[i]) continue;
			Matcher m = p.matcher(lines.get(i));
			if (m.matches()) {
				used[i] = true;
				return m;
			}
		}
		return null;
	}

	/** Claims every unclaimed sidebar line matching {@code p}. */
	public List<Matcher> claimAll(Pattern p) {
		List<Matcher> out = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			if (used[i]) continue;
			Matcher m = p.matcher(lines.get(i));
			if (m.matches()) {
				used[i] = true;
				out.add(m);
			}
		}
		return out;
	}

	/** Claims the line equal to {@code header} and up to {@code following} lines after it. Empty if there is no header. */
	public List<String> claimBlock(String header, int following) {
		for (int i = 0; i < lines.size(); i++) {
			if (used[i] || !lines.get(i).equals(header)) continue;
			List<String> out = new ArrayList<>();
			for (int j = i; j <= i + following && j < lines.size(); j++) {
				used[j] = true;
				out.add(lines.get(j));
			}
			return out;
		}
		return List.of();
	}

	/** First tab list line matching {@code p} completely, or null. */
	public Matcher tab(Pattern p) {
		for (String line : SkyBlock.tabLines()) {
			Matcher m = p.matcher(line);
			if (m.matches()) return m;
		}
		return null;
	}

	/** Lines nobody claimed. */
	List<String> unclaimed() {
		List<String> out = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) if (!used[i]) out.add(lines.get(i));
		return out;
	}
}
