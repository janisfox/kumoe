package dev.janisfox.slayer;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

/**
 * Slayer profit tracker: quest start cost and valued drops, per boss type, for this session and in total.
 *
 * <p>Cost: charged when a quest appears on the scoreboard shortly after the {@code SLAYER QUEST STARTED!} chat line,
 * from {@link #COSTS} (best-effort table) minus the configured discount. A boss counts as killed on
 * {@code SLAYER QUEST COMPLETE!}; failed quests only add their cost.
 *
 * <p>Drops: chat lines such as {@code RARE DROP! (Foul Flesh)}. They only count while a quest is active or shortly
 * after it ended (the same drop lines also appear for non-slayer mobs). Values come from {@link SlayerDrops}.
 */
public final class SlayerProfit {
	/** Per-type counters. */
	public static final class Stats {
		public int bosses, failed, drops;
		public double cost, income;

		public double profit() { return income - cost; }
	}

	/** Persisted totals. */
	public static final class Data {
		public Map<String, Stats> types = new TreeMap<>();
	}

	private record Drop(String text, double value, boolean priced) {}

	// "RARE DROP! (Foul Flesh)", "CRAZY RARE DROP! (Overflux Capacitor) (+123% ✯ Magic Find)", "PRAY TO RNGESUS DROP! (X)"
	private static final Pattern DROP = Patterns.compile("slayer.SlayerProfit.DROP", 
		"^\\s*(RARE|VERY RARE|CRAZY RARE|INSANE|PRAY TO RNGESUS) DROP!\\s*\\((.+?)\\)(?: \\(\\+[\\d,.]+% ✯ Magic Find\\))?\\s*$");
	// "RNG METER! ..." / "RNG Meter - ..." (exact wording unknown, shown as-is in the last drops list)
	private static final Pattern RNG_METER = Patterns.compile("slayer.SlayerProfit.RNG_METER", "^(?i)\\s*(.*RNG METER.*)$");

	/**
	 * Quest start cost per tier I..V. Best-effort values: most slayers 2k / 7.5k / 20k / 50k / 100k, Inferno Demonlord
	 * more expensive. Unknown bosses use the default row.
	 */
	private static final double[] DEFAULT_COSTS = {2_000, 7_500, 20_000, 50_000, 100_000};
	private static final Map<String, double[]> COSTS = Map.of(
		"Inferno Demonlord", new double[] {10_000, 25_000, 60_000, 150_000, 400_000});

	/** Session-wide bosses killed; powers bosses/h on both HUDs. */
	public static final RateTracker BOSSES = new RateTracker(Duration.ofMinutes(5));

	private static final Map<String, Stats> SESSION = new TreeMap<>();
	private static final Deque<Drop> RECENT = new ArrayDeque<>();
	private static DataStore<Data> store;
	private static long activeUntil;

	private SlayerProfit() {}

	public static void init() {
		store = DataStore.of("slayer_stats", Data.class, Data::new);
		ChatHooks.onChat(DROP, m -> onDrop(m.group(1), m.group(2)));
		ChatHooks.onChat(RNG_METER, m -> addRecent(new Drop(m.group(1).strip(), 0, true)));

		Settings.register(new ActionSetting("slayer.profit.reset", Category.SLAYER, "Reset session", "Reset", SlayerProfit::resetSession)
			.parent(SlayerSettings.PROFIT));

		TextHud.of("slayer.profit", "Slayer profit", SlayerProfit::hudLines)
			.title("Slayer profit")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.02f, 0.65f)
			.showWhen(() -> SlayerSettings.PROFIT.isEnabled() && SkyBlock.inSkyBlock())
			.register();

