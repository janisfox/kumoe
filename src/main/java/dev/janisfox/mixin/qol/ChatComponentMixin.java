package dev.janisfox.mixin.qol;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.chatqol.ChatCompactor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;

/** Collapses repeated identical chat lines into one line with a counter. See {@link ChatCompactor}. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	/** Runs before the new message is stored: may remove the previous line and returns the text to add. */
	@ModifyVariable(method = "addMessage", at = @At("HEAD"), argsOnly = true)
	private Component kumoe$compactBefore(Component contents) {
		return ChatCompactor.before((ChatComponent) (Object) this, contents);
	}

	/** Remembers which message ended up on top, so the next identical line can replace it. */
	@Inject(method = "addMessage", at = @At("TAIL"))
	private void kumoe$compactAfter(CallbackInfo ci) {
		ChatCompactor.after((ChatComponent) (Object) this);
	}
}
