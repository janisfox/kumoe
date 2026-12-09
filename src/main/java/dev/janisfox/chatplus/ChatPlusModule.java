package dev.janisfox.chatplus;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.Component;

/**
 * Entry point of the Chat & commands (W14) workstream: chat rules, player formatting, coin shortening, price on drops,
 * marked players, translation, party commands, chat peek / history, tab completion and the {@code /kumoe calc},
 * {@code sendcoords} and {@code mark} commands. Incoming lines pass two hooks: {@code ALLOW_GAME} (rules that hide
 * or trigger alerts) and {@code MODIFY_GAME} (all text edits at once, so ranges never conflict). Mixins live in
 * {@code dev.janisfox.mixin.chatplus}.
 */
public final class ChatPlusModule implements Module {
	// Example: "You sold 1,234,567 coins worth..." / "Auction sold for 12,500,000 coins!"; numbers with at least two thousand separators.
	private static final Pattern COINS = Patterns.compile("chatplus.ChatPlusModule.COINS", "(?<![\\d,.])(\\d{1,3}(?:,\\d{3}){2,})(?![\\d,])( coins?)", Pattern.CASE_INSENSITIVE);

	public static final Feature SHORT_COINS = Features.register(new Feature("chat.short_coins", Category.CHAT, "Shorten coin numbers")
		.description("Shows 1,234,567 coins as 1.23M coins in server messages (not in player chat).")
		.defaultEnabled(false));

	@Override
	public void init() {
		ChatRules.init();
		ChatPeek.init();
		ChatCompletions.init();
		DropMessages.init();
		PlayerFormat.init();
		MarkedPlayers.init();
		Translation.init();
		PartyCommands.init();
		ChatCommands.init();

		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || ChatRules.check(message.getString()));
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : modify(message));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) Translation.onChat(message.getString());
		});
	}

	private static Component modify(Component message) {
		String text = message.getString();
		if (text.isBlank()) return message;
		List<ChatText.Edit> edits = new ArrayList<>(ChatRules.replacements(text));
		boolean player = PlayerFormat.PLAYER_LINE.matcher(text).matches();
		if (edits.isEmpty()) {
			PlayerFormat.edits(text, edits);
			if (!player) {
				DropMessages.edits(message, text, edits);
				if (SHORT_COINS.isEnabled()) shortCoins(text, edits);
			}
		}
		MarkedPlayers.edits(text, edits);
		if (edits.isEmpty()) return message;
		return ChatText.apply(message, edits);
	}

	private static void shortCoins(String text, List<ChatText.Edit> out) {
		Matcher m = COINS.matcher(text);
		while (m.find()) {
			double v = TextUtil.parseNumber(m.group(1));
			if (Double.isNaN(v)) continue;
			out.add(ChatText.Edit.replace(m.start(1), m.end(1), TextUtil.formatCoinsShort(v)));
		}
	}
}
