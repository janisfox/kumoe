package dev.janisfox.mixin.hud;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import dev.janisfox.hudwidgets.StatusBars;
import dev.janisfox.hudwidgets.VanillaHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;

/**
 * Action bar rewrite for the status bars and the translation of the movable vanilla parts (action bar, held item
 * name, hotbar).
 */
@Mixin(Hud.class)
public abstract class HudMixin {
	@ModifyVariable(method = "setOverlayMessage", at = @At("HEAD"), argsOnly = true)
	private Component kumoe$rewriteActionBar(Component message) {
		return StatusBars.rewrite(message);
	}

	@Inject(method = "extractOverlayMessage", at = @At("HEAD"))
	private void kumoe$actionBarStart(GuiGraphicsExtractor g, DeltaTracker deltaTracker, CallbackInfo ci) {
		VanillaHud.begin(VanillaHud.Part.ACTION_BAR, g);
	}

	@Inject(method = "extractOverlayMessage", at = @At("RETURN"))
	private void kumoe$actionBarEnd(GuiGraphicsExtractor g, DeltaTracker deltaTracker, CallbackInfo ci) {
		VanillaHud.end(VanillaHud.Part.ACTION_BAR, g);
	}

	@Inject(method = "extractSelectedItemName", at = @At("HEAD"))
	private void kumoe$itemNameStart(GuiGraphicsExtractor g, CallbackInfo ci) {
		VanillaHud.begin(VanillaHud.Part.ITEM_NAME, g);
	}

	@Inject(method = "extractSelectedItemName", at = @At("RETURN"))
	private void kumoe$itemNameEnd(GuiGraphicsExtractor g, CallbackInfo ci) {
		VanillaHud.end(VanillaHud.Part.ITEM_NAME, g);
	}

	@Inject(method = "extractItemHotbar", at = @At("HEAD"))
	private void kumoe$hotbarStart(GuiGraphicsExtractor g, DeltaTracker deltaTracker, CallbackInfo ci) {
		VanillaHud.begin(VanillaHud.Part.HOTBAR, g);
	}

	@Inject(method = "extractItemHotbar", at = @At("RETURN"))
	private void kumoe$hotbarEnd(GuiGraphicsExtractor g, DeltaTracker deltaTracker, CallbackInfo ci) {
		VanillaHud.end(VanillaHud.Part.HOTBAR, g);
	}
}
