package dev.janisfox.mixin.inventory;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.inventory.SlotDecor;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Rarity background and slot text on the hotbar slots. */
@Mixin(Hud.class)
public abstract class HudMixin {
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void kumoe$hotbarBackground(GuiGraphicsExtractor g, int x, int y, DeltaTracker tracker, Player player, ItemStack stack, int seed, CallbackInfo ci) {
		SlotDecor.hotbarBackground(g, x, y, stack);
	}

	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void kumoe$hotbarText(GuiGraphicsExtractor g, int x, int y, DeltaTracker tracker, Player player, ItemStack stack, int seed, CallbackInfo ci) {
		SlotDecor.hotbarText(g, x, y, stack);
	}
}
