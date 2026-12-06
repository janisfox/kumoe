package dev.janisfox.dungeons.map;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Name, secret count and orientation of rooms, from {@link RoomData} and the world. The room's frame: every room was
 * built in one orientation with a marker (blue terracotta) in one top corner of its bounding box. Data coordinates are
 * offsets from that corner in the built orientation; in the dungeon the room is turned so that this corner is any of
 * the four corners, which {@link Located#dir} says (0 = north west = not turned, 1 = north east, 2 = south east, 3 = south west).
 */
public final class RoomInfo {
	/** A room with a known list entry and orientation. */
	public record Located(RoomData.Info info, int dir, int cornerX, int cornerZ) {
		/** World block of a room relative position. */
		public BlockPos toWorld(int x, int y, int z) {
			return switch (dir) {
				case 1 -> new BlockPos(-z + cornerX, y, x + cornerZ);
				case 2 -> new BlockPos(-x + cornerX, y, -z + cornerZ);
				case 3 -> new BlockPos(z + cornerX, y, -x + cornerZ);
				default -> new BlockPos(x + cornerX, y, z + cornerZ);
			};
		}

		public BlockPos toWorld(BlockPos rel) {
			return toWorld(rel.getX(), rel.getY(), rel.getZ());
		}

		/** Room relative position of a world block. */
		public BlockPos toRelative(BlockPos p) {
			int dx = p.getX() - cornerX, dz = p.getZ() - cornerZ;
			return switch (dir) {
				case 1 -> new BlockPos(dz, p.getY(), -dx);
				case 2 -> new BlockPos(-dx, p.getY(), -dz);
				case 3 -> new BlockPos(-dz, p.getY(), dx);
				default -> new BlockPos(dx, p.getY(), dz);
			};
		}

		public Vec3 toWorldCenter(int x, int y, int z) {
			BlockPos p = toWorld(x, y, z);
			return new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
		}

		public String name() {
			return info.name();
		}
	}

	private static Rooms.Room cachedFor;
	private static Located cached;
	private static Rooms.Room retryRoom;
	private static long retryAt;
	private static int version;

	private RoomInfo() {}

	/** Changes whenever a room got located or room data arrived (displays rebuild on change). */
	public static int version() {
		return version + RoomData.version();
	}

	static void reset() {
		cachedFor = null;
		cached = null;
		retryRoom = null;
		retryAt = 0;
	}

	/** List entry of a room (any of its cells), or null when unknown / not downloaded yet. */
	public static RoomData.Info infoOf(int[] cells) {
		for (int c : cells) {
			int core = Rooms.odinCore(c);
			if (core == 0) continue;
			RoomData.Info i = RoomData.byCore(core);
			if (i != null) return i;
		}
		return null;
	}

	/** The room the player is in, located; null while unknown. */
	public static Located current() {
		Rooms.Room room = Rooms.current();
		if (room == null) return null;
		if (room == cachedFor) return cached;
		long now = System.currentTimeMillis();
		if (room == retryRoom && now < retryAt) return null;
		retryRoom = room;
		retryAt = now + 500;
		Located l = locate(room);
		if (l == null) return null;
		cachedFor = room;
		cached = l;
		version++;
		return l;
	}

	private static Located locate(Rooms.Room room) {
		RoomData.Info info = infoOf(room.cells());
		Minecraft mc = Minecraft.getInstance();
		if (info == null || mc.level == null) return null;
		int minX = 99, minZ = 99, maxX = -1, maxZ = -1;
		for (int c : room.cells()) {
			minX = Math.min(minX, c % 6);
			maxX = Math.max(maxX, c % 6);
			minZ = Math.min(minZ, c / 6);
			maxZ = Math.max(maxZ, c / 6);
		}
		int x0 = DungeonGrid.ORIGIN + DungeonGrid.PITCH * minX, x1 = DungeonGrid.ORIGIN + DungeonGrid.PITCH * maxX + 30;
		int z0 = DungeonGrid.ORIGIN + DungeonGrid.PITCH * minZ, z1 = DungeonGrid.ORIGIN + DungeonGrid.PITCH * maxZ + 30;
		int[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
		int found = -1, count = 0;
		for (int d = 0; d < 4; d++) {
			if (!mc.level.hasChunkAt(corners[d][0], corners[d][1])) return null;
			if (hasMarker(mc, corners[d][0], corners[d][1])) {
				found = d;
				count++;
			}
		}
		if (count != 1) {
			if (info.name().equals("Fairy")) found = 0;
			else found = geometry(info, room.cells().length, minX, maxX, minZ, maxZ, room.cells());
		}
		if (found < 0) return null;
		return new Located(info, found, corners[found][0], corners[found][1]);
	}

	private static boolean hasMarker(Minecraft mc, int x, int z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int y = 140; y >= 40; y--) {
			if (mc.level.getBlockState(p.set(x, y, z)).is(Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BLUE))) return true;
		}
		return false;
	}

	/** Orientation from the shape alone, for shapes where it is unambiguous (long rooms, L rooms); -1 otherwise. */
	private static int geometry(RoomData.Info info, int n, int minX, int maxX, int minZ, int maxZ, int[] cells) {
		if (n == 4 && maxX - minX == 1 && maxZ - minZ == 1) return -1;
		if (n == 3 && maxX - minX == 1 && maxZ - minZ == 1) {
			// built with the north east cell missing; turned clockwise the missing cell moves ne -> se -> sw -> nw
			boolean ne = false, se = false, sw = false;
			for (int c : cells) {
				if (c % 6 == maxX && c / 6 == minZ) ne = true;
				if (c % 6 == maxX && c / 6 == maxZ) se = true;
				if (c % 6 == minX && c / 6 == maxZ) sw = true;
			}
			if (!ne) return 0;
			if (!se) return 1;
			if (!sw) return 2;
			return 3;
		}
		if (n >= 2 && n <= 4 && (minX == maxX || minZ == maxZ)) return minZ == maxZ ? 0 : 1;
		return -1;
	}
}
