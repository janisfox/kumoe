package dev.janisfox.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import dev.janisfox.Kumoe;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

/**
 * Regex hooks for incoming chat and action bar messages.
 *
 * <p>Chat patterns are matched against the <b>whole</b> message with formatting removed
 * ({@link Matcher#matches()}), so a player can't trigger a hook by quoting a system message
 * in their own chat line. Use {@code .*} explicitly for partial matches. Action bar patterns are
 * <b>searched</b> ({@link Matcher#find()}): the action bar holds health, mana and skill XP side by
 * side and players can't write to it; anchor with {@code ^...$} where the whole bar is meant.
 *
 * <pre>{@code
 * ChatHooks.onChat("^You caught a (.+)!$", m -> notify(m.group(1)));
 * ChatHooks.onActionBar("\\+(\\d+(?:\\.\\d+)?) (\\w+) \\(", m -> trackXp(m));
 * ChatHooks.hide("^Your Kill Combo has expired!.*");
 * }</pre>
 *
 * Handlers run on the client thread. Exceptions are logged and don't affect other handlers.
 *
 * <p>Every hook counts its hits for {@code /kumoe debug patterns}, and a pattern can be replaced at runtime from the
 * Kumoe data repo ({@link #setOverrides}) when Hypixel rewords a message, without a mod update.
 */
public final class ChatHooks {
	/** Returned by every registration; call {@link #remove()} to unregister. */
	public interface Hook {
		void remove();
	}

	/** Where a hook listens. */
	public enum Kind { CHAT, ACTION_BAR, HIDE }

	/** A registered hook, as {@code /kumoe debug patterns} reports it. */
	public static final class Handler {
		final Pattern original;
		volatile Pattern pattern;
		final Consumer<Matcher> action;
		final Kind kind;
		final String owner;
		int hits;

		Handler(Pattern original, Consumer<Matcher> action, Kind kind, String owner) {
			this.original = original;
			this.pattern = overridden(original);
			this.action = action;
			this.kind = kind;
			this.owner = owner;
		}

		public Kind kind() { return kind; }
		/** Simple name of the class that registered the hook. */
		public String owner() { return owner; }
		/** The regex as written in the code. */
		public String regex() { return original.pattern(); }
		/** True when the data repo replaced the regex. */
		public boolean isOverridden() { return pattern != original; }
		public int hits() { return hits; }

		boolean test(String text) {
			Matcher m = pattern.matcher(text);
			return kind == Kind.ACTION_BAR ? m.find() : m.matches();
		}
	}

