package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * The sidebar lines of one refresh. Elements claim the lines they understand; whatever nobody claimed is handed to
 * the pass-through element. Tab list lines are read-only (never claimed). Every line is available plain (for
 * matching) and with Hypixel's formatting (for showing it as is).
 */
public final class ScoreboardContext {
	/** A claimed sidebar line: the match on the plain text and the formatted line. */
	public record Hit(Matcher match, Component formatted) {}

	private final List<String> lines;
	private final List<Component> formatted;
	private final boolean[] used;

	ScoreboardContext(List<String> lines, List<Component> formatted) {
		this.lines = lines;
		this.formatted = formatted.size() == lines.size() ? formatted : null;
		this.used = new boolean[lines.size()];
	}

	private Component formatted(int i) {
		return formatted == null ? Component.literal(lines.get(i)) : clean(formatted.get(i));
	}

	/** Claims and returns the first unclaimed sidebar line matching {@code p} completely, or null. */
	public Matcher claim(Pattern p) {
		Hit h = claimHit(p);
		return h == null ? null : h.match();
	}

	/** Like {@link #claim} with the formatted line. */
	public Hit claimHit(Pattern p) {
		for (int i = 0; i < lines.size(); i++) {
			if (used[i]) continue;
			Matcher m = p.matcher(lines.get(i));
			if (m.matches()) {
				used[i] = true;
				return new Hit(m, formatted(i));
			}
		}
		return null;
	}

	/** Claims every unclaimed sidebar line matching {@code p}. */
	public List<Matcher> claimAll(Pattern p) {
		List<Matcher> out = new ArrayList<>();
		for (Hit h : claimAllHits(p)) out.add(h.match());
		return out;
	}

	/** Like {@link #claimAll} with the formatted lines. */
	public List<Hit> claimAllHits(Pattern p) {
		List<Hit> out = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) {
			if (used[i]) continue;
			Matcher m = p.matcher(lines.get(i));
			if (m.matches()) {
				used[i] = true;
				out.add(new Hit(m, formatted(i)));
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
				if (j > i && lines.get(j).isBlank()) break;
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

	/** Formatted lines nobody claimed (blank ones included). */
	List<Component> unclaimed() {
		List<Component> out = new ArrayList<>();
		for (int i = 0; i < lines.size(); i++) if (!used[i]) out.add(lines.get(i).isBlank() ? Component.empty() : formatted(i));
		return out;
	}

	/**
	 * Hypixel's sidebar lines are team prefix + filler + suffix with invisible and emoji characters in between; keeps
	 * the styles but drops those characters and the surrounding whitespace.
	 */
	static Component clean(Component c) {
		List<Object[]> parts = new ArrayList<>();
		c.visit((style, text) -> {
			StringBuilder sb = new StringBuilder(text.length());
			text.codePoints().filter(cp -> Character.isBmpCodePoint(cp) && cp != '⚽').forEach(sb::appendCodePoint);
			if (!sb.isEmpty()) parts.add(new Object[] {style, sb.toString()});
			return Optional.empty();
		}, Style.EMPTY);
		// trim leading and trailing whitespace across the pieces
		while (!parts.isEmpty() && ((String) parts.getFirst()[1]).isBlank()) parts.removeFirst();
		while (!parts.isEmpty() && ((String) parts.getLast()[1]).isBlank()) parts.removeLast();
		if (parts.isEmpty()) return Component.empty();
		parts.getFirst()[1] = ((String) parts.getFirst()[1]).stripLeading();
		parts.getLast()[1] = ((String) parts.getLast()[1]).stripTrailing();
		MutableComponent out = Component.empty();
		for (Object[] p : parts) out.append(Component.literal((String) p[1]).withStyle((Style) p[0]));
		return out;
	}
}
