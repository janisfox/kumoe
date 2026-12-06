package dev.janisfox.mixin.chatplus;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import dev.janisfox.chatplus.ChatPeek;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;

/** Draws the chat in its opened (fully visible) look while the peek key is held. See {@link ChatPeek}. */
@Mixin(Hud.class)
public abstract class HudChatPeekMixin {
	@ModifyArg(method = "extractChat", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/components/ChatComponent;extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V"),
		index = 5)
	private ChatComponent.DisplayMode kumoe$peek(ChatComponent.DisplayMode mode) {
		return ChatPeek.peeking() ? ChatComponent.DisplayMode.FOREGROUND : mode;
	}
}
