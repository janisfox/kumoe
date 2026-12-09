package dev.janisfox.tracker;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.item.Rarity;
import dev.janisfox.price.Prices;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.RateTracker;

/**
 * Generic profit tracker: items, coins and plain counters gained, valued with the current prices, for this session
 * and in total (the total is saved per profile). Used by slayer, fishing, Diana, mining, foraging and others; show it
 * with {@link TrackerHud}.
 *
 * <pre>{@code
 * ProfitTracker tracker = new ProfitTracker("diana", "Diana", Category.DIANA);
 * tracker.addItem("GRIFFIN_FEATHER", 1);
 * tracker.addCoins(50_000);
 * tracker.addCount("Inquisitors");
 * TrackerHud.register(tracker, () -> SkyBlock.isOn(Island.HUB));
 * }</pre>
 *
 * <p>Each tracker registers its own settings under the given category: view (session or total), price basis, sort
 * mode, hidden lines and a reset button. Profit per hour comes from a {@link RateTracker}, so time spent idle (AFK)
 * is not counted. All methods are for the client thread.
 */
public final class ProfitTracker {
	/** How an item is valued. */
	public enum PriceMode implements Named {
		INSTANT_SELL("Bazaar instant sell"), SELL_OFFER("Bazaar sell offer"), NPC("NPC price");

		private final String label;

