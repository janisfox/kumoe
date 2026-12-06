package dev.janisfox.mixin.renderqol;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.renderqol.RenderHide;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

/** Drops particles the hide option filters out. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineMixin {
	@Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
	private void kumoe$hide(ParticleOptions options, double x, double y, double z, double xa, double ya, double za,
			CallbackInfoReturnable<Particle> cir) {
		if (RenderHide.hideParticle(x, y, z)) cir.setReturnValue(null);
	}

	@Inject(method = "add", at = @At("HEAD"), cancellable = true)
	private void kumoe$hideAdded(Particle particle, CallbackInfo ci) {
		if (RenderHide.hideAllParticles()) ci.cancel();
	}
}
