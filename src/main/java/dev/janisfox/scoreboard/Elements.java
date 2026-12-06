package dev.janisfox.scoreboard;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Party;
import dev.janisfox.tablist.TabWidget;
import dev.janisfox.tablist.TabWidgets;
import net.minecraft.network.chat.Component;

/** The built-in scoreboard elements, in their default order. */
final class Elements {
	/** Sidebar: {@code "12/05/26 m42X"} (date and lobby code). */
	private static final Pattern DATE_LOBBY = Pattern.compile("^\\d{1,2}/\\d{1,2}/\\d{2,4} (\\S+)$");
	/** Sidebar: {@code "Late Spring 15th"}. */
	private static final Pattern SB_DATE = Pattern.compile("^(?:(?:Early|Late) )?(?:Spring|Summer|Autumn|Winter) \\d+\\w\\w$");
	/** Sidebar: {@code "10:20pm ☽"}. */
	private static final Pattern SB_TIME = Pattern.compile("^\\d{1,2}:\\d{2}[ap]m\\b.*");
	/** Sidebar: {@code "⏣ Village"}, {@code "ф Wizard Tower"} in the Rift. */
	private static final Pattern LOCATION = Pattern.compile("^[⏣ф] .+$");
	/** Sidebar: {@code "Purse: 1,234"}, {@code "Piggy: 1,234"}, optionally {@code "Purse: 1,234 (+5)"}. */
	private static final Pattern PURSE = Pattern.compile("^(?:Purse|Piggy): .+$");
	/** Sidebar: {@code "Bits: 12,345"}. */
	private static final Pattern BITS = Pattern.compile("^Bits: .+$");
	/** Sidebar (Rift): {@code "Motes: 1,234"}. */
	private static final Pattern MOTES = Pattern.compile("^Motes: .+$");
	/** Tab list: {@code "Gems: 1,234"}. */
	private static final Pattern GEMS = Pattern.compile("^Gems: .+$");
	/** Tab list: {@code "Bank: 12.5M"}. */
	private static final Pattern BANK = Pattern.compile("^Bank: .+$");
	/** Sidebar: {@code "Cold: -20❄"}. */
	private static final Pattern COLD = Pattern.compile("^Cold: .+$");
	/** Sidebar: {@code "Heat: 35♨"}. */
	private static final Pattern HEAT = Pattern.compile("^Heat: .+$");
	/** Sidebar or tab list: {@code "Mithril Powder: 12,345"}. */
	private static final Pattern POWDER = Pattern.compile("^(?:Mithril|Gemstone|Glacite) Powder: .+$");
	/** Tab list: {@code "God Potion: 23h 4m"}. */
	private static final Pattern GOD_POTION = Pattern.compile("^God Potion: (.+)$");
	/** Tab list: {@code "You have a God Potion active! 23h 4m"}. */
	private static final Pattern GOD_POTION_ALT = Pattern.compile("^You have a God Potion active! (.+)$");
	private static final Pattern FOOTER = Pattern.compile("^(?:www\\.)?[\\w.-]+\\.(?:net|com)$");
	private static final DateTimeFormatter IRL = DateTimeFormatter.ofPattern("HH:mm");

	private Elements() {}

	static List<ScoreboardElement> all() {
		return List.of(
			new Lobby(),
			new Calendar(),
			new IrlTime(),
			new Sidebar("location", "Location", LOCATION),
			new Sidebar("purse", "Purse", PURSE),
			new Tabbed("bank", "Bank", BANK),
			new Sidebar("bits", "Bits", BITS),
			new Tabbed("gems", "Gems", GEMS),
			new Sidebar("motes", "Motes", MOTES),
			new Mayor(),
			new Widget("cookie", "Cookie buff", "Cookie Buff", "Cookie"),
			new GodPotion(),
			new Widget("pet", "Pet", "Pet", "Pet"),
			new Powder(),
			new Sidebar("cold", "Cold", COLD),
			new Sidebar("heat", "Heat", HEAT),
			new Slayer(),
			new PartyElement(),
			new Events(),
			new Other()
		);
	}

	/** First sidebar line matching, shown as is. */
	private static class Sidebar extends ScoreboardElement {
		private final Pattern pattern;

