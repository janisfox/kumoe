package dev.janisfox.diana;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Diana trackers: drops, coins and mobs through a {@link ProfitTracker}, plus the stats HUD (mobs since the last
 * Inquisitor, burrows dug, Magic Find, past events). Everything comes from the chat lines of burrow rewards.
 */
final class DianaTrackers {
	// Example (stripped): "Wow! You dug out 123,456 coins!"
	private static final Pattern COINS = Patterns.compile("diana.DianaTrackers.COINS", "^Wow! You dug out ([\\d,.]+) coins!$");
	// Examples: "Uh oh! You dug out a Minos Hunter!", "Oi! You dug out a Minos Inquisitor!"
	private static final Pattern MOB = Patterns.compile("diana.DianaTrackers.MOB", "^(?:[A-Z][A-Za-z' ]*! )?You dug (?:out|up) (?:an? |the )?(.+?)!$");
	// Examples: "RARE DROP! You dug out a Griffin Feather!", "CRAZY RARE DROP! Daedalus Stick (+120 Magic Find)"
	private static final Pattern DROP = Patterns.compile("diana.DianaTrackers.DROP", "^(?:RARE |CRAZY RARE |VERY RARE )?DROP! (?:You dug out an? )?(.+?)!?(?: \\(.*\\))?$");
	// Example (tab list): " Magic Find: ✯ 312"
	private static final Pattern MAGIC_FIND = Patterns.compile("diana.DianaTrackers.MAGIC_FIND", "^\\s*Magic Find:\\s*\\W*(\\d[\\d,]*)");

	static final ProfitTracker TRACKER = new ProfitTracker("diana", "Diana", Category.DIANA);

	private static final Set<String> MOBS = Set.of("Minos Hunter", "Siamese Lynxes", "Minotaur", "Gaia Construct",
		"Minos Champion", "Minos Inquisitor", "King Minos", "Manticore", "Sphinx");
	private static final List<String> DROPS = List.of("griffin feather", "daedalus stick", "crochet tiger plushie",
		"antique remedies", "minos relic", "shimmering wool", "manti-core", "fateful stinger", "chimera", "brain food", "looting");

	/** Totals of one SkyBlock year (one Diana event). */
	static final class YearStats {
		long burrows, mobs, inquisitors;
		double coins;
	}

	static final class Stats {
		int sinceInquisitor;
		long burrows;
		Map<Integer, YearStats> years = new java.util.HashMap<>();
	}

	private static final DataStore<Stats> STATS = DataStore.ofProfile("diana_stats", Stats.class, Stats::new);

	private DianaTrackers() {}

	static void init() {
		TrackerHud.register(TRACKER, () -> DianaModule.TRACKER.isEnabled() && Diana.eventActive());
		TextHud.of("diana.stats", "Diana stats", DianaTrackers::statsLines)
			.title("Diana")
			.refreshTicks(10)
			.at(0.02f, 0.25f)
			.showWhen(() -> DianaModule.STATS.isEnabled() && Diana.eventActive())
			.register();

		ChatHooks.onChat(COINS, m -> {
			if (!Diana.inHub()) return;
			double coins = TextUtil.parseNumber(m.group(1));
			if (Double.isNaN(coins)) return;
			if (DianaModule.TRACKER.isEnabled()) TRACKER.addCoins(coins);
			year().coins += coins;
			STATS.markDirty();
		});
		ChatHooks.onChat(MOB, DianaTrackers::onMob);
		ChatHooks.onChat(DROP, DianaTrackers::onDrop);
	}

	private static YearStats year() {
		return STATS.get().years.computeIfAbsent(SkyBlockCalendar.now().year(), y -> new YearStats());
	}

	static void onBurrowDug() {
		Diana.markActive();
		Stats s = STATS.get();
		s.burrows++;
		year().burrows++;
		STATS.markDirty();
	}

	private static void onMob(Matcher m) {
		if (!Diana.inHub()) return;
		String name = m.group(1).strip();
		if (!MOBS.contains(name)) return;
		if (DianaModule.TRACKER.isEnabled()) TRACKER.addCount(name);
		Stats s = STATS.get();
		YearStats y = year();
		y.mobs++;
		if (name.equals("Minos Inquisitor")) {
			s.sinceInquisitor = 0;
			y.inquisitors++;
		} else {
			s.sinceInquisitor++;
		}
		STATS.markDirty();
	}

	private static void onDrop(Matcher m) {
		if (!Diana.inHub()) return;
		String name = m.group(1).strip();
		String lower = name.toLowerCase(Locale.ROOT);
		if (DROPS.stream().noneMatch(lower::contains)) return;
		String id = lower.contains("chimera") ? "ENCHANTMENT_ULTIMATE_CHIMERA_1" : null;
		if (id == null) {
			RepoItems.Item item = RepoItems.byName(name);
			if (item != null) id = item.id();
		}
		if (id == null || !DianaModule.TRACKER.isEnabled()) return;
		TRACKER.addItem(id, 1);
	}

	// ---------------------------------------------------------------- stats HUD

	private static List<Component> statsLines() {
		Stats s = STATS.get();
		List<Component> out = new ArrayList<>();
		out.add(Component.literal("§7Mobs since Inquisitor §f" + s.sinceInquisitor));
		out.add(Component.literal("§7Burrows dug §f" + TextUtil.formatCoins(s.burrows)));
		String mf = magicFind();
		if (mf != null) out.add(Component.literal("§7Magic Find §b" + mf));
		YearStats now = s.years.get(SkyBlockCalendar.now().year());
		if (now != null) {
			out.add(Component.literal("§7This event §f" + now.burrows + " burrows §8| §f" + now.mobs + " mobs §8| §6" + TextUtil.formatCoinsShort(now.coins)));
		}
		int shown = 0;
		int current = SkyBlockCalendar.now().year();
		List<Integer> years = new ArrayList<>(s.years.keySet());
		years.sort(java.util.Comparator.reverseOrder());
		for (int year : years) {
			if (year == current) continue;
			if (shown++ >= 3) break;
			YearStats y = s.years.get(year);
			out.add(Component.literal("§8Year " + year + " §7" + y.burrows + " burrows, " + y.inquisitors + " inq, §6" + TextUtil.formatCoinsShort(y.coins)));
		}
		return out;
	}

	/** Magic Find from the tab list stats widget, or null. */
	private static String magicFind() {
		for (String line : SkyBlock.tabLines()) {
			Matcher m = MAGIC_FIND.matcher(TextUtil.strip(line));
			if (m.find()) return m.group(1);
		}
		return null;
	}
}
