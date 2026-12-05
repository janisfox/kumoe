package dev.janisfox.mixin.core;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;

/** Exposes the protected layout fields of container screens to {@code ContainerHooks}. */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
	@Accessor("hoveredSlot")
	Slot kumoe$hoveredSlot();

	@Accessor("leftPos")
	int kumoe$leftPos();

	@Accessor("topPos")
	int kumoe$topPos();

	@Accessor("imageWidth")
	int kumoe$imageWidth();

	@Accessor("imageHeight")
	int kumoe$imageHeight();
}
