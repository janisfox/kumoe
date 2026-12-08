package dev.janisfox.diana;

import java.util.Set;

import dev.janisfox.hudwidgets.MayorInfo;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Small shared helpers of the Diana package. Client thread only. */
final class Diana {
	/** SkyBlock ids of the spades that find burrows. */
	private static final Set<String> SPADES = Set.of("ANCESTRAL_SPADE", "ARCHAIC_SPADE", "DEIFIC_SPADE");

	private Diana() {}

	static boolean inHub() {
		return SkyBlock.isOn(Island.HUB);
	}

	/** A spade in the hand or a dug burrow keeps the Diana HUDs up this long, even if the mayor is unknown. */
	private static final long RECENT_MS = 10 * 60_000L;
	private static long lastActivity;

	/**
	 * True while the Diana event runs and the player is in the hub: the mayor or minister has the Mythological
	 * Ritual perk, or the player held a spade / dug a burrow in the last few minutes (covers a failed election fetch).
	 * The Diana HUDs use this so they stay hidden outside the event.
	 */
	static boolean eventActive() {
		if (!inHub()) return false;
		long now = System.currentTimeMillis();
		if (holdingSpade()) lastActivity = now;
		if (now - lastActivity < RECENT_MS) return true;
		MayorInfo.ensureLoaded();
		return MayorInfo.loaded() && MayorInfo.hasPerk("Mythological Ritual");
	}

	/** Called when a burrow was dug. */
	static void markActive() {
		lastActivity = System.currentTimeMillis();
	}

	static boolean holdingSpade() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && SPADES.contains(SkyBlockItem.idOf(mc.player.getMainHandItem()));
	}

	/** True if a burrow can sit on {@code block}: a loaded grass block with air above it. */
	static boolean canHoldBurrow(Level level, BlockPos block) {
		if (!level.isLoaded(block)) return false;
		return level.getBlockState(block).is(Blocks.GRASS_BLOCK) && level.getBlockState(block.above()).isAir();
	}

	static double distSq(BlockPos a, double x, double y, double z) {
		double dx = a.getX() + 0.5 - x, dy = a.getY() + 0.5 - y, dz = a.getZ() + 0.5 - z;
		return dx * dx + dy * dy + dz * dz;
	}
}
