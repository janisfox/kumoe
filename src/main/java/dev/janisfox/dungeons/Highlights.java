package dev.janisfox.dungeons;

import dev.janisfox.util.LabelCache;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.Glow;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * World highlights of a run: dropped keys, starred mobs, Fels, class outlines (all through {@link Glow} or the world
 * renderer), plus the opt-in device / puzzle highlights (Simon Says order, Higher or Lower blazes). Highlight only.
 */
final class Highlights {
	// Simon Says wall of the floor 7 boss room, in world coordinates (from memory, verify in game).
	private static final int SIMON_X0 = 108, SIMON_X1 = 112, SIMON_Y0 = 119, SIMON_Y1 = 124, SIMON_Z0 = 91, SIMON_Z1 = 96;

	private record Key(Vec3 pos, String label, int color) {}

	/** Door block of the 11 x 11 half-cell grid: world x / z = -185 + 16 * index, the door block is at y 69. */
	private static final int DOOR_Y = 69;
	private record Door(BlockPos pos, boolean blood) {}

	private static volatile List<Door> doors = List.of();
	private static volatile List<Key> keys = List.of();
	private static final List<BlockPos> SIMON = new ArrayList<>();
	private static final boolean[] SIMON_LIT = new boolean[(SIMON_X1 - SIMON_X0 + 1) * (SIMON_Y1 - SIMON_Y0 + 1) * (SIMON_Z1 - SIMON_Z0 + 1)];
	private static volatile List<BlockPos> simonSeq = List.of();
	private static SkyBlockMob lowBlaze, highBlaze;
	private static int seenRun = -1;

	private Highlights() {}

