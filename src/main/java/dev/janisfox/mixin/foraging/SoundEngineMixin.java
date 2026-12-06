package dev.janisfox.mixin.foraging;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.foraging.ForagingHooks;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;

/** Drops phantom sounds on Galatea when the player asked for it. Only affects what the player hears. */
@Mixin(SoundEngine.class)
public abstract class SoundEngineMixin {
	@Inject(method = "play", at = @At("HEAD"), cancellable = true)
	private void kumoe$mute(SoundInstance instance, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		if (ForagingHooks.mutePhantoms() && instance.getIdentifier().getPath().startsWith("entity.phantom")) {
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}
}
