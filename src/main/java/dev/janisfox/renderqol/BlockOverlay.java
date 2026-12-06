package dev.janisfox.renderqol;

import dev.janisfox.render.WorldRender;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Tints and outlines the block under the crosshair. */
final class BlockOverlay {
	private BlockOverlay() {}

	static void init() {
		WorldRender.onRender(ctx -> {
			if (!RenderModule.BLOCK_OVERLAY.isEnabled()) return;
			Minecraft mc = Minecraft.getInstance();
			if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
			BlockPos pos = hit.getBlockPos();
			VoxelShape shape = mc.level.getBlockState(pos).getShape(mc.level, pos);
			if (shape.isEmpty()) return;
			AABB box = shape.bounds().move(pos).inflate(0.002);
			ctx.box(box, RenderModule.BLOCK_FILL.argb(), RenderModule.BLOCK_LINE.argb(), 2f, false);
		});
	}
}
