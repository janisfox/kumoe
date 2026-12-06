package dev.janisfox.farming;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Medal thresholds, farming fortune needed, personal bests and the end-of-contest summary for {@link ContestTracker}.
 *
 * <p><b>Brackets (ASSUMED, verify):</b> {@value #URL} is fetched and walked defensively: any object that has numeric
 * {@code bronze / silver / gold / platinum / diamond} fields counts as the brackets of the crop named by its parent key
 * or its own {@code crop} / {@code name} field. If the endpoint doesn't exist, no thresholds are shown.
 *
 * <p><b>Fortune needed:</b> {@code (threshold / (BPS * 1200 * baseDrop) - 1) * 100}, a rough estimate for a 20 minute
 * contest at the configured BPS; base drops per broken block are approximate.
 */
final class ContestMedals {
	private static final String URL = "https://api.elitebot.dev/contests/brackets";
	static final String[] MEDALS = {"bronze", "silver", "gold", "platinum", "diamond"};
	private static final String[] COLORS = {"§6", "§f", "§e", "§3", "§b"};
	private static final Map<Crops, Double> BASE_DROP = new EnumMap<>(Crops.class);
	static {
		BASE_DROP.put(Crops.WHEAT, 1.0);
		BASE_DROP.put(Crops.CARROT, 3.0);
		BASE_DROP.put(Crops.POTATO, 3.0);
		BASE_DROP.put(Crops.PUMPKIN, 1.0);
		BASE_DROP.put(Crops.MELON, 5.0);
		BASE_DROP.put(Crops.MUSHROOM, 1.0);
		BASE_DROP.put(Crops.COCOA, 3.0);
		BASE_DROP.put(Crops.CACTUS, 2.0);
		BASE_DROP.put(Crops.SUGAR_CANE, 2.0);
		BASE_DROP.put(Crops.NETHER_WART, 3.0);
	}

	/** Personal best score per crop name. */
	public static final class Data {
		public Map<String, Long> best = new HashMap<>();
	}

	private static final DataStore<Data> STORE = DataStore.of("contest_pb", Data.class, Data::new);
	private static volatile Map<Crops, long[]> brackets = Map.of();
	private static volatile long lastFetch;
	private static boolean fetching;

	private ContestMedals() {}

	static void maybeFetch(long now) {
		if (fetching || now - lastFetch < 30 * 60_000L) return;
		fetching = true;
		lastFetch = now;
		Http.getJson(URL, Duration.ofMinutes(30)).whenCompleteAsync((json, err) -> {
			fetching = false;
			if (err != null) {
				Kumoe.LOGGER.warn("Farming: contest brackets unavailable: {}", err.toString());
				return;
			}
			try {
				Map<Crops, long[]> out = new EnumMap<>(Crops.class);
				walk(json, null, out);
				if (!out.isEmpty()) brackets = out;
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Farming: unexpected brackets response: {}", e.toString());
			}
		}, Http.CLIENT_THREAD);
	}

	private static void walk(JsonElement el, Crops parent, Map<Crops, long[]> out) {
		if (el.isJsonArray()) {
			for (JsonElement c : el.getAsJsonArray()) walk(c, parent, out);
			return;
		}
		if (!el.isJsonObject()) return;
		JsonObject o = el.getAsJsonObject();
		long[] vals = new long[5];
		boolean any = false;
		for (int i = 0; i < 5; i++) {
			for (var e : o.entrySet()) {
				if (e.getKey().equalsIgnoreCase(MEDALS[i]) && e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber()) {
					vals[i] = e.getValue().getAsLong();
					any = true;
				}
			}
		}
		if (any) {
			Crops crop = parent;
			for (String k : new String[] {"crop", "name"}) {
				if (o.has(k) && o.get(k).isJsonPrimitive()) {
					Crops c = Crops.byName(o.get(k).getAsString());
					if (c != null) crop = c;
				}
			}
			if (crop != null) out.put(crop, vals);
			return;
		}
		for (var e : o.entrySet()) {
			Crops c = Crops.byName(e.getKey());
			walk(e.getValue(), c != null ? c : parent, out);
		}
	}

	/** HUD lines for the given contest crops; {@code collected} is -1 when unknown. */
	static List<Component> lines(List<Crops> crops, long collected, Crops farmed) {
		List<Component> out = new ArrayList<>();
		Map<Crops, long[]> b = brackets;
		for (Crops c : crops) {
			long[] t = b.get(c);
			if (t == null) continue;
			StringBuilder sb = new StringBuilder("§7").append(c.displayName).append(": ");
			for (int i = 0; i < 5; i++) if (t[i] > 0) sb.append(COLORS[i]).append(MEDALS[i].charAt(0) - 32).append(' ').append(TextUtil.formatCoinsShort(t[i])).append(' ');
			out.add(Component.literal(sb.toString().trim()));
			if (collected >= 0 && (farmed == null || farmed == c)) {
				for (int i = 0; i < 5; i++) {
					if (collected < t[i]) {
						out.add(Component.literal("§7Next: " + COLORS[i] + capitalize(MEDALS[i]) + " §7in §f" + TextUtil.formatCoinsShort(t[i] - collected)));
						break;
					}
				}
			}
			StringBuilder ff = new StringBuilder("§7FF needed: ");
			boolean any = false;
			for (int i = 0; i < 5; i++) {
				double need = fortuneNeeded(c, t[i]);
				if (need > 0) {
					ff.append(COLORS[i]).append(Math.round(need)).append(' ');
					any = true;
				}
			}
			if (any) out.add(Component.literal(ff.toString().trim()));
		}
		return out;
	}

	/** Estimated farming fortune needed to reach {@code threshold} in one contest, or -1 if unknown. */
	static double fortuneNeeded(Crops crop, long threshold) {
		Double base = BASE_DROP.get(crop);
		if (base == null || threshold <= 0) return -1;
		double blocks = FarmingConfig.ASSUMED_BPS.get() * 1200.0;
		return Math.max(0, (threshold / (blocks * base) - 1) * 100);
	}

	/** Called when a contest ends: saves the personal best and prints the summary. */
	static void finish(Crops crop, long collected, String medal) {
		if (crop == null || collected <= 0) return;
		long old = STORE.get().best.getOrDefault(crop.name(), 0L);
		if (collected > old) STORE.edit(d -> d.best.put(crop.name(), collected));
		if (!FarmingConfig.CONTEST_SUMMARY.isEnabled()) return;
		StringBuilder sb = new StringBuilder("§dContest summary §7- §f" + crop.displayName + "§7: §f" + String.format("%,d", collected));
		if (medal != null) sb.append(" §7(§f").append(capitalize(medal)).append("§7)");
		if (old > 0) {
			long diff = collected - old;
			sb.append(diff > 0 ? " §a+" + String.format("%,d", diff) + " new personal best" : " §7(best " + String.format("%,d", old) + ", " + String.format("%,d", diff) + ")");
		} else {
			sb.append(" §anew personal best");
		}
		Notify.chat(Component.literal(sb.toString()));
		long[] t = brackets.get(crop);
		if (t != null) {
			for (int i = 0; i < 5; i++) {
				if (collected < t[i]) {
					Notify.chat(Component.literal("§7Missed " + COLORS[i] + capitalize(MEDALS[i]) + " §7by §f" + String.format("%,d", t[i] - collected)
						+ (fortuneNeeded(crop, t[i]) > 0 ? " §7(about FF " + Math.round(fortuneNeeded(crop, t[i])) + ")" : "")));
					break;
				}
			}
		}
	}

	static String capitalize(String s) {
		return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
	}
}
