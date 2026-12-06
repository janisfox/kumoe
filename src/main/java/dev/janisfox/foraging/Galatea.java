package dev.janisfox.foraging;

import dev.janisfox.render.Glow;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.world.entity.monster.Shulker;

/**
 * Galatea helpers: phantom sounds muted on the island and shulkers outlined in a color of the player's choice.
 * Not implemented: Moonglade beacon color and Starlyn sisters profit (no reliable data source known).
 */
final class Galatea {
	private Galatea() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc ->
			ForagingHooks.setMutePhantoms(ForagingModule.MUTE_PHANTOMS.isEnabled() && SkyBlock.isOn(Island.GALATEA)));
		Glow.register(e -> e instanceof Shulker && ForagingModule.SHULKERS.isEnabled() && SkyBlock.isOn(Island.GALATEA),
			() -> ForagingModule.SHULKER_COLOR.argb());
	}
}