		PriceMode(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	public enum Sort implements Named {
		PROFIT("Value"), AMOUNT("Amount"), NAME("Name");

		private final String label;

		Sort(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	public enum View implements Named {
		SESSION("Session"), TOTAL("Total");

		private final String label;

		View(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	/** Gains of one period. */
	public static final class Totals {
		public Map<String, Long> items = new LinkedHashMap<>();
		public double coins;
		public Map<String, Long> counts = new LinkedHashMap<>();
	}

	/** Persisted state: the total. (The session lives in memory only.) */
	public static final class Data {
		public Totals total = new Totals();
	}

	/** A line of the tracker. {@code value} is coins; {@code item} is false for coins and counters. */
	public record Line(String key, String label, long amount, double value, boolean item, boolean priced) {}

	private static final Duration AFK_AFTER = Duration.ofSeconds(90);
	private static final List<ProfitTracker> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();

	/** Every tracker created so far, in creation order. */
	public static List<ProfitTracker> all() {
		return java.util.Collections.unmodifiableList(ALL);
	}

	private final String id;
	private final String name;
	private final DataStore<Data> store;
	private final Totals session = new Totals();
	private final RateTracker rate = new RateTracker(AFK_AFTER);
	private final EnumSetting<View> view;
	private final EnumSetting<PriceMode> priceMode;
	private final EnumSetting<Sort> sort;
	private final StringListSetting hidden;

	/** Tracker whose settings appear in the Misc category. */
	public ProfitTracker(String id, String name) {
		this(id, name, Category.MISC);
	}

	/**
	 * @param id       unique id: lower-case letters, digits, {@code _} and {@code -} (also names the data file)
	 * @param name     name shown in the HUD and the settings
	 * @param category settings category
	 */
	public ProfitTracker(String id, String name, Category category) {
		this.id = id;
		this.name = name;
		this.store = DataStore.ofProfile("tracker_" + id, Data.class, Data::new);
		this.view = Settings.register(new EnumSetting<>("tracker." + id + ".view", category, name + ": show", View.class, View.SESSION)
			.description("Show this session or the total of everything tracked on this profile."));
		this.priceMode = Settings.register(new EnumSetting<>("tracker." + id + ".price", category, name + ": value items by", PriceMode.class, PriceMode.INSTANT_SELL)
			.description("Which price decides what a drop is worth."));
		this.sort = Settings.register(new EnumSetting<>("tracker." + id + ".sort", category, name + ": sort lines by", Sort.class, Sort.PROFIT));
		this.hidden = Settings.register(new StringListSetting("tracker." + id + ".hidden", category, name + ": hidden lines", List.of())
			.description("Lines (item id, item name, or counter name) that are not shown. Their value still counts.")
			.placeholder("item id or name..."));
		Settings.register(new ActionSetting("tracker." + id + ".reset", category, name + ": reset", "Reset session", this::resetSession));
		ALL.add(this);
	}

	public String id() { return id; }
	public String name() { return name; }

	// ---------------------------------------------------------------- recording

	/** Records {@code amount} of the item with NEU / SkyBlock id {@code itemId}. */
	public void addItem(String itemId, long amount) {
		if (amount <= 0) return;
		session.items.merge(itemId, amount, Long::sum);
		store.get().total.items.merge(itemId, amount, Long::sum);
		store.markDirty();
		rate.add(Math.max(1, unitValue(itemId) * amount));
	}

	public void addCoins(double coins) {
		if (coins <= 0) return;
		session.coins += coins;
		store.get().total.coins += coins;
		store.markDirty();
		rate.add(coins);
	}

	/** Counts one occurrence of {@code label} (a kill, a catch). Counters have no value. */
	public void addCount(String label) {
		addCount(label, 1);
	}

	public void addCount(String label, long n) {
		if (n <= 0) return;
		session.counts.merge(label, n, Long::sum);
		store.get().total.counts.merge(label, n, Long::sum);
		store.markDirty();
	}

	/** Clears the session (not the total) and the per-hour clock. */
	public void resetSession() {
		session.items.clear();
		session.coins = 0;
		session.counts.clear();
		rate.reset();
	}

	/** Clears the saved total of this profile. */
	public void resetTotal() {
		store.set(new Data());
	}

	// ---------------------------------------------------------------- reading

	public View view() { return view.get(); }

	/** Lines of the current view, sorted and without hidden lines; items first, then coins, then counters. */
	public List<Line> lines() {
		return lines(view.get(), false);
	}

	/** Lines of {@code which}; with {@code includeHidden} the hidden lines are kept too. */
	public List<Line> lines(View which, boolean includeHidden) {
		Totals t = which == View.SESSION ? session : store.get().total;
		List<Line> items = new ArrayList<>();
		for (Map.Entry<String, Long> e : t.items.entrySet()) {
			String label = RepoItems.displayName(e.getKey());
			if (!includeHidden && isHidden(e.getKey(), label)) continue;
			double unit = unitValue(e.getKey());
			items.add(new Line(e.getKey(), label, e.getValue(), unit * e.getValue(), true, unit > 0));
		}
		Comparator<Line> order = switch (sort.get()) {
			case PROFIT -> Comparator.comparingDouble(Line::value).reversed();
			case AMOUNT -> Comparator.comparingLong(Line::amount).reversed();
			case NAME -> Comparator.comparing(Line::label, String.CASE_INSENSITIVE_ORDER);
		};
		items.sort(order);

		List<Line> out = new ArrayList<>(items);
		if (t.coins > 0 && (includeHidden || !isHidden("coins", "Coins"))) {
			out.add(new Line("coins", "Coins", Math.round(t.coins), t.coins, false, true));
		}
		for (Map.Entry<String, Long> e : t.counts.entrySet()) {
			if (!includeHidden && isHidden(e.getKey(), e.getKey())) continue;
			out.add(new Line(e.getKey(), e.getKey(), e.getValue(), 0, false, true));
		}
		return out;
	}

	/** Total value of the whole view (hidden lines included), in coins. */
	public double totalValue() {
		return totalValue(view.get());
	}

	public double totalValue(View which) {
		Totals t = which == View.SESSION ? session : store.get().total;
		double sum = t.coins;
		for (Map.Entry<String, Long> e : t.items.entrySet()) sum += unitValue(e.getKey()) * e.getValue();
		return sum;
	}

	/** Coins per hour of this session (idle time excluded). */
	public double perHour() {
		return rate.perHour();
	}

	public boolean isPaused() {
		return rate.isPaused();
	}

	public boolean isEmpty() {
		Totals t = view.get() == View.SESSION ? session : store.get().total;
		return t.items.isEmpty() && t.coins == 0 && t.counts.isEmpty();
	}

	public boolean isHidden(String key, String label) {
		List<String> list = hidden.get();
		if (list.isEmpty()) return false;
		for (String h : list) {
			if (h.equalsIgnoreCase(key) || h.equalsIgnoreCase(label)) return true;
		}
		return false;
	}

	public void hide(String key) {
		hidden.add(key);
	}

	public void unhide(String key) {
		hidden.remove(key);
	}

	// ---------------------------------------------------------------- pricing

	/** Value of one unit under the current {@link PriceMode}; 0 if no price is known. */
	public double unitValue(String itemId) {
		return switch (priceMode.get()) {
			case INSTANT_SELL -> {
				Prices.BazaarPrice bz = Prices.bazaar(itemId);
				if (bz != null && bz.instantSell() > 0) yield bz.instantSell();
				yield auctionOrNpc(itemId);
			}
			case SELL_OFFER -> {
				Prices.BazaarPrice bz = Prices.bazaar(itemId);
				if (bz != null && bz.instantBuy() > 0) yield bz.instantBuy();
				yield auctionOrNpc(itemId);
			}
			case NPC -> {
				Double npc = Prices.npcSell(itemId);
				yield npc == null ? 0 : npc;
			}
		};
	}

	private static double auctionOrNpc(String itemId) {
		Double bin = Prices.lowestBin(itemId);
		if (bin != null && bin > 0) return bin;
		Double npc = Prices.npcSell(itemId);
		return npc == null ? 0 : npc;
	}

	/** Display color code of an item line (rarity color), {@code §f} if unknown. */
	public static String color(String itemId) {
		RepoItems.Item item = RepoItems.get(itemId);
		if (item == null) return "§f";
		Rarity r = item.rarity();
		return switch (r) {
			case COMMON -> "§f";
			case UNCOMMON -> "§a";
			case RARE -> "§9";
			case EPIC -> "§5";
			case LEGENDARY -> "§6";
			case MYTHIC -> "§d";
			case DIVINE -> "§b";
			case SPECIAL, VERY_SPECIAL -> "§c";
			default -> "§f";
		};
	}

	/** Snapshot map of key to amount for the view, for tests and exports. */
	public Map<String, Long> amounts(View which) {
		Totals t = which == View.SESSION ? session : store.get().total;
		Map<String, Long> out = new HashMap<>(t.items);
		out.putAll(t.counts);
		return out;
	}
}
