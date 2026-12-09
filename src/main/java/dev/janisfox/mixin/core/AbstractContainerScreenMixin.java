package dev.janisfox.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.screen.ContainerHooks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Core hooks on container screens: per-slot overlay and click/drop cancellation. See {@link ContainerHooks}. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	/** Before a slot's item is drawn (slot backgrounds); the pose is already translated to the container origin. */
	@Inject(method = "extractSlot", at = @At("HEAD"))
	private void kumoe$slotBackground(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ContainerHooks.hasSlotBackgrounds()) {
			ContainerHooks.fireSlotBackground((AbstractContainerScreen<?>) (Object) this, slot, graphics);
		}
	}

	/** After a slot's item and decorations are drawn; the pose is already translated to the container origin. */
	@Inject(method = "extractSlot", at = @At("TAIL"))
	private void kumoe$slotOverlay(GuiGraphicsExtractor graphics, Slot slot, int mouseX, int mouseY, CallbackInfo ci) {
		if (ContainerHooks.hasSlotOverlays()) {
			ContainerHooks.fireSlotOverlay((AbstractContainerScreen<?>) (Object) this, slot, graphics);
		}
	}

	/** Every slot interaction (click, shift-click, swap, Q-throw, ...) goes through here before the packet is sent. */
	// Descriptor pinned: newer versions add a private slotClicked(Slot, int, MouseButtonEvent, ContainerInput) that calls this one.
	@Inject(method = "slotClicked(Lnet/minecraft/world/inventory/Slot;IILnet/minecraft/world/inventory/ContainerInput;)V",
		at = @At("HEAD"), cancellable = true)
	private void kumoe$slotClicked(Slot slot, int slotId, int buttonNum, ContainerInput input, CallbackInfo ci) {
		boolean clicks = ContainerHooks.hasClickHooks();
		boolean drops = ContainerHooks.hasDropHooks();
		if (!clicks && !drops) return;
		AbstractContainerScreen<?> self = (AbstractContainerScreen<?>) (Object) this;

		if (clicks && ContainerHooks.fireSlotClick(self, slot, buttonNum, input)) {
			ci.cancel();
			return;
		}
		if (!drops) return;
		ItemStack dropped = ItemStack.EMPTY;
		boolean all = false;
		if (input == ContainerInput.THROW && slot != null) {
			dropped = slot.getItem();
			all = buttonNum == 1; // Ctrl+Q
		} else if (input == ContainerInput.PICKUP && slot == null && slotId == -999) {
			dropped = self.getMenu().getCarried(); // clicked outside the window while carrying a stack
			all = buttonNum == 0;
		}
		if (ContainerHooks.fireDrop(dropped, all)) ci.cancel();
	}
}
