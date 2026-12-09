package dev.janisfox.net;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import dev.janisfox.Kumoe;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Async HTTP GET with an in-memory cache, request de-duplication and per-host rate limiting.
 *
 * <pre>{@code
 * Http.getJson("https://api.hypixel.net/v2/skyblock/bazaar", Duration.ofMinutes(1))
 *     .thenAcceptAsync(json -> update(json), Http.CLIENT_THREAD)
 *     .exceptionally(e -> { Kumoe.LOGGER.warn("Bazaar fetch failed", e); return null; });
 * }</pre>
 *
 * <ul>
 *   <li>A cached body younger than {@code maxAge} is returned without a request.</li>
 *   <li>Concurrent requests for the same URL share one network call.</li>
 *   <li>If a request fails and an older cached body exists, that stale body is returned instead.</li>
 *   <li>Requests per host are spread out by a {@link RateLimiter} (default {@value #DEFAULT_PER_MINUTE}/min,
 *       override with {@link #limit}). A 429 pauses that host for its {@code Retry-After}.</li>
 *   <li>Every request's outcome goes to {@link ServiceStatus}, which drives the offline banner, so a stale
 *       fallback is never silent.</li>
 * </ul>
 *
 * Futures complete on HTTP worker threads; hop to {@link #CLIENT_THREAD} before touching game state.
 */
public final class Http {
	public static final int DEFAULT_PER_MINUTE = 60;
	/** Executor that runs tasks on the Minecraft client thread. */
	public static final java.util.concurrent.Executor CLIENT_THREAD = r -> Minecraft.getInstance().execute(r);

	private static final Duration TIMEOUT = Duration.ofSeconds(15);
	private static final String USER_AGENT = "Kumoe/" + FabricLoader.getInstance().getModContainer(Kumoe.MOD_ID)
		.map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("dev");

	private static final HttpClient CLIENT = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NORMAL)
		.build();

	private record Cached(String body, long fetchedAt) {}

	private static final Map<String, Cached> CACHE = new ConcurrentHashMap<>();
	private static final Map<String, CompletableFuture<String>> IN_FLIGHT = new ConcurrentHashMap<>();
	private static final Map<String, RateLimiter> LIMITERS = new ConcurrentHashMap<>();

	private Http() {}

	/** Sets the rate limit for {@code host}, e.g. {@code limit("api.hypixel.net", 120, Duration.ofMinutes(1))}. */
	public static void limit(String host, int requests, Duration window) {
		LIMITERS.put(host.toLowerCase(Locale.ROOT), new RateLimiter(requests, window));
	}

	/** GETs {@code url} as a string, using the cache if it's younger than {@code maxAge}. */
	public static CompletableFuture<String> get(String url, Duration maxAge) {
		Cached cached = CACHE.get(url);
		if (cached != null && System.currentTimeMillis() - cached.fetchedAt < maxAge.toMillis()) {
			return CompletableFuture.completedFuture(cached.body);
		}

		CompletableFuture<String> future = new CompletableFuture<>();
		CompletableFuture<String> existing = IN_FLIGHT.putIfAbsent(url, future);
		if (existing != null) return existing;

		fetch(url, HttpResponse.BodyHandlers.ofString(), "application/json").whenComplete((body, error) -> {
			IN_FLIGHT.remove(url, future);
			if (error == null) {
				CACHE.put(url, new Cached(body, System.currentTimeMillis()));
				future.complete(body);
				return;
			}
			Cached stale = CACHE.get(url);
			if (stale != null) {
				Kumoe.LOGGER.warn("GET {} failed, using cached copy: {}", url, error.toString());
				future.complete(stale.body);
			} else {
				future.completeExceptionally(error);
			}
		});
		return future;
	}

	public static CompletableFuture<JsonElement> getJson(String url, Duration maxAge) {
		return get(url, maxAge).thenApply(JsonParser::parseString);
	}

	/** How long ago {@code url} was last fetched successfully, or null if never. */
	public static Duration age(String url) {
		Cached cached = CACHE.get(url);
		return cached == null ? null : Duration.ofMillis(System.currentTimeMillis() - cached.fetchedAt);
	}

	public static void invalidate(String url) {
		CACHE.remove(url);
	}

	/**
	 * Downloads {@code url} to {@code target} (not cached, same rate limiting). The file is written
	 * to a temporary sibling first and moved into place on success, so a failed download never
	 * leaves a half-written {@code target}.
	 */
	public static CompletableFuture<Path> download(String url, Path target) {
		Path temp = target.resolveSibling(target.getFileName() + ".part");
		try {
			Files.createDirectories(target.toAbsolutePath().getParent());
		} catch (IOException e) {
			return CompletableFuture.failedFuture(e);
		}
		return fetch(url, HttpResponse.BodyHandlers.ofFile(temp), "*/*").thenApply(file -> {
			try {
				return Files.move(file, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException e) {
				throw new UncheckedIOException(e);
			}
		}).whenComplete((p, e) -> {
			if (e != null) {
				try {
					Files.deleteIfExists(temp);
				} catch (IOException ignored) {}
			}
		});
	}

	private static <T> CompletableFuture<T> fetch(String url, HttpResponse.BodyHandler<T> handler, String accept) {
		URI uri;
		try {
			uri = URI.create(url);
		} catch (IllegalArgumentException e) {
			return CompletableFuture.failedFuture(e);
		}
		String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
		RateLimiter limiter = LIMITERS.computeIfAbsent(host, h -> new RateLimiter(DEFAULT_PER_MINUTE, Duration.ofMinutes(1)));
		long wait = limiter.reserve();

		HttpRequest request = HttpRequest.newBuilder(uri)
			.timeout(TIMEOUT)
			.header("User-Agent", USER_AGENT)
			.header("Accept", accept)
			.GET()
			.build();

		return CompletableFuture.supplyAsync(() -> null, CompletableFuture.delayedExecutor(wait, TimeUnit.MILLISECONDS))
			.thenCompose(ignored -> CLIENT.sendAsync(request, handler))
			.thenApply(response -> {
				int status = response.statusCode();
				if (status == 429) {
					long retry = response.headers().firstValueAsLong("Retry-After").orElse(60);
					limiter.blockUntil(System.currentTimeMillis() + retry * 1000);
				}
				if (status < 200 || status >= 300) throw new HttpException(url, status);
				return response.body();
			})
			.whenComplete((body, error) -> {
				if (error == null) ServiceStatus.success(url);
				else ServiceStatus.failure(url, error);
			});
	}

	public static final class HttpException extends RuntimeException {
		public final int status;

		public HttpException(String url, int status) {
			super("HTTP " + status + " for " + url);
			this.status = status;
		}
	}
}