		KumoeCommands.sub(() -> ClientCommands.literal("slayer")
			.then(ClientCommands.literal("stats").executes(ctx -> {
				printStats(ctx.getSource()::sendFeedback);
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("reset").executes(ctx -> {
				resetSession();
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Slayer session reset."));
				return Command.SINGLE_SUCCESS;
			}).then(ClientCommands.literal("all").executes(ctx -> {
				resetSession();
				store.edit(d -> d.types.clear());
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Slayer session and totals reset."));
				return Command.SINGLE_SUCCESS;
			}))));
	}

	// ---------------------------------------------------------------- events

	static void onStart(String boss, int tier) {
		double[] row = COSTS.getOrDefault(boss, DEFAULT_COSTS);
		double base = tier >= 1 && tier <= row.length ? row[tier - 1] : 0;
		double cost = base * (100 - SlayerSettings.DISCOUNT.get()) / 100.0;
		if (cost > 0) edit(boss, s -> s.cost += cost);
		activeUntil = Long.MAX_VALUE;
	}

	static void onComplete(String boss) {
		edit(boss, s -> s.bosses++);
		BOSSES.add(1);
		activeUntil = System.currentTimeMillis() + 60_000;
	}

	static void onFailed(String boss) {
		edit(boss, s -> s.failed++);
		activeUntil = System.currentTimeMillis() + 10_000;
	}

	static void noteSlain() {
		activeUntil = System.currentTimeMillis() + 60_000;
	}

	private static void onDrop(String rarity, String name) {
		String boss = SlayerQuest.lastBoss();
		if (boss == null) return;
		if (SlayerQuest.current() == null && System.currentTimeMillis() > activeUntil) return;
		if (!SlayerSettings.PROFIT.isEnabled()) return;
		int count = 1;
		var m = Pattern.compile("^(\\d+)x (.+)$").matcher(name);
		if (m.matches()) {
			count = Integer.parseInt(m.group(1));
			name = m.group(2);
		}
		double unit = SlayerDrops.value(name);
		boolean priced = !Double.isNaN(unit);
		double value = priced ? unit * count : 0;
		edit(boss, s -> {
			s.drops++;
			s.income += value;
		});
		addRecent(new Drop(rarity + ": " + (count > 1 ? count + "x " : "") + name, value, priced));
	}

	private static void addRecent(Drop d) {
		RECENT.addFirst(d);
		while (RECENT.size() > 5) RECENT.removeLast();
	}

	private static void edit(String boss, java.util.function.Consumer<Stats> change) {
		change.accept(SESSION.computeIfAbsent(boss, k -> new Stats()));
		store.edit(d -> change.accept(d.types.computeIfAbsent(boss, k -> new Stats())));
	}

	public static void resetSession() {
		SESSION.clear();
		RECENT.clear();
		BOSSES.reset();
	}

	// ---------------------------------------------------------------- output

	private static Stats sum(Map<String, Stats> map) {
		Stats t = new Stats();
		for (Stats s : map.values()) {
			t.bosses += s.bosses;
			t.failed += s.failed;
			t.drops += s.drops;
			t.cost += s.cost;
			t.income += s.income;
		}
		return t;
	}

	private static List<Component> hudLines() {
		Theme t = Theme.current;
		Stats s = sum(SESSION);
		if (s.bosses == 0 && s.cost == 0 && s.income == 0) return List.of();
		List<Component> out = new ArrayList<>();
		double profit = s.profit();
		out.add(SlayerQuest.colored("Profit: " + TextUtil.formatCoinsShort(profit), profit >= 0 ? t.success() : t.danger()));
		double perBoss = s.bosses > 0 ? profit / s.bosses : 0;
		double perHour = perBoss * BOSSES.perHour();
		out.add(SlayerQuest.colored(TextUtil.formatCoinsShort(perHour) + "/h", t.textMuted()));
		out.add(SlayerQuest.colored(String.format(Locale.ROOT, "%d bosses, %.1f/h", s.bosses, BOSSES.perHour()), t.textMuted()));
		for (Drop d : RECENT) {
			out.add(SlayerQuest.colored(d.text() + (d.priced() ? (d.value() > 0 ? " (" + TextUtil.formatCoinsShort(d.value()) + ")" : "") : " (?)"), t.text()));
		}
		return out;
	}

	private static void printStats(java.util.function.Consumer<Component> out) {
		out.accept(Component.literal("§d[Kumoe] §7Slayer stats (session / total)"));
		Map<String, Stats> total = store.get().types;
		java.util.TreeSet<String> names = new java.util.TreeSet<>(total.keySet());
		names.addAll(SESSION.keySet());
		if (names.isEmpty()) out.accept(Component.literal("§7No slayer data yet."));
		for (String n : names) out.accept(line(n, SESSION.get(n), total.get(n)));
		out.accept(line("All", sum(SESSION), sum(total)));
	}

	private static Component line(String name, Stats session, Stats total) {
		return Component.literal("§f" + name + " §7bosses " + fmt(session == null ? 0 : session.bosses) + "/" + fmt(total == null ? 0 : total.bosses)
			+ ", profit " + TextUtil.formatCoinsShort(session == null ? 0 : session.profit()) + " / "
			+ TextUtil.formatCoinsShort(total == null ? 0 : total.profit()));
	}

	private static String fmt(int v) {
		return String.valueOf(v);
	}
}
