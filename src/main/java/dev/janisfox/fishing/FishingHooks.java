package dev.janisfox.fishing;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.client.Minecraft;

/**
 * Flags read by the fishing mixins ({@code FishingHookRendererMixin}, {@code FluidRendererMixin}). Plain volatile
 * fields because chunk meshing runs on worker threads. Visual only.
 */
public final class FishingHooks {
	private static volatile boolean hideOtherBobbers;
	private static volatile boolean lavaToWater;
	private static boolean lastLava;

	private FishingHooks() {}

	/** True if the bobber of another player should not be drawn. */
	public static boolean hideBobber(net.minecraft.world.entity.projectile.FishingHook hook) {
		return hideOtherBobbers && hook.getPlayerOwner() != Minecraft.getInstance().player;
	}

	/** True while lava is drawn as water (Crimson Isle only, feature on). */
	public static boolean lavaToWater() {
		return lavaToWater;
	}

	/** Called every client tick; rebuilds the chunk meshes when the lava flag flips. */
	static void tick(Minecraft mc) {
		hideOtherBobbers = FishingModule.HIDE_BOBBERS.isEnabled();
		boolean lava = FishingModule.LAVA_WATER.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE);
		lavaToWater = lava;
		if (lava != lastLava) {
			lastLava = lava;
			if (mc.level != null) mc.levelExtractor.allChanged();
		}
	}
}
