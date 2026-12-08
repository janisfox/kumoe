package dev.janisfox.mixin.recipes;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.recipes.RecipesModule;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;

/** Hides the vanilla effect list beside the inventory while the item viewer uses that space. */
@Mixin(EffectsInInventory.class)
public abstract class EffectsInInventoryMixin {
	@Shadow @Final private AbstractContainerScreen<?> screen;

	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void kumoe$hideUnderItemViewer(GuiGraphicsExtractor graphics, int mouseX, int mouseY, CallbackInfo ci) {
		if (RecipesModule.itemViewerShown(screen)) ci.cancel();
	}
}
