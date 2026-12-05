package dev.janisfox.skyblock;

/**
 * SkyBlock time, computed from the wall clock (no server data needed).
 *
 * <h3>Units</h3>
 * <ul>
 *   <li>SkyBlock year 1 starts at {@link #EPOCH_MS} ({@code 2019-06-11T18:35:00Z}).</li>
 *   <li>1 SkyBlock day = 20 real minutes ({@link #DAY_MS}); 1 SkyBlock hour = 50 real seconds.</li>
 *   <li>1 month = 31 days (620 real minutes); 1 year = 12 months = 372 days = 124 real hours.</li>
 *   <li>Months in order: Early Spring, Spring, Late Spring, Early Summer, Summer, Late Summer, Early Autumn,
 *       Autumn, Late Autumn, Early Winter, Winter, Late Winter (see {@link Month}).</li>
 * </ul>
 * The hour of day assumes the day starts at 0:00 exactly on a day boundary of the epoch; this has not been compared
 * with the in-game clock (the date itself is what events like Jacob's contests depend on).
 *
 * <p>All methods take or return epoch milliseconds (UTC, like {@link System#currentTimeMillis()}) so they are cheap and
 * allocation-light; the {@code now()} variants use the current time. {@link Event} describes a window that is either
 * running or the next one to come.
 *
 * <pre>{@code
 * SkyBlockCalendar.Date d = SkyBlockCalendar.now();                   // Late Winter 3rd, Year 529
 * SkyBlockCalendar.Event e = SkyBlockCalendar.jerrysWorkshop();       // active or next
 * long ms = e.millisUntilStart(System.currentTimeMillis());
 * long next = SkyBlockCalendar.nextStart(now, SkyBlockCalendar.Month.SPRING, 1); // custom recurring day
 * }</pre>
 */
public final class SkyBlockCalendar {
	/** Start of SkyBlock year 1. */
	public static final long EPOCH_MS = 1_560_275_700_000L;
	public static final long HOUR_MS = 50_000L;
	public static final long DAY_MS = 24 * HOUR_MS; // 1_200_000
	public static final int DAYS_PER_MONTH = 31;
	public static final int MONTHS_PER_YEAR = 12;
	public static final long MONTH_MS = DAYS_PER_MONTH * DAY_MS;
	public static final long YEAR_MS = MONTHS_PER_YEAR * MONTH_MS; // 446_400_000 (124 h)

	private static final long REAL_HOUR_MS = 3_600_000L;
	private static final long REAL_MINUTE_MS = 60_000L;

	private SkyBlockCalendar() {}

	/** The twelve SkyBlock months. */
	public enum Month {
		EARLY_SPRING("Early Spring"), SPRING("Spring"), LATE_SPRING("Late Spring"),
		EARLY_SUMMER("Early Summer"), SUMMER("Summer"), LATE_SUMMER("Late Summer"),
		EARLY_AUTUMN("Early Autumn"), AUTUMN("Autumn"), LATE_AUTUMN("Late Autumn"),
		EARLY_WINTER("Early Winter"), WINTER("Winter"), LATE_WINTER("Late Winter");

		public final String displayName;

		Month(String displayName) {
			this.displayName = displayName;
		}

		/** 1-12. */
		public int number() {
			return ordinal() + 1;
		}
	}

	/**
	 * A SkyBlock date and time.
	 *
	 * @param year   SkyBlock year, starting at 1
	 * @param month  month
	 * @param day    day of month, 1-31
	 * @param hour   0-23
	 * @param minute 0-59
	 */
	public record Date(int year, Month month, int day, int hour, int minute) {
		/** {@code "Late Winter 3rd"}. */
		public String dayString() {
			return month.displayName + " " + day + ordinalSuffix(day);
		}

		/** {@code "5:20am"}. */
		public String clock() {
			int h12 = hour % 12 == 0 ? 12 : hour % 12;
			return h12 + ":" + (minute < 10 ? "0" : "") + minute + (hour < 12 ? "am" : "pm");
		}

		/** Day of the year, 1-372. */
		public int dayOfYear() {
			return month.ordinal() * DAYS_PER_MONTH + day;
		}

		@Override
		public String toString() {
			return dayString() + ", Year " + year + " " + clock();
		}
	}

	/**
	 * A window of time. Instant events have {@code startMs == endMs}.
	 *
	 * @param name    display name
	 * @param startMs epoch ms the window opens
	 * @param endMs   epoch ms the window closes
	 */
	public record Event(String name, long startMs, long endMs) {
		public boolean active(long nowMs) {
			return nowMs >= startMs && nowMs < endMs;
		}

