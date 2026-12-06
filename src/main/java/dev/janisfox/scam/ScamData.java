package dev.janisfox.scam;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.util.DataStore;

/** Persistent scam data: blacklist, whitelist and the review queue of flagged messages. */
public final class ScamData {
	/** One flagged message. Public mutable fields for Gson. */
	public static final class Flag {
		public int id;
		public String player = "";
		public String message = "";
		public int score;
		public List<String> reasons = new ArrayList<>();
		public long time;
		/** "" = unreviewed, "safe" or "scam". */
		public String verdict = "";
	}

	public static final class Data {
		public List<String> black = new ArrayList<>();
		public List<String> white = new ArrayList<>();
		public List<Flag> queue = new ArrayList<>();
		public int nextId = 1;
	}

	private static final int MAX_QUEUE = 200;
	private static DataStore<Data> store;

	private ScamData() {}

	static void init() {
		store = DataStore.of("scam", Data.class, Data::new);
	}

	private static Data data() {
		return store.get();
	}

	public static List<String> black() { return List.copyOf(data().black); }
	public static List<String> white() { return List.copyOf(data().white); }
	public static List<Flag> queue() { return List.copyOf(data().queue); }

	public static boolean isBlack(String player) { return has(data().black, player); }
	public static boolean isWhite(String player) { return has(data().white, player); }

	private static boolean has(List<String> list, String p) {
		for (String s : list) if (s.equalsIgnoreCase(p)) return true;
		return false;
	}

	/** Adds {@code player} to the blacklist (and removes them from the whitelist). */
	public static void blacklist(String player) {
		data().white.removeIf(s -> s.equalsIgnoreCase(player));
		if (!has(data().black, player)) data().black.add(player);
		store.markDirty();
	}

	public static void whitelist(String player) {
		data().black.removeIf(s -> s.equalsIgnoreCase(player));
		if (!has(data().white, player)) data().white.add(player);
		store.markDirty();
	}

	/** Removes {@code player} from both lists. @return whether they were listed */
	public static boolean unlist(String player) {
		boolean a = data().black.removeIf(s -> s.equalsIgnoreCase(player));
		boolean b = data().white.removeIf(s -> s.equalsIgnoreCase(player));
		store.markDirty();
		return a || b;
	}

	static Flag add(String player, String message, int score, List<String> reasons) {
		Flag f = new Flag();
		f.id = data().nextId++;
		f.player = player;
		f.message = message.length() > 240 ? message.substring(0, 240) : message;
		f.score = score;
		f.reasons = new ArrayList<>(reasons);
		f.time = System.currentTimeMillis();
		data().queue.add(f);
		while (data().queue.size() > MAX_QUEUE) data().queue.remove(0);
		store.markDirty();
		return f;
	}

	public static Flag flag(int id) {
		for (Flag f : data().queue) if (f.id == id) return f;
		return null;
	}

	public static void verdict(Flag f, String verdict) {
		f.verdict = verdict;
		store.markDirty();
	}

	public static void remove(Flag f) {
		data().queue.remove(f);
		store.markDirty();
	}

	public static void clearReviewed() {
		data().queue.removeIf(f -> !f.verdict.isEmpty());
		store.markDirty();
	}

	static String lower(String s) {
		return s.toLowerCase(Locale.ROOT);
	}
}
