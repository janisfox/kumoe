package dev.janisfox.mixin.qol;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.qol.TooltipTweaks;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;

/** Scaled and scrollable tooltips. See {@link TooltipTweaks}. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
	@Inject(method = "tooltip", at = @At("HEAD"), cancellable = true)
	private void kumoe$tooltip(Font font, List<ClientTooltipComponent> lines, int xo, int yo, ClientTooltipPositioner positioner,
			Identifier style, boolean titleGap, CallbackInfo ci) {
		if (TooltipTweaks.render((GuiGraphicsExtractor) (Object) this, font, lines, xo, yo, positioner, style, titleGap)) ci.cancel();
	}
}
