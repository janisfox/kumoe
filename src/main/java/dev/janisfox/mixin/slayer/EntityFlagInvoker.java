package dev.janisfox.mixin.slayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Entity;

/** Reads the server-sent shared flags, e.g. glowing (6) without the client-side glow rules applied. */
@Mixin(Entity.class)
public interface EntityFlagInvoker {
	@Invoker("getSharedFlag")
	boolean kumoe$sharedFlag(int flag);
}
