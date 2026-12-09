package dev.janisfox.mixin.market;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.world.level.block.entity.SignBlockEntity;

/** Exposes the sign editor's text to the search autocomplete and the text box that replaces it. */
@Mixin(AbstractSignEditScreen.class)
public interface SignEditScreenAccessor {
	@Accessor("messages")
	String[] kumoe$messages();

	@Accessor("line")
	int kumoe$line();

	@Accessor("sign")
	SignBlockEntity kumoe$sign();

	@Accessor("signField")
	TextFieldHelper kumoe$signField();
}