		/** Zero or negative once started. */
		public long millisUntilStart(long nowMs) {
			return startMs - nowMs;
		}

		public long millisUntilEnd(long nowMs) {
			return endMs - nowMs;
		}
	}

	// ---------------------------------------------------------------- conversion

	public static Date now() {
		return at(System.currentTimeMillis());
	}

	/** SkyBlock date of a real timestamp (works before the epoch only approximately; not meant for that). */
	public static Date at(long epochMs) {
		long since = Math.max(0, epochMs - EPOCH_MS);
		long totalDays = since / DAY_MS;
		long inDay = since % DAY_MS;
		int year = (int) (totalDays / (DAYS_PER_MONTH * MONTHS_PER_YEAR)) + 1;
		int dayOfYear = (int) (totalDays % (DAYS_PER_MONTH * MONTHS_PER_YEAR));
		Month month = Month.values()[dayOfYear / DAYS_PER_MONTH];
		int day = dayOfYear % DAYS_PER_MONTH + 1;
		int hour = (int) (inDay / HOUR_MS);
		int minute = (int) (inDay % HOUR_MS * 60 / HOUR_MS);
		return new Date(year, month, day, hour, minute);
	}

	/** Epoch ms at which the given day (0:00) begins. {@code year} starts at 1, {@code day} at 1. */
	public static long startOf(int year, Month month, int day) {
		return EPOCH_MS + (year - 1L) * YEAR_MS + month.ordinal() * MONTH_MS + (day - 1L) * DAY_MS;
	}

	/** The first time strictly after {@code nowMs} that the given day of the given month begins (yearly recurrence). */
	public static long nextStart(long nowMs, Month month, int day) {
		int year = at(nowMs).year();
		long start = startOf(year, month, day);
		return start > nowMs ? start : startOf(year + 1, month, day);
	}

	/**
	 * Yearly window from the start of {@code firstDay} to the end of {@code lastDay} of {@code month}: the one running
	 * at {@code nowMs}, otherwise the next one.
	 */
	public static Event yearlyWindow(String name, long nowMs, Month month, int firstDay, int lastDay) {
		int year = at(nowMs).year();
		long end = startOf(year, month, lastDay) + DAY_MS;
		if (nowMs >= end) year++;
		return new Event(name, startOf(year, month, firstDay), startOf(year, month, lastDay) + DAY_MS);
	}

	// ---------------------------------------------------------------- events

	/** Dark Auction: opens at :55 of every real hour (UTC) and lasts about 5 minutes. */
	public static Event darkAuction(long nowMs) {
		long start = nowMs - Math.floorMod(nowMs, REAL_HOUR_MS) + 55 * REAL_MINUTE_MS;
		if (nowMs >= start + 5 * REAL_MINUTE_MS) start += REAL_HOUR_MS;
		return new Event("Dark Auction", start, start + 5 * REAL_MINUTE_MS);
	}

	/** Jerry's Workshop is open for the whole of Late Winter. */
	public static Event jerrysWorkshop(long nowMs) {
		return yearlyWindow("Jerry's Workshop", nowMs, Month.LATE_WINTER, 1, DAYS_PER_MONTH);
	}

	/** Spooky Festival: the last three days of Late Autumn. */
	public static Event spookyFestival(long nowMs) {
		return yearlyWindow("Spooky Festival", nowMs, Month.LATE_AUTUMN, 29, DAYS_PER_MONTH);
	}

	/** Start of the next mayor term, assumed to be Early Spring 27th (same as the end of the current one). */
	public static Event mayorTermChange(long nowMs) {
		long t = nextStart(nowMs, Month.EARLY_SPRING, 27);
		return new Event("New mayor", t, t);
	}

	public static Event jerrysWorkshop() { return jerrysWorkshop(System.currentTimeMillis()); }
	public static Event spookyFestival() { return spookyFestival(System.currentTimeMillis()); }
	public static Event darkAuction() { return darkAuction(System.currentTimeMillis()); }
	public static Event mayorTermChange() { return mayorTermChange(System.currentTimeMillis()); }

	// ---------------------------------------------------------------- formatting

	/** {@code 1st, 2nd, 3rd, 4th ... 11th, 12th, 13th, 21st}. */
	public static String ordinalSuffix(int n) {
		if (n % 100 >= 11 && n % 100 <= 13) return "th";
		return switch (n % 10) {
			case 1 -> "st";
			case 2 -> "nd";
			case 3 -> "rd";
			default -> "th";
		};
	}
}
