package dev.janisfox.chat;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Profiler;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

/**
 * Regex hooks for incoming chat and action bar messages.
 *
 * <p>Patterns are matched against the <b>whole</b> message with formatting removed
 * ({@link Matcher#matches()}), so a player can't trigger a hook by quoting a system message
 * in their own chat line. Use {@code .*} explicitly for partial matches.
 *
 * <pre>{@code
 * ChatHooks.onChat("^You caught a (.+)!$", m -> notify(m.group(1)));
 * ChatHooks.onActionBar(".*\\+(\\d+(?:\\.\\d+)?) (\\w+) \\(.*", m -> trackXp(m));
 * ChatHooks.hide("^Your Kill Combo has expired!.*");
 * }</pre>
 *
 * Handlers run on the client thread. Exceptions are logged and don't affect other handlers.
 */
public final class ChatHooks {
	/** Returned by every registration; call {@link #remove()} to unregister. */
	public interface Hook {
		void remove();
	}

	/** {@code id} is the {@link Patterns} id of the pattern (null for inline regexes), used to pick up pattern updates. */
	private record Handler(Pattern pattern, String id, String source, Consumer<Matcher> action) {
		Handler(Pattern pattern, Consumer<Matcher> action) {
			this(pattern, Patterns.idOf(pattern), "chat hook " + (Patterns.idOf(pattern) != null ? Patterns.idOf(pattern) : pattern.pattern()), action);
		}

		Pattern current() {
			return id == null ? pattern : Patterns.current(id, pattern);
		}
	}

	private static final List<Handler> CHAT = new CopyOnWriteArrayList<>();
	private static final List<Handler> ACTION_BAR = new CopyOnWriteArrayList<>();
	private static final List<Pattern> HIDDEN = new CopyOnWriteArrayList<>();
	private static boolean initialized;

	private ChatHooks() {}

	public static void init() {
		if (initialized) return;
		initialized = true;
		// Hypixel sends almost everything (including player chat) as system messages.
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !isHidden(TextUtil.strip(message.getString())));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			String text = dispatch(overlay ? ACTION_BAR : CHAT, message);
			LineRecorder.record(overlay ? LineRecorder.Kind.ACTION_BAR : LineRecorder.Kind.CHAT, text);
		});
		// Hidden (by us or another mod) messages skip GAME, but hooks should still see them.
		ClientReceiveMessageEvents.GAME_CANCELED.register((message, overlay) -> {
			String text = dispatch(overlay ? ACTION_BAR : CHAT, message);
			LineRecorder.record(overlay ? LineRecorder.Kind.ACTION_BAR : LineRecorder.Kind.CHAT, text);
		});
		// Signed player chat: never recorded, it is other players' text.
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, type, time) -> dispatch(CHAT, message));
	}

	public static Hook onChat(String regex, Consumer<Matcher> action) {
		return onChat(Pattern.compile(regex), action);
	}

	public static Hook onChat(Pattern pattern, Consumer<Matcher> action) {
		return add(CHAT, new Handler(pattern, action));
	}

	public static Hook onActionBar(String regex, Consumer<Matcher> action) {
		return onActionBar(Pattern.compile(regex), action);
	}

	public static Hook onActionBar(Pattern pattern, Consumer<Matcher> action) {
		return add(ACTION_BAR, new Handler(pattern, action));
	}

	/** Hides chat lines (not action bar) that fully match {@code regex}. Hidden lines still reach {@link #onChat} hooks. */
	public static Hook hide(String regex) {
		return hide(Pattern.compile(regex));
	}

	public static Hook hide(Pattern pattern) {
		HIDDEN.add(pattern);
		return () -> HIDDEN.remove(pattern);
	}

	private static Hook add(List<Handler> list, Handler handler) {
		list.add(handler);
		return () -> list.remove(handler);
	}

	private static boolean isHidden(String text) {
		for (Pattern p : HIDDEN) if (p.matcher(text).matches()) return true;
		return false;
	}

	/** Runs every matching handler; returns the stripped text. */
	private static String dispatch(List<Handler> handlers, Component message) {
		long all = Profiler.start();
		String text = TextUtil.strip(message.getString());
		for (Handler h : handlers) {
			Matcher m = h.current().matcher(text);
			if (!m.matches()) continue;
			long t = Profiler.start();
			try {
				h.action.accept(m);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Chat hook {} failed on \"{}\"", h.id != null ? h.id : h.pattern.pattern(), text, e);
			}
			Profiler.end(h.source, t);
		}
		Profiler.end(handlers == ACTION_BAR ? "chat: match every action bar hook" : "chat: match every chat hook", all);
		return text;
	}
}
