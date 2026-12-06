package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StainedGlassBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Boxes around the blocks of your open block commissions (Mithril Everywhere, gemstone collectors, Glacite, Umber and
 * Tungsten collectors). The commission is read from the tab list; blocks are scanned near you a few times a second.
 * Highlight only. Block types follow the usual ore palette and need an in-game check.
 */
final class CommissionBlocks {
	private static final int RADIUS = 12, UP = 6, DOWN = 8;
	private static final int MAX_BOXES = 400;

	private static volatile AABB[] boxes = new AABB[0];
	private static int ticks;

	private CommissionBlocks() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (!MiningModule.COMMISSION_BLOCKS.isEnabled() || !MiningModule.inMiningArea() || mc.level == null || mc.player == null) {
				if (boxes.length > 0) boxes = new AABB[0];
				return;
			}
			scan(mc);
		});
		WorldRender.onRender(ctx -> {
			AABB[] list = boxes;
			if (list.length == 0) return;
			int c = Theme.current.accent();
			int fill = (c & 0xFFFFFF) | 0x30000000;
			for (AABB b : list) ctx.box(b, fill, c | 0xFF000000, 1.5f, true);
		});
	}

	private static void scan(Minecraft mc) {
		List<Predicate<BlockState>> wanted = new ArrayList<>();
		for (String row : TabSection.read("Commissions", s -> s.contains(":"))) {
			int colon = row.lastIndexOf(':');
			if (colon < 0 || row.substring(colon + 1).trim().equals("DONE")) continue;
			Predicate<BlockState> p = forCommission(row.substring(0, colon).trim().toLowerCase(Locale.ROOT));
			if (p != null) wanted.add(p);
		}
		if (wanted.isEmpty()) {
			if (boxes.length > 0) boxes = new AABB[0];
			return;
		}
		BlockPos c = mc.player.blockPosition();
		List<AABB> out = new ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-RADIUS, -DOWN, -RADIUS), c.offset(RADIUS, UP, RADIUS))) {
			BlockState st = mc.level.getBlockState(p);
			if (st.isAir()) continue;
			for (Predicate<BlockState> w : wanted) {
				if (w.test(st)) {
					out.add(new AABB(p));
					break;
				}
			}
			if (out.size() >= MAX_BOXES) break;
		}
		boxes = out.toArray(new AABB[0]);
	}

	private static Predicate<BlockState> forCommission(String name) {
		if (name.equals("mithril everywhere")) return st -> is(st, Blocks.WOOL.gray(), Blocks.DYED_TERRACOTTA.cyan(), Blocks.PRISMARINE, Blocks.PRISMARINE_BRICKS,
			Blocks.DARK_PRISMARINE, Blocks.WOOL.lightBlue());
		if (name.equals("glacite collector")) return st -> is(st, Blocks.PACKED_ICE);
		if (name.equals("umber collector")) return st -> is(st, Blocks.TERRACOTTA, Blocks.DYED_TERRACOTTA.brown(), Blocks.SMOOTH_RED_SANDSTONE);
		if (name.equals("tungsten collector")) return st -> is(st, Blocks.CLAY, Blocks.INFESTED_COBBLESTONE, Blocks.COBBLESTONE);
		if (name.endsWith(" gemstone collector")) {
			DyeColor color = gemColor(name.substring(0, name.indexOf(' ')));
			if (color == null) return null;
			return st -> glass(st, color);
		}
		return null;
	}

	private static DyeColor gemColor(String gem) {
		return switch (gem) {
			case "ruby" -> DyeColor.RED;
			case "amber" -> DyeColor.ORANGE;
			case "amethyst" -> DyeColor.PURPLE;
			case "jade" -> DyeColor.LIME;
			case "sapphire" -> DyeColor.LIGHT_BLUE;
			case "topaz" -> DyeColor.YELLOW;
			case "jasper" -> DyeColor.MAGENTA;
			case "opal" -> DyeColor.WHITE;
			case "aquamarine" -> DyeColor.BLUE;
			case "citrine" -> DyeColor.BROWN;
			case "onyx" -> DyeColor.BLACK;
			case "peridot" -> DyeColor.GREEN;
			default -> null;
		};
	}

	private static boolean is(BlockState st, Block... blocks) {
		for (Block b : blocks) if (st.is(b)) return true;
		return false;
	}

	private static boolean glass(BlockState st, DyeColor color) {
		Block b = st.getBlock();
		if (b instanceof StainedGlassBlock g) return g.getColor() == color;
		if (b instanceof StainedGlassPaneBlock g) return g.getColor() == color;
		return false;
	}
}
