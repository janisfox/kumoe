package dev.janisfox.util;

import java.util.function.Consumer;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.context.CommandContext;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * The only way Kumoe features send chat messages or commands to the server. It enforces the rules of the mod: nothing
 * is sent without the player asking for it.
 *
 * <ul>
 *   <li>{@link #send} works only inside a <b>player trigger</b>: a key press, a click or a command the player ran.
 *       Triggers are opened by {@link #trigger}; the input paths of Kumoe (UI screens, container slot clicks,
 *       {@code KeybindSetting.onPress}, {@link #command}) do this for the handlers they call. At most
 *       <b>one message per trigger</b> goes out; further {@code send} calls in the same trigger are dropped.</li>
 *   <li>{@link #sendOptIn} is for messages without a trigger (party command replies, announcements). The setting must
 *       be a {@link BoolSetting} that defaults to off; the message is sent only while the player turned it on, and at
 *       most one per second.</li>
 *   <li>Everything else (no trigger, wrong setting, wrong thread, too long) is logged at debug level and dropped.</li>
 * </ul>
 *
 * <pre>{@code
 * // in a key handler registered with KeybindSetting.onPress (already a trigger)
 * CommandSender.send("/warp hub");
 *
 * // in your own click handler
 * CommandSender.trigger(() -> CommandSender.send("/pc Hello"));
 *
 * // untriggered, opt-in (SETTING = new BoolSetting(..., false))
 * CommandSender.sendOptIn("Inquisitor found!", ANNOUNCE);
 * }</pre>
 *
 * A text starting with {@code /} is sent as a command, anything else as a chat message. Client thread only.
 */
public final class CommandSender {
	private static final int MAX_LENGTH = 256;
	private static final long OPT_IN_GAP_MS = 1000;

	private static int depth;
	private static boolean sentInTrigger;
	private static long lastOptIn;

	private CommandSender() {}

	/**
	 * Runs {@code action} as one player trigger: {@link #send} is allowed inside, once. Nested calls join the outer
	 * trigger. Call this from the handler of a real key press, click or command, never from a timer or a chat hook.
	 */
	public static void trigger(Runnable action) {
		if (depth == 0) sentInTrigger = false;
		depth++;
		try {
			action.run();
		} finally {
			depth--;
		}
	}

	/** True while inside {@link #trigger} and nothing has been sent in it yet. */
	public static boolean canSend() {
		return depth > 0 && !sentInTrigger;
	}

	/**
	 * Wraps a client command so that its execution is a player trigger:
	 * {@code literal("x").executes(CommandSender.command(ctx -> { CommandSender.send("/pc hi"); return 1; }))}.
	 */
	public static <S> Command<S> command(Command<S> body) {
		return (CommandContext<S> ctx) -> {
			int[] result = new int[1];
			Throwable[] error = new Throwable[1];
			trigger(() -> {
				try {
					result[0] = body.run(ctx);
				} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
					error[0] = e;
				}
			});
			if (error[0] instanceof com.mojang.brigadier.exceptions.CommandSyntaxException e) throw e;
			return result[0];
		};
	}

	/** Same as {@link #trigger} for a handler that takes an argument. */
	public static <T> Consumer<T> triggered(Consumer<T> handler) {
		return t -> trigger(() -> handler.accept(t));
	}

	/**
	 * Sends {@code text} as chat (or as a command if it starts with {@code /}).
	 *
	 * @return true if it was sent; false if there is no player trigger, one message was already sent in this trigger,
	 *         or the text is empty or too long
	 */
	public static boolean send(String text) {
		if (depth == 0) {
			Kumoe.LOGGER.debug("Dropped message outside a player trigger: {}", text);
			return false;
		}
		if (sentInTrigger) {
			Kumoe.LOGGER.debug("Dropped second message in one trigger: {}", text);
			return false;
		}
		if (!dispatch(text)) return false;
		sentInTrigger = true;
		return true;
	}

	/**
	 * Sends {@code text} without a player trigger, only while {@code setting} is on. The setting must default to off
	 * (otherwise this logs and drops the message). At most one such message per second.
	 *
	 * @return true if it was sent
	 */
	public static boolean sendOptIn(String text, BoolSetting setting) {
		if (setting == null || setting.defaultValue()) {
			Kumoe.LOGGER.warn("sendOptIn needs a setting that defaults to off, dropped: {}", text);
			return false;
		}
		if (!setting.get()) return false;
		long now = System.currentTimeMillis();
		if (now - lastOptIn < OPT_IN_GAP_MS) {
			Kumoe.LOGGER.debug("Dropped opt-in message (rate limit): {}", text);
			return false;
		}
		if (!dispatch(text)) return false;
		lastOptIn = now;
		return true;
	}

	private static boolean dispatch(String text) {
		Minecraft mc = Minecraft.getInstance();
		if (!mc.isSameThread()) {
			Kumoe.LOGGER.debug("Dropped message from a non-client thread: {}", text);
			return false;
		}
		ClientPacketListener conn = mc.getConnection();
		if (conn == null || text == null) return false;
		String t = text.strip();
		if (t.isEmpty() || t.length() > MAX_LENGTH) return false;
		if (t.startsWith("/")) {
			if (t.length() == 1) return false;
			conn.sendCommand(t.substring(1));
		} else {
			conn.sendChat(t);
		}
		return true;
	}
}
