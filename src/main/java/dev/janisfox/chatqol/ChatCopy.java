package dev.janisfox.chatqol;

import java.util.List;

import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.mixin.qol.ChatComponentAccessor;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

/**
 * Copies the plain text of the chat message under the mouse to the clipboard when the chat screen is open.
 * Called from {@code ChatScreenMixin}. The line under the mouse is found by mirroring the layout maths of
 * {@code ChatComponent.extractRenderState} (bottom line at {@code (guiHeight - 40) / scale}, one entry per line).
 */
public final class ChatCopy {
	public enum Trigger implements Named {
		CTRL_CLICK("Ctrl + left click"), RIGHT_CLICK("Right click");

		private final String label;

		Trigger(String label) { this.label = label; }

		@Override
		public String displayName() { return label; }
	}

	public static final Feature COPY = Features.register(new Feature("chat.copy", Category.CHAT, "Copy chat message on click")
		.description("Click a chat line (with the chat open) to copy its plain text to the clipboard."));

	public static final EnumSetting<Trigger> TRIGGER = Settings.register(
		new EnumSetting<>("chat.copy.trigger", Category.CHAT, "Copy trigger", Trigger.class, Trigger.CTRL_CLICK)
			.description("Which click copies the message.").parent(COPY));

	private ChatCopy() {}

	/** @return true if the click copied a line (and must not be handled further). */
	public static boolean onClick(MouseButtonEvent event) {
		if (!COPY.isEnabled()) return false;
		boolean triggered = switch (TRIGGER.get()) {
			case CTRL_CLICK -> event.button() == 0 && event.hasControlDown();
			case RIGHT_CLICK -> event.button() == 1;
		};
		if (!triggered) return false;
		GuiMessage message = messageAt(event.x(), event.y());
		if (message == null) return false;
		String text = TextUtil.strip(message.content().getString());
		Minecraft.getInstance().keyboardHandler.setClipboard(text);
		Notify.toast("Copied", text.length() > 60 ? text.substring(0, 57) + "..." : text);
		return true;
	}

	private static GuiMessage messageAt(double mx, double my) {
		Minecraft mc = Minecraft.getInstance();
		ChatComponent chat = mc.gui.hud.getChat();
		ChatComponentAccessor acc = (ChatComponentAccessor) chat;
		List<GuiMessage.Line> lines = acc.kumoe$trimmedMessages();
		double scale = mc.options.chatScale().get();
		int maxWidth = (int) Math.ceil(ChatComponent.getWidth(mc.options.chatWidth().get()) / scale);
		int chatBottom = (int) Math.floor((mc.getWindow().getGuiScaledHeight() - 40) / scale);
		int entryHeight = (int) (9 * (mc.options.chatLineSpacing().get() + 1.0));
		double sx = mx / scale - 4, sy = my / scale;
		if (sx < -4 || sx > maxWidth + 8 || sy > chatBottom) return null;
		int index = (int) Math.floor((chatBottom - sy) / entryHeight);
		if (index < 0 || index >= chat.getLinesPerPage()) return null;
		index += acc.kumoe$scrollPos();
		return index < lines.size() ? lines.get(index).parent() : null;
	}
}
