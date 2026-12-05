package dev.janisfox.chatqol;

import java.util.List;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.mixin.qol.ChatComponentAccessor;
import dev.janisfox.util.TextUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.Component;

/**
 * Collapses consecutive identical chat lines into one line with a {@code (x3)} suffix. Driven by
 * {@code ChatComponentMixin}: {@link #before} runs when a message is about to be added (it removes the previous line
 * if the new one repeats it and returns the text to add), {@link #after} records which message is now on top.
 *
 * <p>Eligible lines: every non-blank line while "Compact repeated messages" is on, or lines caught by a chat filter
 * while the filter mode is {@link ChatFilters.Mode#COMPACT}.
 */
public final class ChatCompactor {
	public static final Feature COMPACT_ALL = Features.register(new Feature("chat.compact", Category.CHAT, "Compact repeated messages")
		.description("Identical consecutive chat lines collapse into one line with a counter, like \"message (x3)\"."));

	private static GuiMessage last;
	private static String lastBase;
	private static int lastCount;
	private static GuiMessage before;
	private static String pendingBase;
	private static int pendingCount;

	private ChatCompactor() {}

	private static boolean eligible(String text) {
		if (text.isBlank()) return false;
		if (COMPACT_ALL.isEnabled()) return true;
		return ChatFilters.MODE.get() == ChatFilters.Mode.COMPACT && ChatFilters.matches(text);
	}

	private static GuiMessage first(List<GuiMessage> all) {
		return all.isEmpty() ? null : all.getFirst();
	}

	/** Called before a message is added; returns the (possibly suffixed) contents to add. */
	public static Component before(ChatComponent chat, Component contents) {
		List<GuiMessage> all = ((ChatComponentAccessor) chat).kumoe$allMessages();
		pendingBase = null;
		pendingCount = 1;
		String text = TextUtil.strip(contents.getString());
		Component result = contents;
		if (eligible(text)) {
			pendingBase = text;
			if (last != null && last == first(all) && text.equals(lastBase)) {
				all.removeFirst();
				List<GuiMessage.Line> lines = ((ChatComponentAccessor) chat).kumoe$trimmedMessages();
				while (!lines.isEmpty() && lines.getFirst().parent() == last) lines.removeFirst();
				pendingCount = lastCount + 1;
				result = Component.empty().append(contents)
					.append(Component.literal(" (x" + pendingCount + ")").withStyle(ChatFormatting.GRAY));
			}
		}
		before = first(all);
		return result;
	}

	/** Called after the message was added (or dropped by another filter). */
	public static void after(ChatComponent chat) {
		GuiMessage top = first(((ChatComponentAccessor) chat).kumoe$allMessages());
		if (top != before) {
			last = top;
			lastBase = pendingBase;
			lastCount = pendingCount;
		}
	}
}
