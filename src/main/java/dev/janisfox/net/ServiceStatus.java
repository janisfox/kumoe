package dev.janisfox.net;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Remembers, per URL, whether the last request worked, so the UI can say "Hypixel API unreachable, prices 12m old"
 * instead of silently showing stale data. {@link Http} reports every request here; nothing else needs to.
 *
 * <p>URLs are grouped into services by host ({@code api.hypixel.net} becomes "Hypixel API"). A service is
 * {@linkplain Outage down} while the latest attempt of any of its URLs failed; it recovers as soon as that URL
 * succeeds again. A failure nobody retried for {@link #FORGET_AFTER} (a one-off profile lookup, say) is dropped.
 * Client errors (4xx other than 408 / 429) count as reachable: the server answered, the request was the problem.
 *
 * <p>Some services are {@linkplain #isOptional optional}: Kumoe falls back to other data without them, so their
 * outages are listed in {@link #outages()} (price status, bug reports) but not in {@link #anyDown()} (the banner).
 */
public final class ServiceStatus {
	/**
	 * A service whose latest request failed.
	 *
	 * @param service     display name, e.g. {@code "Hypixel API"}
	 * @param error       short reason, e.g. {@code "HTTP 503"} or {@code "timed out"}
	 * @param since       when it started failing (epoch ms)
	 * @param dataAge     age of the newest data still in use from it, or null if nothing was ever loaded
	 */
	public record Outage(String service, String error, long since, Duration dataAge) {}

	/** {@code failing} is whether the latest request for the URL failed. */
	private record State(long lastSuccess, long lastFailure, long failingSince, String error, boolean failing) {}

	private static final Map<String, String> NAMES = Map.of(
		"api.hypixel.net", "Hypixel API",
		"moulberry.codes", "Moulberry (auction averages)",
		"raw.githubusercontent.com", "GitHub",
		"api.github.com", "GitHub",
		"github.com", "GitHub",
		"codeload.github.com", "GitHub",
		"api.modrinth.com", "Modrinth",
		"sessionserver.mojang.com", "Mojang",
		"api.mojang.com", "Mojang");

	/** Hosts whose data has a fallback; Moulberry's auction averages fall back to lowest BIN. */
	private static final java.util.Set<String> OPTIONAL_HOSTS = java.util.Set.of("moulberry.codes");

	static final Duration FORGET_AFTER = Duration.ofMinutes(15);

	private static final Map<String, State> STATES = new ConcurrentHashMap<>();
	private static LongSupplier clock = System::currentTimeMillis;

	private ServiceStatus() {}

	/** Records a successful request for {@code url}. */
	public static void success(String url) {
		long now = clock.getAsLong();
		STATES.compute(url, (k, old) -> new State(now, old == null ? 0 : old.lastFailure, 0, null, false));
	}

	/** Records a failed request for {@code url}; {@code error} is the exception (unwrapped where possible). */
	public static void failure(String url, Throwable error) {
		if (unwrap(error) instanceof Http.HttpException h && h.status >= 400 && h.status < 500 && h.status != 408 && h.status != 429) {
			success(url);
			return;
		}
		long now = clock.getAsLong();
		String reason = describe(error);
		STATES.compute(url, (k, old) -> {
			long lastSuccess = old == null ? 0 : old.lastSuccess;
			long since = old != null && old.failing() ? old.failingSince : now;
			return new State(lastSuccess, now, since, reason, true);
		});
	}

	/** One entry per service that is currently failing, worst (longest down) first. */
	public static List<Outage> outages() {
		long now = clock.getAsLong();
		Map<String, Outage> byService = new LinkedHashMap<>();
		for (Map.Entry<String, State> e : STATES.entrySet()) {
			State s = e.getValue();
			if (!active(s, now)) continue;
			String service = serviceName(e.getKey());
			Duration age = s.lastSuccess == 0 ? null : Duration.ofMillis(now - s.lastSuccess);
			Outage outage = new Outage(service, s.error, s.failingSince, age);
			byService.merge(service, outage, ServiceStatus::worse);
		}
		List<Outage> out = new ArrayList<>(byService.values());
		out.sort(Comparator.comparingLong(Outage::since));
		return out;
	}

	/** Whether a service Kumoe has no fallback for is failing; optional ones are ignored. */
	public static boolean anyDown() {
		long now = clock.getAsLong();
		for (Map.Entry<String, State> e : STATES.entrySet()) {
			if (active(e.getValue(), now) && !OPTIONAL_HOSTS.contains(host(e.getKey()))) return true;
		}
		return false;
	}

	/** Whether {@code service} (a {@link #serviceName} result) is one Kumoe can do without. */
	public static boolean isOptional(String service) {
		for (String h : OPTIONAL_HOSTS) if (NAMES.getOrDefault(h, h).equals(service)) return true;
		return false;
	}

	private static boolean active(State s, long now) {
		return s.failing() && now - s.lastFailure < FORGET_AFTER.toMillis();
	}

	/** Multi-line summary for bug reports. */
	public static String summary() {
		List<Outage> list = outages();
		if (list.isEmpty()) return "all services reachable (" + STATES.size() + " URLs used)";
		StringBuilder sb = new StringBuilder();
		for (Outage o : list) {
			if (!sb.isEmpty()) sb.append('\n');
			sb.append(o.service()).append(": ").append(o.error())
				.append(", data age ").append(o.dataAge() == null ? "none" : o.dataAge().toMinutes() + "m");
		}
		return sb.toString();
	}

	/** Friendly service name for {@code url}'s host. */
	public static String serviceName(String url) {
		String host = host(url);
		return host == null ? url : NAMES.getOrDefault(host, host);
	}

	/** Lower-case host of {@code url}, or null if it has none. */
	private static String host(String url) {
		try {
			String host = URI.create(url).getHost();
			return host == null ? null : host.toLowerCase(Locale.ROOT);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Short human reason for a failed request. */
	static String describe(Throwable error) {
		Throwable t = unwrap(error);
		if (t == null) return "unknown error";
		if (t instanceof Http.HttpException h) return "HTTP " + h.status;
		if (t instanceof java.net.http.HttpTimeoutException) return "timed out";
		if (t instanceof java.net.ConnectException) return "connection refused or offline";
		if (t instanceof java.nio.channels.UnresolvedAddressException || t instanceof java.net.UnknownHostException) return "host not found (offline?)";
		if (t instanceof javax.net.ssl.SSLException) return "TLS error";
		if (t instanceof java.io.IOException) return t.getMessage() == null || t.getMessage().isBlank() ? "network error" : t.getMessage();
		String msg = t.getMessage();
		return t.getClass().getSimpleName() + (msg == null ? "" : ": " + msg);
	}

	private static Throwable unwrap(Throwable error) {
		Throwable t = error;
		while ((t instanceof java.util.concurrent.CompletionException || t instanceof java.util.concurrent.ExecutionException)
			&& t.getCause() != null) {
			t = t.getCause();
		}
		return t;
	}

	/** Keeps the outage that started first, with the oldest data age. */
	private static Outage worse(Outage a, Outage b) {
		Outage first = a.since() <= b.since() ? a : b;
		Duration age;
		if (a.dataAge() == null || b.dataAge() == null) age = null;
		else age = a.dataAge().compareTo(b.dataAge()) >= 0 ? a.dataAge() : b.dataAge();
		return new Outage(first.service(), first.error(), first.since(), age);
	}

	// ---------------------------------------------------------------- tests

	static void setClockForTests(LongSupplier c) {
		clock = c;
	}

	static void resetForTests() {
		STATES.clear();
		clock = System::currentTimeMillis;
	}
}
