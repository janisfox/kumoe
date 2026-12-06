package dev.janisfox.renderqol;

import dev.janisfox.item.Rarity;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.Glow;
import net.minecraft.world.entity.item.ItemEntity;

/** Dropped items glow in their rarity color. */
final class ItemGlow {
	private ItemGlow() {}

	static void init() {
		Glow.register(
			e -> RenderModule.ITEM_GLOW.isEnabled() && e instanceof ItemEntity item && SkyBlockItem.rarityOf(item.getItem()) != Rarity.UNKNOWN,
			e -> color(SkyBlockItem.rarityOf(((ItemEntity) e).getItem())));
	}

	/** Minecraft rarity colors (the {@code §} palette), not theme colors. */
	private static int color(Rarity r) {
		return switch (r) {
			case COMMON -> 0xFFFFFF;
			case UNCOMMON -> 0x55FF55;
			case RARE -> 0x5555FF;
			case EPIC -> 0xAA00AA;
			case LEGENDARY -> 0xFFAA00;
			case MYTHIC -> 0xFF55FF;
			case DIVINE -> 0x55FFFF;
			case SPECIAL, VERY_SPECIAL -> 0xFF5555;
			case ULTIMATE, ADMIN -> 0xAA0000;
			default -> 0xAAAAAA;
		};
	}
}
