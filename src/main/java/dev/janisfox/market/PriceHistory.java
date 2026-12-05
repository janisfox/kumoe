package dev.janisfox.market;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.ui.widget.LineChart;

/**
 * Price history from Coflnet.
 *
 * <ul>
 *   <li>Auction house: {@code https://sky.coflnet.com/api/item/price/<TAG>/history/<range>}, an array of
 *       {@code {"min":..,"max":..,"avg":..,"volume":..,"time":"2024-01-01T12:00:00Z"}} (assumed).</li>
 *   <li>Bazaar: {@code https://sky.coflnet.com/api/bazaar/<TAG>/history/<range>}, an array of
 *       {@code {"timestamp":"..","buy":..,"sell":..,"buyVolume":..,"sellVolume":..,"maxBuy":..,"minBuy":..,...}} (assumed).</li>
 * </ul>
 *
 * Field names are looked up from candidate lists, so small renames don't break it; if nothing usable is found the
 * start of the response is logged.
 */
public final class PriceHistory {
	public enum Range {
		DAY("day", "Day"), WEEK("week", "Week"), MONTH("month", "Month");

		public final String path, label;

		Range(String path, String label) {
			this.path = path;
			this.label = label;
		}
	}

	private static final String BASE = "https://sky.coflnet.com/api/";
	private static final String[] TIME_FIELDS = {"timestamp", "time", "date", "timeStamp", "t"};

	private PriceHistory() {}

	public static String url(boolean bazaar, String tag, Range range) {
		String enc = java.net.URLEncoder.encode(tag, java.nio.charset.StandardCharsets.UTF_8);
		return bazaar
			? BASE + "bazaar/" + enc + "/history/" + range.path
			: BASE + "item/price/" + enc + "/history/" + range.path;
	}

	/** Coflnet item tag for a lowest BIN key: pets {@code TYPE;tier} become {@code PET_TYPE}. */
	public static String ahTag(String key) {
		int i = key.indexOf(';');
		return i < 0 ? key : "PET_" + key.substring(0, i);
	}

	/** Fetches and parses on the HTTP thread; the future completes with one or two series, or fails with a readable message. */
	public static CompletableFuture<List<LineChart.Series>> fetch(boolean bazaar, String tag, Range range) {
		String url = url(bazaar, tag, range);
		return Http.getJson(url, Duration.ofMinutes(5)).thenApply(json -> {
			List<LineChart.Series> out = parse(json, bazaar);
			if (out.isEmpty()) {
				String body = json.toString();
				Kumoe.LOGGER.warn("Unexpected price history shape from {}: {}", url, body.length() > 400 ? body.substring(0, 400) + "..." : body);
				throw new IllegalStateException("No usable data in the response");
			}
			return out;
		});
	}

	static List<LineChart.Series> parse(JsonElement json, boolean bazaar) {
		JsonArray arr = findArray(json);
		if (arr == null || arr.isEmpty()) return List.of();
		String[][] fields = bazaar
			? new String[][] {{"Buy price", "buy", "maxBuy", "buyPrice"}, {"Sell price", "sell", "maxSell", "sellPrice"}}
			: new String[][] {{"Average", "avg", "price", "mean"}, {"Lowest", "min", "lowest"}};
		int n = arr.size();
		double[] xs = new double[n];
		double[][] ys = new double[fields.length][n];
		boolean[][] ok = new boolean[fields.length][n];
		int count = 0;
		for (JsonElement el : arr) {
			if (!el.isJsonObject()) continue;
			JsonObject o = el.getAsJsonObject();
			double t = time(o);
			if (Double.isNaN(t)) continue;
			xs[count] = t;
			for (int f = 0; f < fields.length; f++) {
				for (int k = 1; k < fields[f].length; k++) {
					JsonElement v = o.get(fields[f][k]);
					if (v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
						double d = v.getAsDouble();
						if (d > 0) {
							ys[f][count] = d;
							ok[f][count] = true;
						}
						break;
					}
				}
			}
			count++;
		}
		List<LineChart.Series> out = new ArrayList<>();
		for (int f = 0; f < fields.length; f++) {
			double[] sx = new double[count], sy = new double[count];
			int m = 0;
			for (int i = 0; i < count; i++) {
				if (!ok[f][i]) continue;
				sx[m] = xs[i];
				sy[m++] = ys[f][i];
			}
			if (m < 2) continue;
			double[] fx = java.util.Arrays.copyOf(sx, m), fy = java.util.Arrays.copyOf(sy, m);
			sortByX(fx, fy);
			out.add(new LineChart.Series(fields[f][0], 0, fx, fy));
		}
		return out;
	}

	private static void sortByX(double[] xs, double[] ys) {
		boolean sorted = true;
		for (int i = 1; i < xs.length && sorted; i++) sorted = xs[i] >= xs[i - 1];
		if (sorted) return;
		Integer[] idx = new Integer[xs.length];
		for (int i = 0; i < idx.length; i++) idx[i] = i;
		java.util.Arrays.sort(idx, java.util.Comparator.comparingDouble(i -> xs[i]));
		double[] cx = xs.clone(), cy = ys.clone();
		for (int i = 0; i < idx.length; i++) {
			xs[i] = cx[idx[i]];
			ys[i] = cy[idx[i]];
		}
	}

	private static JsonArray findArray(JsonElement json) {
		if (json.isJsonArray()) return json.getAsJsonArray();
		if (json.isJsonObject()) {
			for (var e : json.getAsJsonObject().entrySet()) {
				if (e.getValue().isJsonArray()) return e.getValue().getAsJsonArray();
			}
		}
		return null;
	}

	/** Epoch milliseconds of an entry, NaN if no known time field parses. */
	private static double time(JsonObject o) {
		for (String f : TIME_FIELDS) {
			JsonElement v = o.get(f);
			if (v == null || !v.isJsonPrimitive()) continue;
			if (v.getAsJsonPrimitive().isNumber()) {
				double d = v.getAsDouble();
				return d < 1e11 ? d * 1000 : d; // seconds or milliseconds
			}
			String s = v.getAsString();
			try {
				return OffsetDateTime.parse(s).toInstant().toEpochMilli();
			} catch (RuntimeException ignored) {
				// try the next format
			}
			try {
				return LocalDateTime.parse(s).toInstant(ZoneOffset.UTC).toEpochMilli();
			} catch (RuntimeException ignored) {
				// try the next format
			}
			try {
				return Instant.parse(s).toEpochMilli();
			} catch (RuntimeException ignored) {
				// no luck
			}
		}
		return Double.NaN;
	}
}
