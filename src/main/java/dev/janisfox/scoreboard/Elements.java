package dev.janisfox.scoreboard;

import static dev.janisfox.scoreboard.ScoreboardElement.Section.ACTIVITY;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.MONEY;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.OTHER;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.PARTY;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.SERVER;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.STATUS;
import static dev.janisfox.scoreboard.ScoreboardElement.Section.TIME;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.hudwidgets.MayorInfo;
import dev.janisfox.skyblock.Party;
import dev.janisfox.tablist.TabWidget;
import dev.janisfox.tablist.TabWidgets;
import dev.janisfox.util.Patterns;
import net.minecraft.network.chat.Component;

/**
 * The built-in scoreboard elements, in their default order. Values get the colors SkyBlock uses for them (coins gold,
 * bits aqua, ...), so the board reads at a glance.
 */
final class Elements {
	/** Sidebar: {@code "12/05/26 m42X"} (date and lobby code). */
	private static final Pattern DATE_LOBBY = Patterns.compile("scoreboard.Elements.DATE_LOBBY", "^\\d{1,2}/\\d{1,2}/\\d{2,4} (\\S+)$");
	/** Sidebar: {@code "Late Spring 15th"}. */
	private static final Pattern SB_DATE = Patterns.compile("scoreboard.Elements.SB_DATE", "^(?:(?:Early|Late) )?(?:Spring|Summer|Autumn|Winter) \\d+\\w\\w$");
	/** Sidebar: {@code "10:20pm ☽"} or {@code "10:20am ☀"}. */
	private static final Pattern SB_TIME = Patterns.compile("scoreboard.Elements.SB_TIME", "^(\\d{1,2}:\\d{2}[ap]m)\\s*(.*)$");
	/** Sidebar: {@code "⏣ Village"}, {@code "ф Wizard Tower"} in the Rift. */
	private static final Pattern LOCATION = Patterns.compile("scoreboard.Elements.LOCATION", "^([⏣ф]) (.+)$");
	/**
	 * Sidebar: {@code "Purse: 1,234"}, {@code "Piggy: 1,234"}, optionally {@code "Purse: 1,234 (+5)"}. Hypixel cuts long
	 * sidebar lines, so the change may come without its closing parenthesis ({@code "Purse: 12,345,678 (+1,23"}).
	 */
	private static final Pattern PURSE = Patterns.compile("scoreboard.Elements.PURSE", "^(Purse|Piggy): ([\\d,.]+)\\s*(\\([^)]*\\)?)?.*$");
	private static final Pattern BITS = Patterns.compile("scoreboard.Elements.BITS", "^Bits: ([\\d,.]+)\\s*(\\([^)]*\\)?)?.*$");
	private static final Pattern MOTES = Patterns.compile("scoreboard.Elements.MOTES", "^Motes: ([\\d,.]+)\\s*(\\([^)]*\\)?)?.*$");
	private static final Pattern COPPER = Patterns.compile("scoreboard.Elements.COPPER", "^Copper: ([\\d,.]+)\\s*(\\([^)]*\\)?)?.*$");
	private static final Pattern NORTH_STARS = Patterns.compile("scoreboard.Elements.NORTH_STARS", "^North Stars: ([\\d,.]+)\\s*(\\([^)]*\\)?)?.*$");
	/** Tab list: {@code "Gems: 1,234"}. */
	private static final Pattern GEMS = Patterns.compile("scoreboard.Elements.GEMS", "^Gems: (.+)$");
	/** Tab list: {@code "Bank: 12.5M"} or {@code "Bank: 12.5M / 1.2M"} (co-op). */
	private static final Pattern BANK = Patterns.compile("scoreboard.Elements.BANK", "^Bank: (.+)$");
	/** Sidebar: {@code "Cold: -20❄"}. */
	private static final Pattern COLD = Patterns.compile("scoreboard.Elements.COLD", "^Cold: (.+)$");
	/** Sidebar: {@code "Heat: 35♨"}. */
	private static final Pattern HEAT = Patterns.compile("scoreboard.Elements.HEAT", "^Heat: (.+)$");
	/** Sidebar or tab list: {@code "Mithril Powder: 12,345"} or {@code "Mithril: 12,345"}. */
	private static final Pattern POWDER = Patterns.compile("scoreboard.Elements.POWDER", "^(Mithril|Gemstone|Glacite)(?: Powder)?: (.+)$");
	/** Tab list: {@code "God Potion: 23h 4m"}. */
	private static final Pattern GOD_POTION = Patterns.compile("scoreboard.Elements.GOD_POTION", "^God Potion: (.+)$");
	/** Tab list: {@code "You have a God Potion active! 23h 4m"}. */
	private static final Pattern GOD_POTION_ALT = Patterns.compile("scoreboard.Elements.GOD_POTION_ALT", "^You have a God Potion active! (.+)$");
	private static final Pattern FOOTER = Patterns.compile("scoreboard.Elements.FOOTER", "^(?:www\\.)?[\\w.-]+\\.(?:net|com)$");
	private static final DateTimeFormatter IRL = DateTimeFormatter.ofPattern("HH:mm");

