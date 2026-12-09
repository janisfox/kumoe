package dev.janisfox.diana;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;

/**
 * Sphinx question helper: when the Sphinx asks a question, the right answer is shown in the Diana HUD. It only
 * highlights; the player still clicks the answer. The chat itself is left untouched.
 */
final class Sphinx {
	private static final long SHOW_MS = 45_000;

	// Example (stripped): "A) Slime" / "   B) Mushroom Desert"
	private static final Pattern OPTION = Patterns.compile("diana.Sphinx.OPTION", "^\\s*([ABC])\\) (.+?)\\s*$");

	/** Question text (lower case) to answer. The set of answers is also used when the question line is not recognised. */
	private static final Map<String, String> ANSWERS = new LinkedHashMap<>();

	static {
		put("Which of these is NOT a pet?", "Slime");
		put("What type of mob is exclusive to the Fishing Festival?", "Shark");
		put("Where is Trevor the Trapper found?", "Mushroom Desert");
		put("Who helps you apply Rod Parts?", "Roddy");
		put("Which type of Gemstone has the lowest Breaking Power?", "Ruby");
		put("Which item rarity comes after Mythic?", "Divine");
		put("How do you obtain the Dark Purple Dye?", "Dark Auction");
		put("Who runs the Chocolate Factory?", "Hoppity");
		put("How many floors are there in The Catacombs?", "7");
		put("What is the first type of slayer Maddox offers?", "Zombie");
		put("What item do you use to kill Pests?", "Vacuum");
		put("Who owns the Gold Essence Shop?", "Marigold");
		put("Which of these is NOT a type of Gemstone?", "Prismite");
		put("What does Junker Joel collect?", "Junk");
		put("Where is the Titanoboa found?", "Backwater Bayou");
	}

	private static Set<String> allAnswers;
	private static String expected;
	private static String line;
	private static long shownAt;

	private Sphinx() {}

	private static void put(String question, String answer) {
		ANSWERS.put(question.toLowerCase(Locale.ROOT), answer);
	}

	static void init() {
		allAnswers = Set.copyOf(ANSWERS.values());
		ChatHooks.onChat(".*", m -> {
			if (!DianaModule.SPHINX.isEnabled() || !Diana.inHub()) return;
			String text = TextUtil.strip(m.group()).strip().toLowerCase(Locale.ROOT);
			for (Map.Entry<String, String> e : ANSWERS.entrySet()) {
				if (text.endsWith(e.getKey())) {
					expected = e.getValue();
					line = null;
					return;
				}
			}
		});
		ChatHooks.onChat(OPTION, m -> {
			if (!DianaModule.SPHINX.isEnabled() || !Diana.inHub()) return;
			String option = m.group(2).strip();
			boolean right = expected != null ? option.equalsIgnoreCase(expected) : allAnswers.contains(option);
			if (!right) return;
			line = "§aSphinx: §f" + m.group(1) + ") " + option;
			shownAt = System.currentTimeMillis();
			expected = null;
		});
	}

	/** HUD line with the answer, or null. */
	static String line() {
		if (line == null) return null;
		if (System.currentTimeMillis() - shownAt > SHOW_MS) {
			line = null;
			return null;
		}
		return line;
	}
}