		Sidebar(String id, String name, Pattern pattern) {
			super(id, name);
			this.pattern = pattern;
		}

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(pattern);
			return m == null ? List.of() : List.of(Component.literal(m.group()));
		}
	}

	/** First tab list line matching, shown as is. */
	private static final class Tabbed extends ScoreboardElement {
		private final Pattern pattern;

		Tabbed(String id, String name, Pattern pattern) {
			super(id, name);
			this.pattern = pattern;
		}

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			Matcher m = ctx.tab(pattern);
			return m == null ? List.of() : List.of(Component.literal(m.group()));
		}
	}

	/** First line of a tab widget, e.g. {@code Cookie: 3d 12h}. */
	private static final class Widget extends ScoreboardElement {
		private final String title, label;

		Widget(String id, String name, String title, String label) {
			super(id, name);
			this.title = title;
			this.label = label;
		}

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			TabWidget w = TabWidgets.find(title);
			if (w == null || w.plain().isEmpty()) return List.of();
			List<Component> out = new ArrayList<>();
			for (int i = 0; i < Math.min(2, w.plain().size()); i++) {
				out.add(i == 0 ? labeled(label, w.plain().get(0)) : Component.literal(w.plain().get(i)));
			}
			return out;
		}
	}

	private static final class Lobby extends ScoreboardElement {
		Lobby() { super("lobby", "Lobby code"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			Matcher m = ctx.claim(DATE_LOBBY);
			return m == null ? List.of() : List.of(labeled("Lobby", m.group(1)));
		}
	}

	/** SkyBlock date and time on one line. */
	private static final class Calendar extends ScoreboardElement {
		Calendar() { super("calendar", "SkyBlock date and time"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			Matcher date = ctx.claim(SB_DATE);
			Matcher time = ctx.claim(SB_TIME);
			if (date == null && time == null) return List.of();
			String text = (date == null ? "" : date.group()) + (date != null && time != null ? "  " : "") + (time == null ? "" : time.group());
			return List.of(Component.literal(text));
		}
	}

	private static final class IrlTime extends ScoreboardElement {
		private int lastMinute = -1;
		private Component cached = Component.empty();

		IrlTime() { super("irl_time", "Real time"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			LocalTime now = LocalTime.now();
			int minute = now.getHour() * 60 + now.getMinute();
			if (minute != lastMinute) {
				lastMinute = minute;
				cached = labeled("Time", now.format(IRL));
			}
			return List.of(cached);
		}
	}

	private static final class Mayor extends ScoreboardElement {
		Mayor() { super("mayor", "Mayor and minister"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			String text = MayorLine.text();
			return text.isEmpty() ? List.of() : List.of(labeled("Mayor", text));
		}
	}

	private static final class GodPotion extends ScoreboardElement {
		GodPotion() { super("god_potion", "God potion"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			TabWidget w = TabWidgets.find("God Potion");
			if (w != null && !w.plain().isEmpty()) return List.of(labeled("God Potion", w.plain().get(0)));
			Matcher m = ctx.tab(GOD_POTION);
			if (m == null) m = ctx.tab(GOD_POTION_ALT);
			return m == null ? List.of() : List.of(labeled("God Potion", m.group(1)));
		}
	}

	/** Powder lines from the sidebar, or the tab list when the sidebar has none. */
	private static final class Powder extends ScoreboardElement {
		Powder() { super("powder", "Powder"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			List<Component> out = new ArrayList<>();
			for (Matcher m : ctx.claimAll(POWDER)) out.add(Component.literal(m.group()));
			if (out.isEmpty()) {
				for (String line : dev.janisfox.skyblock.SkyBlock.tabLines()) {
					if (POWDER.matcher(line).matches()) out.add(Component.literal(line));
				}
			}
			return out;
		}
	}

	/** {@code "Slayer Quest"} header, boss name and progress. */
	private static final class Slayer extends ScoreboardElement {
		Slayer() { super("slayer", "Slayer quest"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			List<String> block = ctx.claimBlock("Slayer Quest", 2);
			List<Component> out = new ArrayList<>(block.size());
			for (int i = 0; i < block.size(); i++) out.add(Component.literal(i == 0 ? "§7" + block.get(i) : block.get(i)));
			return out;
		}
	}

	private static final class PartyElement extends ScoreboardElement {
		private static final int SHOWN = 5;

		PartyElement() { super("party", "Party"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			if (!Party.inParty()) return List.of();
			List<String> members = Party.members();
			List<Component> out = new ArrayList<>();
			out.add(labeled("Party", String.valueOf(members.size())));
			for (int i = 0; i < members.size() && i < SHOWN; i++) {
				String name = members.get(i);
				out.add(Component.literal((name.equalsIgnoreCase(Party.leader()) ? "§7★ §r" : "  ") + name));
			}
			return out;
		}
	}

	private static final class Events extends ScoreboardElement {
		Events() { super("events", "Events"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			List<Component> out = new ArrayList<>();
			for (String line : EventLines.claim(ctx, ScoreboardModule.EVENT_LIMIT.value())) out.add(Component.literal(line));
			return out;
		}
	}

	/** Everything nobody understood, so new Hypixel lines never vanish. Must stay last. */
	private static final class Other extends ScoreboardElement {
		Other() { super("other", "Other lines"); }

		@Override
		public List<Component> lines(ScoreboardContext ctx) {
			List<Component> out = new ArrayList<>();
			for (String line : ctx.unclaimed()) {
				if (line.isBlank() || FOOTER.matcher(line).matches()) continue;
				out.add(Component.literal(line));
			}
			return out;
		}
	}
}
