package dev.janisfox.chatplus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Small helper to edit the text of a chat component while keeping its styles (colors, click and hover events).
 * Edits address ranges of {@code component.getString()}; replaced text takes the style of the first replaced
 * character, so a replaced name keeps its hover and click action.
 */
final class ChatText {
	/** Replace {@code [start, end)} by {@code text}; {@code rgb >= 0} also recolors the replacement. */
	record Edit(int start, int end, String text, int rgb) {
		static Edit replace(int start, int end, String text) {
			return new Edit(start, end, text, -1);
		}

		static Edit color(int start, int end, int rgb) {
			return new Edit(start, end, null, rgb);
		}

		static Edit insert(int at, String text) {
			return new Edit(at, at, text, -1);
		}

		static Edit insert(int at, String text, int rgb) {
			return new Edit(at, at, text, rgb);
		}
	}

	private ChatText() {}

	/** Applies non-overlapping edits. Returns {@code component} itself when there is nothing to do. */
	static Component apply(Component component, List<Edit> edits) {
		if (edits.isEmpty()) return component;
		List<Style> styles = new ArrayList<>();
		StringBuilder text = new StringBuilder();
		component.visit((style, s) -> {
			for (int i = 0; i < s.length(); i++) styles.add(style);
			text.append(s);
			return java.util.Optional.empty();
		}, Style.EMPTY);

		List<Edit> sorted = new ArrayList<>(edits);
		sorted.sort(Comparator.comparingInt(Edit::start));
		List<String> out = new ArrayList<>();
		List<Style> outStyles = new ArrayList<>();
		int pos = 0;
		for (Edit e : sorted) {
			if (e.start < pos || e.end > text.length() || e.start > e.end) continue;
			copy(text, styles, pos, e.start, out, outStyles);
			Style base = e.start < styles.size() ? styles.get(e.start) : (styles.isEmpty() ? Style.EMPTY : styles.getLast());
			if (e.rgb >= 0) base = base.withColor(TextColor.fromRgb(e.rgb));
			if (e.text == null) {
				copy(text, styles, e.start, e.end, out, outStyles, base);
			} else {
				for (int i = 0; i < e.text.length(); i++) {
					out.add(String.valueOf(e.text.charAt(i)));
					outStyles.add(base);
				}
			}
			pos = e.end;
		}
		copy(text, styles, pos, text.length(), out, outStyles);

		MutableComponent result = Component.empty();
		StringBuilder run = new StringBuilder();
		Style runStyle = null;
		for (int i = 0; i < out.size(); i++) {
			Style s = outStyles.get(i);
			if (runStyle != null && !s.equals(runStyle)) {
				result.append(Component.literal(run.toString()).setStyle(runStyle));
				run.setLength(0);
			}
			runStyle = s;
			run.append(out.get(i));
		}
		if (runStyle != null) result.append(Component.literal(run.toString()).setStyle(runStyle));
		return result;
	}

	private static void copy(StringBuilder text, List<Style> styles, int from, int to, List<String> out, List<Style> outStyles) {
		for (int i = from; i < to; i++) {
			out.add(String.valueOf(text.charAt(i)));
			outStyles.add(styles.get(i));
		}
	}

	private static void copy(StringBuilder text, List<Style> styles, int from, int to, List<String> out, List<Style> outStyles, Style style) {
		for (int i = from; i < to; i++) {
			out.add(String.valueOf(text.charAt(i)));
			outStyles.add(style);
		}
	}
}
