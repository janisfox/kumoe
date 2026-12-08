package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import net.minecraft.network.chat.Component;

/**
 * Sidebar lines that belong to events and activities, each with a priority. When several events show at once the
 * highest priority comes first and only as many as the player allows are kept. Lines that match nothing here are
 * not lost, they are passed through by the "Other lines" element.
 */
final class EventLines {
	private record Rule(int priority, Pattern pattern) {}

	private static Rule rule(int priority, String regex) {
		return new Rule(priority, Pattern.compile(regex));
	}

	private static final List<Rule> RULES = List.of(
		// Dungeons: "Cleared: 45% (123)", "Time Elapsed: 03m 12s", "Keys: ✔ ✘", "Dungeon Cleared: 45%"
		rule(60, "^(?:Dungeon Cleared|Cleared): \\d+%.*"),
		rule(55, "^Time Elapsed: .+"),
		rule(50, "^Keys: .+"),
		// Kuudra: "Tokens: 12", "Supplies: 3", "Fuel: 40%" (not verified in game)
		rule(60, "^(?:Tokens|Supplies|Fuel|Building Progress): .+"),
		// Dojo: "Challenge: Force", "Rank: B", "Points: 120"
		rule(60, "^(?:Challenge|Rank|Belt|Points): .+"),
		// Jacob's contest: "Jacob's Contest", "Wheat with 1,234 collected"
		rule(70, "^Jacob'?s Contest.*"),
		rule(65, "^.+ with [\\d,]+ collected$"),
		// Dark Auction: "Dark Auction", "Dark Auction in 2:11" (not verified in game)
		rule(75, "^Dark Auction.*"),
		// Mining events: "Goblin Raid", "Gone with the Wind 3:10"
		rule(75, "^(?:Mithril Gourmand|Goblin Raid|Gone with the Wind|Better Together|Double Powder|Raffle|Fortunate Freezing|Fossil)\\b.*"),
		rule(75, "^Event: .+"),
		// Garden: "Visitors: 3", "Next Visitor: 2m", "Pests: 2", "Plot - 4"
		rule(40, "^(?:Next Visitor|Visitors|Pests|Cleaned|Sprays?)\\b.*"),
		rule(40, "^Plot - .+"),
		// Rift: "Time Left: 12:34", "Lifetime Motes"
		rule(65, "^Time Left: .+"),
		// Winter / Spooky / Carnival / Safari / Zoo
		rule(70, "^(?:Season of Jerry|New Year Celebration|Great Spook|Spooky Festival|Traveling Zoo|Carnival|Safari)\\b.*"),
		rule(60, "^(?:Green|Purple) Candy: .+"),
		rule(60, "^(?:Tickets|Fruit Digging|Catch a Fish|Zombie Shootout|Fishing Time).*"),
		// Generic timers: "Starting in: 02:30", "Ends in: 05:00"
		rule(80, "^(?:Starting in|Starts in|Ends in): .+")
	);

	private EventLines() {}

	/** Claims every sidebar line an event rule matches and returns them (formatted), highest priority first. */
	static List<Component> claim(ScoreboardContext ctx, int limit) {
		record Hit(int priority, Component line) {}
		List<Hit> hits = new ArrayList<>();
		for (Rule r : RULES) {
			for (ScoreboardContext.Hit h : ctx.claimAllHits(r.pattern())) hits.add(new Hit(r.priority(), h.formatted()));
		}
		hits.sort(Comparator.comparingInt(Hit::priority).reversed());
		List<Component> out = new ArrayList<>();
		for (int i = 0; i < hits.size() && i < limit; i++) out.add(hits.get(i).line());
		return out;
	}
}
