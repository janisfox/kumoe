package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.dungeons.DungeonSettings;
import dev.janisfox.dungeons.DungeonSettings.DungeonClass;
import dev.janisfox.dungeons.PartyFinderOverlay;
import dev.janisfox.dungeons.PartyFinderOverlay.Info;
import dev.janisfox.dungeons.PartyFinderOverlay.Member;
import dev.janisfox.menus.MenuWidgets.EntryCard;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Items;

/**
 * The dungeon Party Finder as party cards: leader, floor, note, every member's class and level, free spots and
 * whether you can join. The search field filters the listed parties locally (note, names, floor); "Needs" shows only
 * parties without the class you play. Clicking a card is one click on that party's head, as in the chest menu.
 */
final class PartyFinderMenu extends BrowserMenuScreen {
	// Party item name: "Janis's Party"
	private static final Pattern LEADER = Pattern.compile("^(\\w{1,16})'s? Party$");
	// Lore: "Floor: Floor VII", "Floor: Entrance"
	private static final Pattern FLOOR_NUMBER = Pattern.compile("(?i)(?:floor\\s+)?([IVX]+|\\d+)\\s*$");
	// Lore of a free spot in the member list: " Empty"
	private static final Pattern EMPTY_SPOT = Pattern.compile("(?i)^\\s*Empty\\s*$");

	enum Sort implements Named {
		MENU("Menu order"), LEVEL("Highest level"), SPOTS("Most free spots");

		private final String label;