	private Elements() {}

	static List<ScoreboardElement> all() {
		return List.of(
			new Lobby(),
			new Calendar(),
			new IrlTime(),
			new Location(),
			new Amount("purse", "Purse", PURSE, "§6", 2),
			new Tabbed("bank", "Bank", BANK, "§6"),
			new Amount("bits", "Bits", BITS, "§b", 1),
			new Tabbed("gems", "Gems", GEMS, "§a"),
			new Amount("motes", "Motes", MOTES, "§d", 1),
			new Amount("copper", "Copper", COPPER, "§c", 1),
			new Amount("north_stars", "North Stars", NORTH_STARS, "§d", 1),
			new Mayor(),
			new Widget("cookie", "Cookie buff", "Cookie Buff", "Cookie"),
			new GodPotion(),
			new Widget("pet", "Pet", "Pet", "Pet"),
			new Objective(),
			new Powder(),
			new Sidebar("cold", "Cold", COLD, "§b"),
			new Sidebar("heat", "Heat", HEAT, "§c"),
			new Slayer(),
			new Events(),
			new PartyElement(),
			new Other()
		);
	}

	/** First sidebar line {@code "Label: value"} matching, value in {@code color}. */
	private static final class Sidebar extends ScoreboardElement {
		private final Pattern pattern;
		private final String color;

