package dev.janisfox.mixin.renderqol;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import dev.janisfox.renderqol.ItemCustomizer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemStack;

/** Layers the client-side item customizations over a stack's components. */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
	@Inject(method = "getComponents", at = @At("RETURN"), cancellable = true)
	private void kumoe$customize(CallbackInfoReturnable<DataComponentMap> cir) {
		if (!ItemCustomizer.active()) return;
		DataComponentMap base = cir.getReturnValue();
		DataComponentMap custom = ItemCustomizer.apply(base);
		if (custom != base) cir.setReturnValue(custom);
	}
}
