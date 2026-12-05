package dev.janisfox.mixin.farming;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.farming.CropTracker;
import dev.janisfox.farming.Crops;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Reports crop blocks turning into air to {@link CropTracker} (blocks per second). */
@Mixin(ClientLevel.class)
public abstract class ClientLevelMixin {
	@Inject(method = "setServerVerifiedBlockState", at = @At("HEAD"))
	private void kumoe$cropBroken(BlockPos pos, BlockState state, int flags, CallbackInfo ci) {
		if (!state.isAir()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		BlockState old = ((ClientLevel) (Object) this).getBlockState(pos);
		Crops crop = Crops.ofBlock(old.getBlock());
		if (crop != null) CropTracker.onCropBroken(crop, mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5));
	}
}
