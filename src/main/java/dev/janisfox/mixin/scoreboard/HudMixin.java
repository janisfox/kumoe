package dev.janisfox.mixin.scoreboard;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.scoreboard.ScoreboardModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;

/** Hides the vanilla sidebar while the custom scoreboard replaces it. */
@Mixin(Hud.class)
public abstract class HudMixin {
	@Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
	private void kumoe$hideSidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
		if (ScoreboardModule.hidesVanilla()) ci.cancel();
	}
}
