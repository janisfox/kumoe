package dev.janisfox.chatplus;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;

/** Chat peek (hold a key to show the chat while it is closed) and a longer chat history. Used by mixins in {@code mixin.chatplus}. */
public final class ChatPeek {
	public static final Feature PEEK = Features.register(new Feature("chat.peek", Category.CHAT, "Chat peek")
		.description("Hold the peek key to show the whole chat without opening it. The key is unbound by default (see Keybinds)."));
	public static final KeybindSetting PEEK_KEY = Settings.register(new KeybindSetting("chat_peek", "Peek at chat", InputConstants.UNKNOWN.getValue())
		.description("Hold to show the chat while it is closed."));

	public static final Feature HISTORY = Features.register(new Feature("chat.history", Category.CHAT, "Longer chat history")
		.description("Keep more chat lines than the vanilla 100 so you can scroll back further."));
	public static final IntSetting HISTORY_LINES = Settings.register(new IntSetting("chat.history.lines", Category.CHAT, "History lines", 1000, 100, 5000)
		.step(100)
		.description("Number of lines (and messages) to remember.")
		.parent(HISTORY));

	private ChatPeek() {}

	/** Loads the class so its features and settings register at startup. */
	static void init() {}

	/** True while the peek key is held and the feature is on. Cheap enough for every frame. */
	public static boolean peeking() {
		return PEEK.isEnabled() && PEEK_KEY.isBound() && PEEK_KEY.mapping().isDown();
	}

	/** Maximum number of remembered chat lines. */
	public static int historyLimit() {
		return HISTORY.isEnabled() ? HISTORY_LINES.get() : 100;
	}
}
