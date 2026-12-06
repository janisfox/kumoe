package dev.janisfox.mixin.chatplus;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mojang.brigadier.suggestion.Suggestions;

import dev.janisfox.chatplus.ChatCompletions;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;

/** Replaces the suggestions of a few Hypixel commands (warp, gfs, ...) with Kumoe's own. See {@link ChatCompletions}. */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
	@Shadow
	@org.spongepowered.asm.mixin.Final
	private EditBox input;
	@Shadow
	private CompletableFuture<Suggestions> pendingSuggestions;
	@Shadow
	private boolean allowSuggestions;

	@Shadow
	public abstract void showSuggestions(boolean immediateNarration);

	@Inject(method = "updateCommandInfo", at = @At("TAIL"))
	private void kumoe$complete(CallbackInfo ci) {
		Suggestions custom = ChatCompletions.suggest(input.getValue(), input.getCursorPosition());
		if (custom == null) return;
		pendingSuggestions = CompletableFuture.completedFuture(custom);
		if (allowSuggestions) showSuggestions(false);
	}
}
