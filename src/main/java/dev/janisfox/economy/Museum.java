package dev.janisfox.economy;

import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletionException;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.price.Prices;
import dev.janisfox.price.Recipes;
import dev.janisfox.profile.ProfileApi;
import dev.janisfox.profile.ProfileModule;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.storage.StorageCache;

/**
 * Inputs of {@code /kumoe museum}: what can be donated ({@link MuseumData} from the Hypixel items resource) and what
 * you donated, from the Hypixel museum endpoint when an API key is set, plus the museum menus Kumoe has seen in game.
 * Everything on the client thread; loads run in the background and bump {@link #version()}.
 */
public final class Museum {
	/** Result for the screen. {@code source} says where the donations came from. */
	public record Result(List<MuseumData.Missing> missing, int covered, int total, String source) {}

	private static Map<String, MuseumData.Donation> donations = Map.of();
	private static Set<String> apiKeys = Set.of();
	private static String apiProfile = "";
	private static String error;
	private static boolean loading;
	private static int version;

	private Museum() {}

	public static int version() { return version; }
	public static boolean loading() { return loading; }
	public static String error() { return error; }
	public static boolean ready() { return !donations.isEmpty(); }

	/** Loads the items resource and, with an API key, your museum. */
	public static void load() {
		if (loading) return;
		loading = true;
		error = null;
		Http.getJson(Prices.ITEMS_URL, Duration.ofHours(6)).thenApply(json -> MuseumData.parse(json.getAsJsonObject()))
			.whenCompleteAsync((parsed, e) -> {
				if (e != null) error = "Could not load the item list: " + cause(e).getMessage();
				else donations = parsed;
				version++;
				loadApi();
			}, Http.CLIENT_THREAD);
	}

	private static void loadApi() {
		String key = ProfileModule.API_KEY.get();
		if (key == null || key.isBlank() || !ProfileState.known()) {
			loading = false;
			version++;
			return;
		}
		String wanted = ProfileState.name();
		ProfileApi.load(null).thenCompose(result -> {
			for (ProfileApi.Entry entry : result.profiles()) {
				if (!entry.name().equalsIgnoreCase(wanted)) continue;
				String undashed = result.uuid().toString().replace("-", "");
				return ProfileApi.fetch("skyblock/museum?profile=" + entry.id()).thenApply(root -> {
					Set<String> keys = new HashSet<>();
					JsonObject member = obj(obj(root, "members"), undashed);
					JsonObject items = obj(member, "items");
					if (items != null) keys.addAll(items.keySet());
					return keys;
				});
			}
			throw new ProfileApi.ProfileException("The Hypixel API has no profile called " + wanted + " for you yet.");
		}).whenCompleteAsync((keys, e) -> {
			loading = false;
			if (e != null) {
				Throwable c = cause(e);
				error = c instanceof ProfileApi.ProfileException ? c.getMessage() : "Could not load your museum.";
				if (!(c instanceof ProfileApi.ProfileException)) Kumoe.LOGGER.warn("Museum load failed", c);
			} else {
				apiKeys = keys;
				apiProfile = wanted;
			}
			version++;
		}, Http.CLIENT_THREAD);
	}

	public static Result compute() {
		Set<String> keys = apiProfile.equalsIgnoreCase(ProfileState.name()) ? apiKeys : Set.of();
		Set<String> seen = seenItems();
		Set<String> covered = MuseumData.covered(donations, keys, seen);
		List<MuseumData.Missing> missing = MuseumData.missing(donations, covered, Museum::price);
		int coveredCount = 0;
		for (String k : donations.keySet()) if (covered.contains(k)) coveredCount++;
		String source = !keys.isEmpty() ? "Hypixel API" + (seen.isEmpty() ? "" : " and museum menus")
			: !seen.isEmpty() ? "museum menus seen in game" : "nothing yet";
		return new Result(missing, coveredCount, donations.size(), source);
	}

	/** Item ids in the remembered museum menus. */
	private static Set<String> seenItems() {
		Set<String> ids = new HashSet<>();
		for (Map.Entry<String, StorageCache.Snapshot> e : StorageCache.menus().entrySet()) {
			if (!e.getKey().startsWith("museum")) continue;
			for (StorageCache.Entry item : e.getValue().items) if (!item.id.isEmpty()) ids.add(item.id);
		}
		return ids;
	}

	static double price(String id) {
		Double buy = Recipes.buyPrice(id);
		if (buy != null && buy > 0) return buy;
		Double craft = Recipes.craftCost(id);
		return craft == null ? 0 : craft;
	}

	private static Throwable cause(Throwable e) {
		return e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
	}

	private static JsonObject obj(JsonObject o, String key) {
		if (o == null) return null;
		JsonElement e = o.get(key);
		return e instanceof JsonObject j ? j : null;
	}
}
