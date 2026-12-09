package dev.janisfox.mixin.market;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import dev.janisfox.market.SignInput;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/**
 * Holds back the sign update packet while {@link SignInput} shows its own text box instead of the sign editor; the
 * box sends it later, with the typed text, by calling {@code removed()} again.
 */
@Mixin(AbstractSignEditScreen.class)
public abstract class SignEditScreenMixin {
	@Inject(method = "removed", at = @At("HEAD"), cancellable = true)
	private void kumoe$holdUpdate(CallbackInfo ci) {
		if (SignInput.isHeld((AbstractSignEditScreen) (Object) this)) ci.cancel();
	}
}
