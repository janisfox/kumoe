package dev.janisfox.scam;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.util.Patterns;

/**
 * Rule-based scorer for one incoming chat message. Each rule has a category label and a weight; the weights of the
 * matching rules add up, and a short per-player history window raises the score of players who keep tripping rules
 * or repeat the same text. The rules are Kumoe's own and deliberately broad: the score is a hint, not a verdict.
 */
final class ScamScorer {
	private record Rule(String label, Pattern pattern, int weight) {}

	private static Rule rule(String label, String regex, int weight) {
		return new Rule(label, Pattern.compile(regex, Pattern.CASE_INSENSITIVE), weight);
	}

	// Examples are in the trailing comments.
	private static final List<Rule> RULES = List.of(
		rule("trade bait", "\\b(?:trade me|trade first|trust ?trade|i trade first|you trade first)\\b", 25), // "trade me first, i'll double it"
		rule("doubling", "\\b(?:double|triple|2x|3x|x2)\\b.{0,20}\\b(?:coins|money|items?|your)\\b", 30), // "i double your coins"
		rule("lending", "\\b(?:lend|borrow|loan|pay back|give back)\\b.{0,25}\\b(?:coins|\\d+\\s?[kmb]\\b|money|item)", 30), // "can you lend me 5m, pay back later"
		rule("giveaway", "\\b(?:giveaway|giving away|free (?:coins|rank|items?|gift)|free \\d+\\s?[kmb])\\b", 25), // "FREE coins giveaway join now"
		rule("link", "(?:https?://|www\\.|discord\\.gg/|discord\\.com/invite|bit\\.ly|\\.(?:ru|xyz|tk|gg)/)", 30), // "join discord.gg/abc"
		rule("urgency", "\\b(?:right now|hurry|last chance|limited time|only today|asap|quick(?:ly)?)\\b", 12), // "hurry, last chance"
		rule("account", "\\b(?:password|2fa|verification code|verify your account|login|log in)\\b", 40), // "send me your verification code"
		rule("off-site trade", "\\b(?:cashapp|paypal|venmo|real money|rwt|robux|gift ?card)\\b", 40), // "sell for paypal"
		rule("party bait", "\\b(?:join my party|party me|p me)\\b.{0,25}\\b(?:free|coins|rank|giveaway)\\b", 20), // "p me for free coins"
		rule("too good", "\\b(?:selling|buying)\\b.{0,30}\\b(?:cheap|1/10|90% off|half price|for 1 ?[kmb])\\b", 15)); // "selling hyperion cheap"

	private static final Pattern REPEAT_STRIP = Patterns.compile("scam.ScamScorer.REPEAT_STRIP", "[^a-z0-9]+");
	private static final long WINDOW_MS = 10 * 60 * 1000L;

	record Hit(int score, List<String> reasons) {}

	private record Seen(long time, String text, int score) {}

	private final Map<String, ArrayDeque<Seen>> history = new HashMap<>();

	/** Scores {@code text} from {@code player}; the message is added to the player's history. */
	Hit score(String player, String text) {
		int score = 0;
		List<String> reasons = new ArrayList<>();
		for (Rule r : RULES) {
			if (r.pattern.matcher(text).find()) {
				score += r.weight;
				reasons.add(r.label);
			}
		}
		long now = System.currentTimeMillis();
		String key = player.toLowerCase(Locale.ROOT);
		ArrayDeque<Seen> h = history.computeIfAbsent(key, k -> new ArrayDeque<>());
		while (!h.isEmpty() && now - h.peekFirst().time > WINDOW_MS) h.pollFirst();
		String norm = REPEAT_STRIP.matcher(text.toLowerCase(Locale.ROOT)).replaceAll("");
		int flaggedBefore = 0;
		boolean repeated = false;
		for (Seen s : h) {
			if (s.score > 0) flaggedBefore++;
			if (norm.length() > 12 && s.text.equals(norm)) repeated = true;
		}
		if (score > 0 && flaggedBefore > 0) {
			score += Math.min(30, flaggedBefore * 10);
			reasons.add("repeat offender");
		}
		if (score > 0 && repeated) {
			score += 15;
			reasons.add("repeated message");
		}
		h.addLast(new Seen(now, norm, score));
		if (history.size() > 500) history.keySet().removeIf(k -> history.get(k).isEmpty() || now - history.get(k).peekLast().time > WINDOW_MS);
		return new Hit(Math.min(100, score), reasons);
	}
}
