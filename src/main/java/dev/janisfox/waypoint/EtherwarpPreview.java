package dev.janisfox.waypoint;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shows where an etherwarp would land. While sneaking with an etherwarp item (the {@code ethermerge} attribute, or an
 * Etherwarp Conduit) the view ray is cast to the item's range; the block it hits is outlined, and the outline uses the
 * "invalid" color when there is no hit in range or the two blocks above it are not free. Purely visual: it never
 * touches the camera, the player or the item.
 */
final class EtherwarpPreview {
	private EtherwarpPreview() {}

	static void init() {
		WorldRender.onRender(EtherwarpPreview::render);
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!WaypointSettings.ETHERWARP.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		Level level = mc.level;
		if (player == null || level == null || !player.isShiftKeyDown()) return;
		double range = rangeOf(player.getMainHandItem());
		if (range <= 0) return;

		Vec3 from = player.getEyePosition();
		Vec3 to = from.add(player.getLookAngle().scale(range));
		BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		if (hit.getType() == HitResult.Type.MISS) return;
		BlockPos pos = hit.getBlockPos();
		boolean valid = free(level, pos.above()) && free(level, pos.above(2));
		int color = valid ? WaypointSettings.ETHER_VALID.argb() : WaypointSettings.ETHER_INVALID.argb();
		ctx.box(new AABB(pos), (color & 0xFFFFFF) | 0x30000000, color | 0xFF000000, WaypointSettings.LINE_WIDTH.get().floatValue(), true);
	}

	private static boolean free(Level level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Etherwarp range of the held item in blocks, 0 when it cannot etherwarp. */
	private static double rangeOf(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		CompoundTag tag = SkyBlockItem.attributes(stack);
		if (tag == null) return 0;
		boolean ether = tag.getIntOr("ethermerge", 0) > 0 || "ETHERWARP_CONDUIT".equals(tag.getStringOr("id", ""));
		if (!ether) return 0;
		return WaypointSettings.ETHER_RANGE.get() + tag.getIntOr("tuned_transmission", 0);
	}
}