	static void init() {
		Glow.register(e -> DungeonSettings.HIGHLIGHTS.isEnabled() && DungeonSettings.STARRED.get() && DungeonState.inRun() && isStarred(e),
			() -> Theme.current.accent() & 0xFFFFFF);
		Glow.register(e -> DungeonSettings.HIGHLIGHTS.isEnabled() && DungeonSettings.FEL.get() && DungeonState.inRun() && isFel(e),
			() -> Theme.current.danger() & 0xFFFFFF);
		Glow.register(e -> DungeonSettings.TEAMMATES.isEnabled() && DungeonSettings.CLASS_OUTLINE.get() && DungeonState.inRun()
				&& e instanceof Player p && DungeonRoster.classOf(p.getGameProfile().name()) != null && !DungeonRoster.classOf(p.getGameProfile().name()).isEmpty(),
			e -> DungeonRoster.color(DungeonRoster.classOf(((Player) e).getGameProfile().name())));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level == null || mc.player == null) return;
			if (DungeonState.runId != seenRun) {
				seenRun = DungeonState.runId;
				simonSeq = List.of();
				java.util.Arrays.fill(SIMON_LIT, false);
			}
			if (!DungeonState.inRun()) {
				keys = List.of();
				doors = List.of();
				return;
			}
			if (mc.player.tickCount % 10 == 0) scanKeys(mc);
			if (mc.player.tickCount % 20 == 0) scanDoors(mc);
			if (mc.player.tickCount % 5 == 0) scanBlazes();
			if (mc.player.tickCount % 2 == 0) scanSimon(mc);
		});
		WorldRender.onRender(Highlights::render);
	}

	private static boolean isStarred(Entity e) {
		SkyBlockMob m = MobDetector.of(e);
		return m != null && m.starred();
	}

	private static boolean isFel(Entity e) {
		SkyBlockMob m = MobDetector.of(e);
		return m != null && m.name().toLowerCase(Locale.ROOT).contains("fel");
	}

	private static void scanKeys(Minecraft mc) {
		if (!DungeonSettings.HIGHLIGHTS.isEnabled() || !DungeonSettings.KEYS.get()) {
			keys = List.of();
			return;
		}
		List<Key> found = new ArrayList<>(2);
		Theme t = Theme.current;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			String name = TextUtil.strip(e.getCustomName().getString()).trim();
			if (name.equals("Wither Key")) found.add(new Key(e.position().add(0, 1, 0), name, t.accent()));
			else if (name.equals("Blood Key")) found.add(new Key(e.position().add(0, 1, 0), name, t.danger()));
		}
		keys = found;
	}

	private static void scanDoors(Minecraft mc) {
		if (!DungeonSettings.HIGHLIGHTS.isEnabled() || !DungeonSettings.DOORS.get()) {
			doors = List.of();
			return;
		}
		List<Door> found = new ArrayList<>(4);
		for (int cx = 0; cx < 11; cx++) {
			for (int cz = 0; cz < 11; cz++) {
				if ((cx % 2 == 1) == (cz % 2 == 1)) continue; // doors sit between two rooms: exactly one odd index
				BlockPos pos = new BlockPos(-185 + 16 * cx, DOOR_Y, -185 + 16 * cz);
				if (!mc.level.hasChunkAt(pos)) continue;
				String block = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).getPath();
				if (block.equals("coal_block")) found.add(new Door(pos, false));
				else if (block.equals("red_terracotta")) found.add(new Door(pos, true));
			}
		}
		doors = found;
	}

	private static void scanBlazes() {
		lowBlaze = null;
		highBlaze = null;
		if (!dev.janisfox.dungeons.puzzles.PuzzleSettings.PUZZLES.isEnabled()) return;
		int count = 0;
		for (SkyBlockMob m : MobDetector.mobs()) {
			if (!m.name().equalsIgnoreCase("Blaze") || m.entity() == null) continue;
			count++;
			if (lowBlaze == null || m.hp() < lowBlaze.hp()) lowBlaze = m;
			if (highBlaze == null || m.hp() > highBlaze.hp()) highBlaze = m;
		}
		if (count < 3) { // Higher or Lower has up to ten blazes
			lowBlaze = null;
			highBlaze = null;
		}
	}

	private static void scanSimon(Minecraft mc) {
		if (!DungeonSettings.DEVICES.isEnabled() || !DungeonState.floorId.endsWith("7")) return;
		int dy = SIMON_Y1 - SIMON_Y0 + 1, dz = SIMON_Z1 - SIMON_Z0 + 1;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		List<BlockPos> seq = null;
		for (int x = SIMON_X0; x <= SIMON_X1; x++) {
			for (int y = SIMON_Y0; y <= SIMON_Y1; y++) {
				for (int z = SIMON_Z0; z <= SIMON_Z1; z++) {
					p.set(x, y, z);
					if (!mc.level.hasChunkAt(p)) continue;
					boolean lit = mc.level.getBlockState(p).is(Blocks.SEA_LANTERN);
					int i = ((x - SIMON_X0) * dy + (y - SIMON_Y0)) * dz + (z - SIMON_Z0);
					if (lit && !SIMON_LIT[i]) {
						if (seq == null) seq = new ArrayList<>(simonSeq);
						BlockPos fixed = p.immutable();
						if (!seq.contains(fixed)) seq.add(fixed);
					}
					SIMON_LIT[i] = lit;
				}
			}
		}
		if (seq != null) simonSeq = seq;
	}

	private static final LabelCache SIMON_LABEL = new LabelCache("", "", 32);

	private static void render(WorldRender.Ctx ctx) {
		for (Door d : doors) {
			int color = d.blood() ? Theme.current.danger() : Theme.current.accent();
			BlockPos p = d.pos();
			ctx.box(new AABB(p.getX() - 1, p.getY(), p.getZ() - 1, p.getX() + 2, p.getY() + 4, p.getZ() + 2),
				Colors.withAlpha(color, 0x30), color, 2f, true);
		}
		List<Key> k = keys;
		for (Key key : k) {
			AABB box = new AABB(key.pos().x - 0.35, key.pos().y - 0.35, key.pos().z - 0.35, key.pos().x + 0.35, key.pos().y + 0.35, key.pos().z + 0.35);
			ctx.box(box, Colors.withAlpha(key.color(), 0x40), key.color(), 2f, true);
			ctx.label(key.pos().add(0, 0.7, 0), key.label(), key.color(), 1f, true, true);
		}
		if (dev.janisfox.dungeons.puzzles.PuzzleSettings.PUZZLES.isEnabled() && lowBlaze != null && highBlaze != null) {
			Theme t = Theme.current;
			ctx.outlineBox(lowBlaze.entity().getBoundingBox(), t.success(), 2f, true);
			ctx.label(lowBlaze.entity().position().add(0, 2.4, 0), "Lowest", t.success(), 1f, true, true);
			ctx.outlineBox(highBlaze.entity().getBoundingBox(), t.accent(), 2f, true);
			ctx.label(highBlaze.entity().position().add(0, 2.4, 0), "Highest", t.accent(), 1f, true, true);
		}
		List<BlockPos> seq = simonSeq;
		if (DungeonSettings.DEVICES.isEnabled() && !seq.isEmpty()) {
			Theme t = Theme.current;
			for (int i = 0; i < seq.size(); i++) {
				BlockPos b = seq.get(i);
				int color = i == 0 ? t.success() : t.accent();
				ctx.box(new AABB(b), Colors.withAlpha(color, 0x40), color, 2f, true);
				ctx.label(Vec3.atCenterOf(b).add(0, 0.7, 0), SIMON_LABEL.get(i + 1), color, 1f, true, true);
			}
		}
	}
}
