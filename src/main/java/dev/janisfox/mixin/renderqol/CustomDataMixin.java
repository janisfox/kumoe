package dev.janisfox.mixin.renderqol;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import dev.janisfox.renderqol.ItemUuid;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;

/** Caches the SkyBlock item UUID on each {@code CustomData}, so the item customizer can look items up cheaply. */
@Mixin(CustomData.class)
public abstract class CustomDataMixin implements ItemUuid {
	@Shadow @Final private CompoundTag tag;
	@Unique private String kumoe$uuid;

	@Override
	public String kumoe$uuid() {
		String uuid = kumoe$uuid;
		if (uuid == null) {
			uuid = tag.getCompound("ExtraAttributes").orElse(tag).getStringOr("uuid", "");
			kumoe$uuid = uuid;
		}
		return uuid;
	}
}
