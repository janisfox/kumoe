package dev.janisfox.mixin.chatplus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import dev.janisfox.chatplus.ChatPeek;
import net.minecraft.client.gui.components.ChatComponent;

/** Raises the vanilla limit of 100 remembered chat lines and messages. See {@link ChatPeek}. */
@Mixin(ChatComponent.class)
public abstract class ChatHistoryMixin {
	@ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100))
	private int kumoe$historyLimit(int vanilla) {
		return ChatPeek.historyLimit();
	}
}
