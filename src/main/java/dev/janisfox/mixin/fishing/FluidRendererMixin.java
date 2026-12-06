package dev.janisfox.mixin.fishing;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.fishing.FishingHooks;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/**
 * Draws lava as water on the Crimson Isle (client side only, collisions and damage are untouched). The fluid state
 * handed to the mesher is swapped, and lava neighbours count as the same fluid so no inner faces appear.
 */
@Mixin(FluidRenderer.class)
public abstract class FluidRendererMixin {
	@ModifyVariable(method = "tesselate", at = @At("HEAD"), argsOnly = true)
	private FluidState kumoe$lavaAsWater(FluidState state) {
		if (FishingHooks.lavaToWater() && state.getType().isSame(Fluids.LAVA)) return Fluids.WATER.defaultFluidState();
		return state;
	}

	@Inject(method = "isNeighborSameFluid", at = @At("HEAD"), cancellable = true)
	private static void kumoe$lavaNeighbour(FluidState self, FluidState neighbor, CallbackInfoReturnable<Boolean> cir) {
		if (FishingHooks.lavaToWater() && self.getType().isSame(Fluids.WATER) && neighbor.getType().isSame(Fluids.LAVA)) {
			cir.setReturnValue(true);
		}
	}
}