		Sort(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	/** Kept between pages and visits (Hypixel opens a new menu for every page and refresh). */
	private static String filter = "";
	private static Sort sort = Sort.MENU;
	private static boolean hideFull;

	/** A party with what the card and the filters need. */
	private record Party(Part part, Info info, String leader, String floor, int free, boolean joinable, boolean blocked, String hay) {}

	PartyFinderMenu(ChestMenu menu, Component title) {
		super(menu, title);
	}

	@Override
	protected boolean isEntry(Part part) {
		if (!part.stack().is(Items.PLAYER_HEAD)) return false;
		Info info = PartyFinderOverlay.info(part.stack());
		return info != null && (!info.members().isEmpty() || !info.floor().isEmpty());
	}

	@Override
	protected String searchPlaceholder() {
		return "Filter: note, player, floor";
	}

	@Override
	protected String initialSearch() {
		return filter;
	}

	@Override
	protected void onSearchChanged(String query) {
		filter = query;
	}

	@Override
	protected void onSearchSubmit(String query) {
		setFocus(null);
	}

	@Override
	protected List<UIComponent<?>> headerChips() {
		EnumSetting<DungeonClass> wanted = DungeonSettings.WANTED_CLASS;
		Button needs = new Button(Component.empty(), b -> {
			wanted.set(step(wanted.get(), 1));
			markDirty();
		}).onRightClick(b -> {
			wanted.set(step(wanted.get(), -1));
			markDirty();
		}).text(() -> Component.literal("Needs: " + wanted.get().displayName())).size(84, 18)
			.tooltip("Only parties without this class. Right click goes back.");
		Button full = new Button(Component.empty(), b -> {
			hideFull = !hideFull;
			markDirty();
		}).text(() -> Component.literal(hideFull ? "Joinable only" : "All parties")).size(76, 18)
			.tooltip("Hide parties that are full or whose requirements you don't meet.");
		Button order = new Button(Component.empty(), b -> {
			sort = Sort.values()[(sort.ordinal() + 1) % Sort.values().length];
			markDirty();
		}).text(() -> Component.literal(sort.displayName())).size(84, 18).tooltip("Sort the parties of this page.");
		return List.of(needs, full, order);
	}

	private static DungeonClass step(DungeonClass c, int dir) {
		DungeonClass[] all = DungeonClass.values();
		return all[Math.floorMod(c.ordinal() + dir, all.length)];
	}

	@Override
	protected int minCardWidth() {
		return 180;
	}

	@Override
	protected List<Part> arrange(List<Part> entries) {
		String[] words = filter.strip().toLowerCase(Locale.ROOT).split("\\s+");
		DungeonClass wanted = DungeonSettings.WANTED_CLASS.get();
		List<Party> parties = new ArrayList<>();
		for (Part p : entries) {
			Party party = party(p);
			if (hideFull && (!party.joinable || party.free == 0)) continue;
			if (wanted != DungeonClass.ANY && party.info.hasClass(wanted.displayName())) continue;
			if (!matches(party.hay, words)) continue;
			parties.add(party);
		}
		switch (sort) {
			case LEVEL -> parties.sort(Comparator.comparingInt((Party p) -> p.info.minLevel()).reversed());
			case SPOTS -> parties.sort(Comparator.comparingInt((Party p) -> p.free).reversed());
			case MENU -> { }
		}
		List<Part> out = new ArrayList<>(parties.size());
		for (Party p : parties) out.add(p.part);
		return out;
	}

	private static boolean matches(String hay, String[] words) {
		for (String w : words) if (!w.isEmpty() && !hay.contains(w)) return false;
		return true;
	}

	@Override
	protected UIComponent<?> entryCard(Part part, int width) {
		return new PartyCard(party(part), width);
	}

	@Override
	protected String emptyText() {
		return parts().stream().anyMatch(this::isEntry)
			? "No party matches your filters."
			: "No parties listed right now. Try Refresh or change the search settings.";
	}

	@Override
	protected String status(List<Part> entries, int total) {
		String base = entries.size() == total ? total + (total == 1 ? " party" : " parties") : entries.size() + " of " + total + " parties";
		return base + ". Hover a head for the full listing.";
	}

	private Party party(Part p) {
		Info info = PartyFinderOverlay.info(p.stack());
		Matcher m = LEADER.matcher(p.name());
		String leader = m.matches() ? m.group(1) : p.name();
		int empty = 0;
		boolean join = false, blocked = false;
		for (String line : p.lore()) {
			String l = line.toLowerCase(Locale.ROOT);
			if (EMPTY_SPOT.matcher(line).matches()) empty++;
			if (l.contains("click to join")) join = true;
			if (l.contains("don't meet") || l.contains("do not meet") || l.contains("party is full") || l.contains("can't join")) blocked = true;
		}
		int free = empty > 0 ? empty : Math.max(0, 5 - info.members().size());
		StringBuilder hay = new StringBuilder(leader).append(' ').append(info.note()).append(' ').append(info.floor()).append(' ')
			.append(info.dungeon()).append(' ').append(shortFloor(info));
		for (Member mem : info.members()) hay.append(' ').append(mem.name()).append(' ').append(mem.cls());
		return new Party(p, info, leader, shortFloor(info), free, join && !blocked, blocked,
			hay.toString().toLowerCase(Locale.ROOT));
	}

	/** {@code "F7"}, {@code "M5"}, {@code "E"} (entrance) or the floor text as Hypixel wrote it. */
	private static String shortFloor(Info info) {
		String floor = info.floor();
		if (floor.isEmpty()) return "";
		if (floor.toLowerCase(Locale.ROOT).contains("entrance")) return "E";
		Matcher m = FLOOR_NUMBER.matcher(floor);
		if (!m.find()) return floor;
		boolean master = (info.dungeon() + " " + floor).toLowerCase(Locale.ROOT).contains("master");
		return (master ? "M" : "F") + roman(m.group(1));
	}

	private static int roman(String s) {
		if (s.chars().allMatch(Character::isDigit)) return Integer.parseInt(s);
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (Character.toUpperCase(s.charAt(i))) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				default -> 0;
			};
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	private final class PartyCard extends EntryCard {
		private final Party party;

		PartyCard(Party party, int width) {
			super(PartyFinderMenu.this, party.part, width, 40);
			this.party = party;
			Theme t = Theme.current;
			int min = DungeonSettings.MIN_CATA.get();
			if (min > 0 && party.info.minLevel() >= 0 && party.info.minLevel() < min) outline = Colors.withAlpha(t.danger(), 0xC0);
			else if (party.joinable && party.free > 0) outline = Colors.lerp(t.border(), t.success(), 0.45f);
			faded = party.blocked || party.free == 0;
		}

		@Override
		protected void drawBody(GuiGraphicsExtractor g, int bx, int by, int bw, int mouseX, int mouseY) {
			Theme t = theme();
			Info info = party.info;
			int right = bx + bw;
			String req = info.required() >= 0 ? "Cata " + info.required() + "+" : "";
			int left = right;
			if (!req.isEmpty()) left = textRight(g, req, right, by, t.textMuted()) - 6;
			if (!party.floor.isEmpty()) left = textRight(g, party.floor, left, by, t.accent()) - 6;
			text(g, party.leader, bx, by, left - bx, t.text());

			String note = info.note().isEmpty() ? "No note" : info.note();
			text(g, note, bx, by + 11, bw, info.note().isEmpty() ? t.textDisabled() : t.textMuted());

			int min = DungeonSettings.MIN_CATA.get();
			int cx = bx, cy = by + 22;
			var font = font();
			int chipsEnd = right - font.width("Locked") - 6;
			for (Member m : info.members()) {
				String chip = m.cls().substring(0, 1) + m.level();
				if (cx + font.width(chip) > chipsEnd) break;
				int color = min > 0 && m.level() < min ? t.danger() : PartyFinderOverlay.classColor(m.cls());
				g.text(font, chip, cx, cy, color, false);
				cx += font.width(chip) + 5;
			}
			for (int i = 0; i < party.free && cx + 6 <= chipsEnd; i++) {
				g.text(font, "+", cx, cy, t.textDisabled(), false);
				cx += font.width("+") + 5;
			}
			if (party.joinable && party.free > 0) textRight(g, "Join", right, cy, t.success());
			else if (party.blocked) textRight(g, party.free == 0 ? "Full" : "Locked", right, cy, t.danger());
		}
	}
}