	private static final List<Handler> CHAT = new CopyOnWriteArrayList<>();
	private static final List<Handler> ACTION_BAR = new CopyOnWriteArrayList<>();
	private static final List<Handler> HIDDEN = new CopyOnWriteArrayList<>();
	/** Original regex → replacement, from the data repo. */
	private static final Map<String, String> OVERRIDES = new ConcurrentHashMap<>();
	private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);
	private static boolean initialized;

	private ChatHooks() {}

	public static void init() {
		if (initialized) return;
		initialized = true;
		// Hypixel sends almost everything (including player chat) as system messages.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !isHidden(TextUtil.strip(message.getString())));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> dispatch(overlay ? ACTION_BAR : CHAT, message, overlay));
		// Hidden (by us or another mod) messages skip GAME, but hooks should still see them.
		ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> dispatch(overlay ? ACTION_BAR : CHAT, message, overlay));
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, type, time) -> dispatch(CHAT, message, false));
		LineCapture.init();
	}

	public static Hook onChat(String regex, Consumer<Matcher> action) {
		return add(CHAT, new Handler(Pattern.compile(regex), action, Kind.CHAT, caller()));
	}

	public static Hook onChat(Pattern pattern, Consumer<Matcher> action) {
		return add(CHAT, new Handler(pattern, action, Kind.CHAT, caller()));
	}

	public static Hook onActionBar(String regex, Consumer<Matcher> action) {
		return add(ACTION_BAR, new Handler(Pattern.compile(regex), action, Kind.ACTION_BAR, caller()));
	}

	public static Hook onActionBar(Pattern pattern, Consumer<Matcher> action) {
		return add(ACTION_BAR, new Handler(pattern, action, Kind.ACTION_BAR, caller()));
	}

	/** Hides chat lines (not action bar) that fully match {@code regex}. Hidden lines still reach {@link #onChat} hooks. */
	public static Hook hide(String regex) {
		return add(HIDDEN, new Handler(Pattern.compile(regex), m -> {}, Kind.HIDE, caller()));
	}

	public static Hook hide(Pattern pattern) {
		return add(HIDDEN, new Handler(pattern, m -> {}, Kind.HIDE, caller()));
	}

	/** Every registered hook, chat first, for the debug report. */
	public static List<Handler> handlers() {
		List<Handler> all = new ArrayList<>(CHAT);
		all.addAll(ACTION_BAR);
		all.addAll(HIDDEN);
		return all;
	}

	/** Resets the hit counters (the debug report counts from here). */
	public static void resetHits() {
		for (Handler h : handlers()) h.hits = 0;
	}

	/**
	 * Replaces patterns by their original regex. A replacement must compile and keep the original's capturing groups
	 * (the handler reads them by number), otherwise it's skipped with a log line. An empty map restores the originals.
	 *
	 * @return how many replacements were accepted
	 */
	public static int setOverrides(Map<String, String> overrides) {
		OVERRIDES.clear();
		int accepted = 0;
		for (Map.Entry<String, String> e : overrides.entrySet()) {
			String error = checkOverride(e.getKey(), e.getValue());
			if (error != null) {
				Kumoe.LOGGER.warn("Skipping pattern override for {}: {}", e.getKey(), error);
				continue;
			}
			OVERRIDES.put(e.getKey(), e.getValue());
			accepted++;
		}
		for (Handler h : handlers()) h.pattern = overridden(h.original);
		return accepted;
	}

	/** Why {@code replacement} can't stand in for {@code original}, or null if it can. */
	public static String checkOverride(String original, String replacement) {
		try {
			int want = Pattern.compile(original).matcher("").groupCount();
			int got = Pattern.compile(replacement).matcher("").groupCount();
			return want == got ? null : "has " + got + " groups, the code reads " + want;
		} catch (PatternSyntaxException ex) {
			return ex.getDescription();
		}
	}

	private static Pattern overridden(Pattern original) {
		String replacement = OVERRIDES.get(original.pattern());
		return replacement == null ? original : Pattern.compile(replacement, original.flags());
	}

	private static Hook add(List<Handler> list, Handler handler) {
		list.add(handler);
		return () -> list.remove(handler);
	}

	private static String caller() {
		return WALKER.walk(frames -> frames.map(StackWalker.StackFrame::getDeclaringClass)
			.filter(c -> c != ChatHooks.class)
			.findFirst()
			.map(Class::getSimpleName)
			.orElse("?"));
	}

	private static boolean isHidden(String text) {
		for (Handler h : HIDDEN) {
			if (h.test(text)) {
				h.hits++;
				return true;
			}
		}
		return false;
	}

	private static void dispatch(List<Handler> handlers, Component message, boolean actionBar) {
		String text = TextUtil.strip(message.getString());
		boolean any = false;
		for (Handler h : handlers) {
			Matcher m = h.pattern.matcher(text);
			if (!(actionBar ? m.find() : m.matches())) continue;
			any = true;
			h.hits++;
			try {
				h.action.accept(m);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Chat hook {} failed on \"{}\"", h.pattern.pattern(), text, e);
			}
		}
		LineCapture.onLine(actionBar ? LineCapture.Source.ACTION_BAR : LineCapture.Source.CHAT, text, any);
	}
}
