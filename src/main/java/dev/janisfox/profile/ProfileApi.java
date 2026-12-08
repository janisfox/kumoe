package dev.janisfox.profile;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.janisfox.net.Http;
import dev.janisfox.net.RateLimiter;

/**
 * Mojang name lookup and Hypixel {@code skyblock/profiles}. The API key is sent only as the {@code API-Key} header to
 * {@code api.hypixel.net} and never logged. Hypixel requests use their own client because {@link Http} has no header
 * support; they share the same rate limiting pattern (60 per minute).
 */
public final class ProfileApi {
	private ProfileApi() {}

	public static final String HYPIXEL_HOST = "api.hypixel.net";

	/** Error with a message meant to be shown to the player. */
	public static final class ProfileException extends RuntimeException {
		public ProfileException(String message) {
			super(message);
		}
	}

	/** One SkyBlock profile of the player; {@code profile} is the whole profile object (all members). */
	public record Entry(String id, String name, boolean selected, JsonObject member, double bank, JsonObject profile) {}

	public record Result(String name, UUID uuid, List<Entry> profiles) {}

	private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
	private static final RateLimiter LIMITER = new RateLimiter(60, Duration.ofMinutes(1));
	private record Cached(long time, String body) {}
	private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();

	/** Resolves {@code name} and loads their profiles. {@code name} null/empty means yourself. */
	public static CompletableFuture<Result> load(String name) {
		String key = ProfileModule.API_KEY.get();
		if (key == null || key.isBlank()) {
			return CompletableFuture.failedFuture(new ProfileException(
				"No Hypixel API key set. Get one at developer.hypixel.net and paste it in Kumoe settings > Profile."));
		}
		var user = net.minecraft.client.Minecraft.getInstance().getUser();
		boolean self = name == null || name.isBlank() || name.equalsIgnoreCase(user.getName());
		CompletableFuture<UUID[]> uuid = self
			? CompletableFuture.completedFuture(new UUID[] {user.getProfileId()})
			: lookup(name).thenApply(u -> new UUID[] {u});
		String shown = self ? user.getName() : name;
		return uuid.thenCompose(u -> profiles(u[0], key).thenApply(p -> new Result(shown, u[0], p)));
	}

	private static CompletableFuture<UUID> lookup(String name) {
		String url = "https://api.mojang.com/users/profiles/minecraft/" + URLEncoder.encode(name, StandardCharsets.UTF_8);
		return Http.getJson(url, Duration.ofMinutes(30)).handle((json, e) -> {
			if (e != null) {
				Throwable c = e instanceof CompletionException && e.getCause() != null ? e.getCause() : e;
				if (c instanceof Http.HttpException h && (h.status == 404 || h.status == 204 || h.status == 400)) {
					throw new ProfileException("Player '" + name + "' was not found.");
				}
				throw new ProfileException("Could not look up '" + name + "' (Mojang API unavailable).");
			}
			if (!json.isJsonObject() || !json.getAsJsonObject().has("id")) throw new ProfileException("Player '" + name + "' was not found.");
			String id = json.getAsJsonObject().get("id").getAsString();
			return UUID.fromString(id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
		});
	}

	private static CompletableFuture<List<Entry>> profiles(UUID uuid, String key) {
		String undashed = uuid.toString().replace("-", "");
		String url = "https://" + HYPIXEL_HOST + "/v2/skyblock/profiles?uuid=" + undashed;
		Cached cached = CACHE.get(undashed);
		if (cached != null && System.currentTimeMillis() - cached.time < 120_000) {
			return CompletableFuture.completedFuture(parse(cached.body, undashed));
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create(url))
			.timeout(Duration.ofSeconds(20))
			.header("API-Key", key)
			.header("Accept", "application/json")
			.header("User-Agent", "Kumoe")
			.GET().build();
		long wait = LIMITER.reserve();
		return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS))
			.thenCompose(x -> CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
			.handle((resp, e) -> {
				if (e != null) throw new ProfileException("Could not reach the Hypixel API.");
				int status = resp.statusCode();
				if (status == 429) {
					long retry = resp.headers().firstValueAsLong("Retry-After").orElse(60);
					LIMITER.blockUntil(System.currentTimeMillis() + retry * 1000);
					throw new ProfileException("Hypixel API rate limit reached. Try again in " + retry + "s.");
				}
				if (status == 403) throw new ProfileException("Hypixel rejected your API key (invalid or expired). Check Kumoe settings > Profile.");
				if (status == 400) throw new ProfileException("Hypixel rejected the request (bad player UUID).");
				if (status < 200 || status >= 300) throw new ProfileException("Hypixel API error (HTTP " + status + ").");
				CACHE.put(undashed, new Cached(System.currentTimeMillis(), resp.body()));
				return parse(resp.body(), undashed);
			});
	}

