package dev.janisfox.mixin.core;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mojang.blaze3d.audio.SoundBuffer;

import dev.janisfox.sound.CustomSounds;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;

/** Serves the {@code .ogg} files of {@code config/kumoe/sounds/} to the sound engine. See {@link CustomSounds}. */
@Mixin(SoundBufferLibrary.class)
public abstract class SoundBufferLibraryMixin {
	@Inject(method = "getCompleteBuffer", at = @At("HEAD"), cancellable = true)
	private void kumoe$customSound(Identifier location, CallbackInfoReturnable<CompletableFuture<SoundBuffer>> cir) {
		CompletableFuture<SoundBuffer> custom = CustomSounds.buffer(location);
		if (custom != null) cir.setReturnValue(custom);
	}
}
