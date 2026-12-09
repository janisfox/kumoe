package dev.janisfox.mixin.slayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;

/** Text of a text display entity (name tags that are not armor stands). */
@Mixin(Display.TextDisplay.class)
public interface TextDisplayInvoker {
	@Invoker("getText")
	Component kumoe$text();
}