	private static final Map<String, Cached> EXTRA = new ConcurrentHashMap<>();

	/**
	 * Authenticated GET of another Hypixel endpoint (e.g. {@code skyblock/garden?profile=<id>}), cached for five
	 * minutes. Completes with the root object or fails with a {@link ProfileException}.
	 */
	public static CompletableFuture<JsonObject> fetch(String path) {
		String key = ProfileModule.API_KEY.get();
		if (key == null || key.isBlank()) return CompletableFuture.failedFuture(new ProfileException("No Hypixel API key set."));
		Cached cached = EXTRA.get(path);
		if (cached != null && System.currentTimeMillis() - cached.time < 300_000) {
			return CompletableFuture.completedFuture(JsonParser.parseString(cached.body).getAsJsonObject());
		}
		HttpRequest request = HttpRequest.newBuilder(URI.create("https://" + HYPIXEL_HOST + "/v2/" + path))
			.timeout(Duration.ofSeconds(20))
			.header("API-Key", key)
			.header("Accept", "application/json")
			.header("User-Agent", "Kumoe")
			.GET().build();
		long wait = LIMITER.reserve();
		return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS))
			.thenCompose(x -> CLIENT.sendAsync(request, HttpResponse.BodyHandlers.ofString()))
			.handle((resp, e) -> {
				if (e != null) throw new ProfileException("Could not reach the Hypixel API.");
				int status = resp.statusCode();
				if (status == 429) {
					long retry = resp.headers().firstValueAsLong("Retry-After").orElse(60);
					LIMITER.blockUntil(System.currentTimeMillis() + retry * 1000);
					throw new ProfileException("Hypixel API rate limit reached. Try again in " + retry + "s.");
				}
				if (status == 403) throw new ProfileException("Hypixel rejected your API key.");
				if (status < 200 || status >= 300) throw new ProfileException("Hypixel API error (HTTP " + status + ").");
				try {
					JsonObject root = JsonParser.parseString(resp.body()).getAsJsonObject();
					if (root.has("success") && !root.get("success").getAsBoolean()) {
						throw new ProfileException("Hypixel API: " + str(root, "cause"));
					}
					EXTRA.put(path, new Cached(System.currentTimeMillis(), resp.body()));
					return root;
				} catch (IllegalStateException | com.google.gson.JsonParseException ex) {
					throw new ProfileException("Unexpected answer from the Hypixel API.");
				}
			});
	}

	private static List<Entry> parse(String body, String undashed) {
		JsonObject root;
		try {
			root = JsonParser.parseString(body).getAsJsonObject();
		} catch (RuntimeException e) {
			throw new ProfileException("Unexpected answer from the Hypixel API.");
		}
		if (root.has("success") && !root.get("success").getAsBoolean()) {
			String cause = root.has("cause") ? root.get("cause").getAsString() : "unknown error";
			throw new ProfileException("Hypixel API: " + cause);
		}
		JsonElement arr = root.get("profiles");
		List<Entry> out = new ArrayList<>();
		if (arr != null && arr.isJsonArray()) {
			for (JsonElement el : (JsonArray) arr) {
				JsonObject p = el.getAsJsonObject();
				JsonObject members = obj(p, "members");
				JsonObject member = members == null ? null : obj(members, undashed);
				if (member == null) continue;
				double bank = 0;
				JsonObject banking = obj(p, "banking");
				if (banking != null && banking.has("balance")) bank = banking.get("balance").getAsDouble();
				out.add(new Entry(str(p, "profile_id"), str(p, "cute_name"), p.has("selected") && p.get("selected").getAsBoolean(), member, bank, p));
			}
		}
		if (out.isEmpty()) throw new ProfileException("This player has no SkyBlock profiles.");
		out.sort((a, b) -> Boolean.compare(b.selected, a.selected));
		return out;
	}

	static JsonObject obj(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
	}

	static String str(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
	}

	static double num(JsonObject o, String key) {
		JsonElement e = o == null ? null : o.get(key);
		return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : 0;
	}
}
