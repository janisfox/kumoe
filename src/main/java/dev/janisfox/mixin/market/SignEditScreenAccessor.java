package dev.janisfox.mixin.market;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;

/** Exposes the typed text of the sign editor to the search autocomplete. */
@Mixin(AbstractSignEditScreen.class)
public interface SignEditScreenAccessor {
	@Accessor("messages")
	String[] kumoe$messages();

	@Accessor("line")
	int kumoe$line();

	@Accessor("signField")
	TextFieldHelper kumoe$signField();
}
