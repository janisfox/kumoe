package dev.janisfox.mixin.scoreboard;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.tablist.TabListModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

/** Swaps the vanilla tab list for the compact card layout. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void kumoe$compact(GuiGraphicsExtractor graphics, int screenWidth, Scoreboard scoreboard, Objective objective,
		CallbackInfo ci) {
		if (TabListModule.renderCompact(graphics, screenWidth)) ci.cancel();
	}
}
