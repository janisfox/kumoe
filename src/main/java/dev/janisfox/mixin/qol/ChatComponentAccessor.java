package dev.janisfox.mixin.qol;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

/** Exposes the chat line lists to {@code ChatCompactor} and {@code ChatCopy}. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("allMessages")
	List<GuiMessage> kumoe$allMessages();

	@Accessor("trimmedMessages")
	List<GuiMessage.Line> kumoe$trimmedMessages();

	@Accessor("chatScrollbarPos")
	int kumoe$scrollPos();
}
