package dev.janisfox.rift;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.Glow;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * Highlights for Rift areas: larvae and odonatas (head armor stands, only while holding the matching tool), wilted
 * berberis in the Dreadfarm, and a list of mobs by name. Highlight only.
 *
 * <p>Not implemented: Mirrorverse puzzles (dance room, upside down parkour, lava maze), Living Cave helpers and
 * Timite helpers need map or sound data that is not available here.
 */
final class AreaHelpers {
	private static final int RADIUS = 24;
	private static final List<BlockPos> BUSHES = new ArrayList<>();
	private static int ticks;
	private static boolean larvaHook, odonataBottle;

	private AreaHelpers() {}

	static void init() {
		Glow.register(e -> RiftModule.LARVA.isEnabled() && (larvaHook || odonataBottle) && SkyBlock.isOn(Island.THE_RIFT)
			&& e instanceof ArmorStand s && s.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD),
			() -> RiftModule.LARVA_COLOR.argb());
		Glow.register(AreaHelpers::isListedMob, () -> RiftModule.MOB_COLOR.argb());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.player == null) return;
			String held = SkyBlockItem.idOf(mc.player.getMainHandItem());
			larvaHook = held.equals("LARVA_HOOK");
			odonataBottle = held.equals("EMPTY_ODONATA_BOTTLE");
			if (++ticks < 10) return;
			ticks = 0;
			scanBushes(mc);
		});
		SkyBlock.onIslandChange(i -> BUSHES.clear());
		WorldRender.onRender(ctx -> {
			int warn = dev.janisfox.ui.Theme.current.warning();
			for (BlockPos p : BUSHES) {
				ctx.box(new AABB(p), (warn & 0xFFFFFF) | 0x40000000, warn, 2f, true);
			}
		});
	}

	private static boolean isListedMob(Entity e) {
		if (!RiftModule.MOBS.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT)) return false;
		SkyBlockMob mob = MobDetector.of(e);
		if (mob == null) return false;
		String name = mob.name().toLowerCase(Locale.ROOT);
		for (String n : RiftModule.MOB_NAMES.get()) {
			if (!n.isBlank() && name.contains(n.trim().toLowerCase(Locale.ROOT))) return true;
		}
		return false;
	}

	private static void scanBushes(Minecraft mc) {
		BUSHES.clear();
		if (!RiftModule.BERBERIS.isEnabled() || mc.level == null || !SkyBlock.isOn(Island.THE_RIFT)
			|| !SkyBlock.area().contains("Dreadfarm")) return;
		BlockPos c = mc.player.blockPosition();
		BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				for (int dy = -4; dy <= 4; dy++) {
					m.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
					if (mc.level.getBlockState(m).is(Blocks.DEAD_BUSH)) BUSHES.add(m.immutable());
				}
			}
		}
	}
}