		Sidebar(String id, String name, Pattern pattern, String color) {
			super(id, name, ACTIVITY);
			this.pattern = pattern;
			this.color = color;
		}

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(pattern);
			return m == null ? List.of() : List.of(labeled(name(), color + m.group(1)));
		}
	}

	/**
	 * Currency line like {@code "Purse: 1,234 (+5)"}: the amount in the currency's color, the change after it in
	 * yellow. {@code labelGroup} is the group holding the amount (Purse / Piggy keep their own label).
	 */
	private static final class Amount extends ScoreboardElement {
		private final Pattern pattern;
		private final String color;
		private final int amountGroup;

		Amount(String id, String name, Pattern pattern, String color, int amountGroup) {
			super(id, name, MONEY);
			this.pattern = pattern;
			this.color = color;
			this.amountGroup = amountGroup;
		}

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(pattern);
			if (m == null) return List.of();
			String label = amountGroup == 2 ? m.group(1) : name();
			String change = m.group(amountGroup + 1);
			if (change != null && change.length() > 1 && !change.endsWith(")")) change += ")";
			else if (change != null && change.length() <= 1) change = null;
			return List.of(labeled(label, color + m.group(amountGroup) + (change == null ? "" : " §e" + change)));
		}
	}

	/** First tab list line matching, value in {@code color}. */
	private static final class Tabbed extends ScoreboardElement {
		private final Pattern pattern;
		private final String color;

		Tabbed(String id, String name, Pattern pattern, String color) {
			super(id, name, MONEY);
			this.pattern = pattern;
			this.color = color;
		}

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher m = ctx.tab(pattern);
			return m == null ? List.of() : List.of(labeled(name(), color + m.group(1).replace(" / ", " §7/ " + color)));
		}
	}

	/** First lines of a tab widget with the tab list's own colors, e.g. {@code Cookie: 3d 12h}. */
	private static final class Widget extends ScoreboardElement {
		private final String title, label;

		Widget(String id, String name, String title, String label) {
			super(id, name, STATUS);
			this.title = title;
			this.label = label;
		}

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			TabWidget w = TabWidgets.find(title);
			if (w == null || w.lines().isEmpty()) return List.of();
			List<Row> out = new ArrayList<>(2);
			out.add(new Row(Component.literal(label), ScoreboardContext.clean(w.lines().get(0))));
			if (w.lines().size() > 1 && !w.plain().get(1).isBlank()) out.add(Row.full(ScoreboardContext.clean(w.lines().get(1))));
			return out;
		}
	}

	private static final class Lobby extends ScoreboardElement {
		Lobby() { super("lobby", "Server and lobby", SERVER); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(DATE_LOBBY);
			return m == null ? List.of() : List.of(labeled("Server", "§8" + m.group(1)));
		}
	}

	/** SkyBlock date on the left, time on the right (day / night glyph colored). */
	private static final class Calendar extends ScoreboardElement {
		Calendar() { super("calendar", "SkyBlock date and time", TIME); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher date = ctx.claim(SB_DATE);
			Matcher time = ctx.claim(SB_TIME);
			if (date == null && time == null) return List.of();
			String t = "";
			if (time != null) {
				String glyph = time.group(2).strip();
				String color = glyph.contains("☀") ? "§e" : glyph.contains("☽") ? "§b" : "§7";
				t = "§f" + time.group(1) + (glyph.isEmpty() ? "" : " " + color + glyph);
			}
			if (date == null) return List.of(labeled("Time", t));
			return List.of(new Row(Component.literal("§f" + date.group()), Component.literal(t)));
		}
	}

	private static final class IrlTime extends ScoreboardElement {
		private int lastMinute = -1;
		private Row cached;

		IrlTime() { super("irl_time", "Real time", TIME); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			LocalTime now = LocalTime.now();
			int minute = now.getHour() * 60 + now.getMinute();
			if (minute != lastMinute || cached == null) {
				lastMinute = minute;
				cached = labeled("Real time", "§7" + now.format(IRL));
			}
			return List.of(cached);
		}
	}

	/** {@code "⏣ Village"}: the glyph in pink, the area in white. */
	private static final class Location extends ScoreboardElement {
		Location() { super("location", "Location", TIME); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(LOCATION);
			return m == null ? List.of() : List.of(Row.full("§d" + m.group(1) + " §f" + m.group(2)));
		}
	}

	private static final class Mayor extends ScoreboardElement {
		Mayor() { super("mayor", "Mayor and minister", STATUS); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			MayorInfo.ensureLoaded();
			String mayor = MayorInfo.mayor();
			if (mayor.isEmpty()) return List.of();
			String minister = MayorInfo.minister();
			return List.of(labeled("Mayor", "§e" + mayor + (minister.isEmpty() ? "" : " §8· §b" + minister)));
		}
	}

	private static final class GodPotion extends ScoreboardElement {
		GodPotion() { super("god_potion", "God potion", STATUS); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			TabWidget w = TabWidgets.find("God Potion");
			if (w != null && !w.plain().isEmpty()) return List.of(labeled("God Potion", "§c" + w.plain().get(0)));
			Matcher m = ctx.tab(GOD_POTION);
			if (m == null) m = ctx.tab(GOD_POTION_ALT);
			return m == null ? List.of() : List.of(labeled("God Potion", "§c" + m.group(1)));
		}
	}

	/** {@code "Objective"} and the line under it. */
	private static final class Objective extends ScoreboardElement {
		Objective() { super("objective", "Objective", ACTIVITY); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			List<String> block = ctx.claimBlock("Objective", 1);
			if (block.size() < 2) return List.of();
			return List.of(labeled("Objective", "§e" + block.get(1)));
		}
	}

	/** Powder from the sidebar, or the tab list when the sidebar has none; each kind in its color. */
	private static final class Powder extends ScoreboardElement {
		Powder() { super("powder", "Powder", ACTIVITY); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			List<Row> out = new ArrayList<>(3);
			for (Matcher m : ctx.claimAll(POWDER)) out.add(row(m));
			if (out.isEmpty() && dev.janisfox.skyblock.SkyBlock.isOn(dev.janisfox.skyblock.Island.DWARVEN_MINES,
				dev.janisfox.skyblock.Island.CRYSTAL_HOLLOWS, dev.janisfox.skyblock.Island.MINESHAFT)) {
				for (String line : dev.janisfox.skyblock.SkyBlock.tabLines()) {
					Matcher m = POWDER.matcher(line);
					if (m.matches()) out.add(row(m));
				}
			}
			return out;
		}

		private static Row row(Matcher m) {
			String color = switch (m.group(1)) {
				case "Mithril" -> "§2";
				case "Gemstone" -> "§d";
				default -> "§b";
			};
			return labeled(m.group(1), color + m.group(2));
		}
	}

	/** {@code "Slayer Quest"}: the boss in red, the progress in yellow. */
	private static final class Slayer extends ScoreboardElement {
		Slayer() { super("slayer", "Slayer quest", ACTIVITY); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			List<String> block = ctx.claimBlock("Slayer Quest", 2);
			if (block.size() < 2) return List.of();
			List<Row> out = new ArrayList<>(2);
			out.add(labeled("Slayer", "§c" + block.get(1)));
			if (block.size() > 2) out.add(Row.full("  §e" + block.get(2)));
			return out;
		}
	}

	private static final class PartyElement extends ScoreboardElement {
		private static final int SHOWN = 5;

		PartyElement() { super("party", "Party", PARTY); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			if (!Party.inParty()) return List.of();
			List<String> members = Party.members();
			List<Row> out = new ArrayList<>();
			out.add(labeled("Party", "§a" + members.size() + (members.size() == 1 ? " member" : " members")));
			for (int i = 0; i < members.size() && i < SHOWN; i++) {
				String name = members.get(i);
				boolean leader = name.equalsIgnoreCase(Party.leader());
				out.add(Row.full((leader ? " §6★ §f" : "   §f") + name));
			}
			if (members.size() > SHOWN) out.add(Row.full("   §8+" + (members.size() - SHOWN) + " more"));
			return out;
		}
	}

	/** Event lines by priority, with Hypixel's own colors. */
	private static final class Events extends ScoreboardElement {
		Events() { super("events", "Events", ACTIVITY); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			List<Row> out = new ArrayList<>();
			for (Component line : EventLines.claim(ctx, ScoreboardModule.EVENT_LIMIT.value())) out.add(Row.full(line));
			return out;
		}
	}

	/** Everything nobody understood, with Hypixel's colors, so new lines never vanish. Must stay last. */
	private static final class Other extends ScoreboardElement {
		Other() { super("other", "Other lines", OTHER); }

		@Override
		public List<Row> lines(ScoreboardContext ctx) {
			List<Row> out = new ArrayList<>();
			for (Component line : ctx.unclaimed()) {
				String s = line.getString();
				if (s.isBlank() || FOOTER.matcher(dev.janisfox.util.TextUtil.strip(s).strip()).matches()) continue;
				out.add(Row.full(line));
			}
			return out;
		}
	}
}
