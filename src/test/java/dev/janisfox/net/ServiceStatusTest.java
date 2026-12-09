package dev.janisfox.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ServiceStatusTest {
	private static final String BAZAAR = "https://api.hypixel.net/v2/skyblock/bazaar";
	private static final String ITEMS = "https://api.hypixel.net/v2/resources/skyblock/items";
	private static final String AVG = "https://moulberry.codes/auction_averages/3day.json";

	private long now;

	@BeforeEach
	void setUp() {
		ServiceStatus.resetForTests();
		now = 1_000_000_000L;
		ServiceStatus.setClockForTests(() -> now);
	}

	@AfterEach
	void tearDown() {
		ServiceStatus.resetForTests();
	}

	@Test
	void nothingDownByDefault() {
		ServiceStatus.success(BAZAAR);
		assertFalse(ServiceStatus.anyDown());
		assertTrue(ServiceStatus.outages().isEmpty());
	}

	@Test
	void failureAfterSuccessReportsDataAge() {
		ServiceStatus.success(BAZAAR);
		now += Duration.ofMinutes(12).toMillis();
		ServiceStatus.failure(BAZAAR, new CompletionException(new HttpTimeoutException("request timed out")));

		List<ServiceStatus.Outage> out = ServiceStatus.outages();
		assertEquals(1, out.size());
		assertEquals("Hypixel API", out.getFirst().service());
		assertEquals("timed out", out.getFirst().error());
		assertEquals(Duration.ofMinutes(12), out.getFirst().dataAge());
	}

	@Test
	void failureWithoutDataHasNoAge() {
		ServiceStatus.failure(AVG, new ConnectException());
		ServiceStatus.Outage o = ServiceStatus.outages().getFirst();
		assertEquals("Moulberry (auction averages)", o.service());
		assertEquals("connection refused or offline", o.error());
		assertNull(o.dataAge());
	}

	@Test
	void recoversOnNextSuccess() {
		ServiceStatus.failure(BAZAAR, new Http.HttpException(BAZAAR, 503));
		assertTrue(ServiceStatus.anyDown());
		now += 1000;
		ServiceStatus.success(BAZAAR);
		assertFalse(ServiceStatus.anyDown());
	}

	@Test
	void keepsStartOfOutageAcrossRepeatedFailures() {
		ServiceStatus.failure(BAZAAR, new Http.HttpException(BAZAAR, 503));
		long start = now;
		now += 60_000;
		ServiceStatus.failure(BAZAAR, new Http.HttpException(BAZAAR, 502));
		ServiceStatus.Outage o = ServiceStatus.outages().getFirst();
		assertEquals(start, o.since());
		assertEquals("HTTP 502", o.error());
	}

	@Test
	void groupsUrlsOfOneHostIntoOneService() {
		ServiceStatus.success(BAZAAR);
		ServiceStatus.success(ITEMS);
		now += Duration.ofMinutes(5).toMillis();
		ServiceStatus.failure(BAZAAR, new ConnectException());
		ServiceStatus.failure(ITEMS, new ConnectException());
		assertEquals(1, ServiceStatus.outages().size());
	}

	@Test
	void clientErrorsCountAsReachable() {
		ServiceStatus.failure(BAZAAR, new CompletionException(new Http.HttpException(BAZAAR, 403)));
		assertFalse(ServiceStatus.anyDown());
		ServiceStatus.failure(BAZAAR, new Http.HttpException(BAZAAR, 429));
		assertTrue(ServiceStatus.anyDown());
	}

	@Test
	void forgetsFailuresNobodyRetried() {
		ServiceStatus.failure("https://api.hypixel.net/v2/player?uuid=x", new ConnectException());
		assertTrue(ServiceStatus.anyDown());
		now += ServiceStatus.FORGET_AFTER.toMillis() + 1;
		assertFalse(ServiceStatus.anyDown());
	}

	@Test
	void unknownHostsUseTheHostName() {
		assertEquals("sky.coflnet.com", ServiceStatus.serviceName("https://sky.coflnet.com/api/prices/neu"));
		assertEquals("not a url", ServiceStatus.serviceName("not a url"));
	}

	@Test
	void optionalServicesDoNotRaiseTheBanner() {
		ServiceStatus.failure("https://moulberry.codes/auction_averages/3day.json", new Http.HttpException("x", 525));
		assertFalse(ServiceStatus.anyDown());
		assertEquals(1, ServiceStatus.outages().size());
		assertTrue(ServiceStatus.isOptional(ServiceStatus.outages().getFirst().service()));
		ServiceStatus.failure(BAZAAR, new ConnectException());
		assertTrue(ServiceStatus.anyDown());
	}
}
