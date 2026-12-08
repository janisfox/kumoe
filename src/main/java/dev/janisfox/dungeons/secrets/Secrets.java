package dev.janisfox.dungeons.secrets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.dungeons.map.DungeonGrid;
import dev.janisfox.dungeons.map.RoomData;
import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.dungeons.map.Rooms;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Shows the recorded secrets and the selected route of the room the player is in, and records new ones. Room
 * identification and rotation come from {@link Rooms}; positions are stored room relative in {@link SecretStore}.
 */
public final class Secrets {
	/** Secret kinds with their waypoint color (muted, readable on any floor). */
	static final String[] TYPES = {"Chest", "Item", "Bat", "Essence", "Key", "Lever", "Button", "Fairy", "Other"};
	private static final int[] TYPE_COLORS = {0xFFE0B04A, 0xFF6FCF97, 0xFF8D879B, 0xFFA78BFA, 0xFFE07A5F, 0xFF6FB8E0, 0xFF6FB8E0, 0xFFE07FB5, 0xFFECEAF2};

	private static final WaypointGroup GROUP = WaypointGroup.of("dungeons.secrets", "Dungeon secrets")
		.islands(Island.CATACOMBS).beam(false);

	/** Room the display was built for. */
	private static String shownId = "";
	private static int shownAnchor = -1;
	private static int shownVersion = -1;
	private static int shownRoute = -1;
	private static int shownInfo = -1;
	private static boolean mismatch;

	private static String routeName = "";
	private static Vec3[] routePoints = new Vec3[0];
	private static AABB[] routeBoxes = new AABB[0];
	private static String[] routeLabels = new String[0];
	private static int routeIndex;

	private static SecretStore.Route recording;
	private static String recordingRoom = "";
	private static String lastType = "Chest";
	private static int ticks;

	private Secrets() {}

	public static void init() {
		SecretSettings.init();
		SecretCommands.init();
		SecretSettings.KEY_ADD.onPress(() -> addSecret(lastType, ""));
		SecretSettings.KEY_POINT.onPress(Secrets::recordPoint);
		ClientTickEvents.END_CLIENT_TICK.register(Secrets::tick);
		WorldRender.onRender(Secrets::render);
	}

	// ---------------------------------------------------------------- display

	private static void tick(Minecraft mc) {
		if (mc.player == null || SkyBlock.island() != Island.CATACOMBS) {
			if (!shownId.isEmpty()) clear();
			return;
		}
		if (++ticks % 4 != 0) return;
		Rooms.Room room = Rooms.current();
		if (room == null || !SecretSettings.SECRET_WAYPOINTS.isEnabled()) {
			if (!shownId.isEmpty()) clear();
			return;
		}
		if (SecretSettings.COMMUNITY.get()) RoomInfo.current();
		int routeSel = routeName.hashCode();
		if (!room.id().equals(shownId) || room.anchor() != shownAnchor || SecretStore.version != shownVersion || routeSel != shownRoute
			|| RoomInfo.version() != shownInfo) {
			rebuild(room);
		}
		tickProgress(mc);
	}

	private static void clear() {
		shownId = "";
		shownAnchor = -1;
		GROUP.clear();
		routePoints = new Vec3[0];
		routeBoxes = new AABB[0];
		routeLabels = new String[0];
		routeIndex = 0;
		mismatch = false;
	}

	private static void rebuild(Rooms.Room room) {
		GROUP.clear();
		routePoints = new Vec3[0];
		routeBoxes = new AABB[0];
		routeLabels = new String[0];
		routeIndex = 0;
		shownId = room.id();
		shownAnchor = room.anchor();
		shownVersion = SecretStore.version;
		shownRoute = routeName.hashCode();
		shownInfo = RoomInfo.version();
		mismatch = false;
		addCommunity();
		SecretStore.Entry e = SecretStore.get(room.id());
		if (e == null) return;
		int k = room.rotationFrom(e.signature);
		if (k < 0) {
			mismatch = true;
			return;
		}
		int ax = room.anchorX(), az = room.anchorZ();
		for (SecretStore.Spot s : e.secrets) {
			if (!SecretSettings.FAIRY.get() && "Fairy".equalsIgnoreCase(s.type)) continue;
			int x = ax + DungeonGrid.rotX(s.dx, s.dz, k), z = az + DungeonGrid.rotZ(s.dx, s.dz, k);
			GROUP.add(s.name.isEmpty() ? s.type : s.type + " " + s.name, x, s.dy, z, colorOf(s.type));
		}
		SecretStore.Route r = pickRoute(e);
		if (r != null) setRoute(r.points, ax, az, k);
	}

	/** Secrets of the community room data (downloaded at runtime), placed by the room's detected orientation. */
	private static void addCommunity() {
		if (!SecretSettings.COMMUNITY.get()) return;
		RoomInfo.Located loc = RoomInfo.current();
		if (loc == null) return;
		for (RoomData.Secret s : RoomData.secrets(loc.info())) {
			if (!SecretSettings.FAIRY.get() && "Fairy".equals(typeOf(s.category()))) continue;
			BlockPos p = loc.toWorld(s.x(), s.y(), s.z());
			String label = s.name().isEmpty() ? s.category() : s.name();
			GROUP.add(label, p.getX(), p.getY(), p.getZ(), colorOf(typeOf(s.category())));
		}
	}

	private static String typeOf(String category) {
		return switch (category.toLowerCase(Locale.ROOT)) {
			case "chest" -> "Chest";
			case "item" -> "Item";
			case "bat" -> "Bat";
			case "wither" -> "Essence";
			case "key" -> "Key";
			case "lever" -> "Lever";
			case "fairysoul" -> "Fairy";
			default -> "Other";
		};
	}

	private static SecretStore.Route pickRoute(SecretStore.Entry e) {
		if (e.routes.isEmpty()) return null;
		if (routeName.equals("-")) return null;
		for (SecretStore.Route r : e.routes) if (r.name.equalsIgnoreCase(routeName)) return r;
		return e.routes.getFirst();
	}

	private static void setRoute(List<SecretStore.Point> pts, int ax, int az, int k) {
		int n = pts.size();
		routePoints = new Vec3[n];
		routeBoxes = new AABB[n];
		routeLabels = new String[n];
		for (int i = 0; i < n; i++) {
			SecretStore.Point p = pts.get(i);
			int x = ax + DungeonGrid.rotX(p.dx, p.dz, k), z = az + DungeonGrid.rotZ(p.dx, p.dz, k);
			routePoints[i] = new Vec3(x + 0.5, p.dy + 0.5, z + 0.5);
			routeBoxes[i] = new AABB(x, p.dy, z, x + 1, p.dy + 1, z + 1);
			routeLabels[i] = String.valueOf(i + 1);
		}
		routeIndex = 0;
	}

	/** Hides reached secrets and advances the displayed route target; only the display changes. */
	private static void tickProgress(Minecraft mc) {
		double r = SecretSettings.HIDE_RADIUS.get();
		double r2 = r * r;
		Vec3 pos = mc.player.position();
		if (SecretSettings.HIDE_NEAR.get()) {
			for (Waypoint w : GROUP.list()) {
				double dx = w.x + 0.5 - pos.x, dy = w.y + 0.5 - pos.y, dz = w.z + 0.5 - pos.z;
				if (dx * dx + dz * dz <= r2 && Math.abs(dy) <= r + 1) GROUP.remove(w);
			}
		}
		if (routeIndex < routePoints.length && SecretSettings.ROUTES.isEnabled()) {
			if (routePoints[routeIndex].distanceToSqr(pos) <= r2 + 1) routeIndex++;
		}
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!SecretSettings.ROUTES.isEnabled() || SkyBlock.island() != Island.CATACOMBS) return;
		boolean walls = SecretSettings.THROUGH_WALLS.get();
		int accent = Theme.current.accent();
		int muted = (Theme.current.textMuted() & 0xFFFFFF) | 0xFF000000;
		for (int i = 0; i + 1 < routePoints.length; i++) {
			ctx.line(routePoints[i], routePoints[i + 1], i + 1 == routeIndex ? accent : muted, i + 1 == routeIndex ? 3f : 1.5f, walls);
		}
		for (int i = Math.max(0, routeIndex - 1); i < routePoints.length; i++) {
			ctx.label(routePoints[i], routeLabels[i], i == routeIndex ? accent : muted, 0.8f, false, walls);
		}
		if (routeIndex < routeBoxes.length) ctx.outlineBox(routeBoxes[routeIndex], accent, 2f, walls);
		if (recording != null && recordingRoom.equals(shownId) && !recording.points.isEmpty()) drawRecording(ctx, walls, accent);
	}

	private static void drawRecording(WorldRender.Ctx ctx, boolean walls, int color) {
		Rooms.Room room = Rooms.current();
		SecretStore.Entry e = room == null ? null : SecretStore.get(room.id());
		if (e == null) return;
		int k = room.rotationFrom(e.signature);
		if (k < 0) return;
		Vec3 prev = null;
		for (SecretStore.Point p : recording.points) {
			Vec3 v = new Vec3(room.anchorX() + DungeonGrid.rotX(p.dx, p.dz, k) + 0.5, p.dy + 0.5,
				room.anchorZ() + DungeonGrid.rotZ(p.dx, p.dz, k) + 0.5);
			if (prev != null) ctx.line(prev, v, color, 2f, walls);
			prev = v;
		}
	}

	static int colorOf(String type) {
		for (int i = 0; i < TYPES.length; i++) if (TYPES[i].equalsIgnoreCase(type)) return TYPE_COLORS[i];
		return TYPE_COLORS[TYPE_COLORS.length - 1];
	}

	// ---------------------------------------------------------------- recording

	/** Block the player looks at (within reach) or stands on. */
	private static BlockPos target(Minecraft mc) {
		if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) return bhr.getBlockPos();
		return mc.player.blockPosition();
	}

	/** Room and entry to record into (creating the entry), or null with a chat message. */
	private static Object[] recordTarget() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || SkyBlock.island() != Island.CATACOMBS) {
			Notify.chat("§cYou have to be in a dungeon.");
			return null;
		}
		Rooms.Room room = Rooms.current();
		if (room == null) {
			Notify.chat("§cRoom not recognised yet (stand inside a room and wait a second).");
			return null;
		}
		SecretStore.Entry e = SecretStore.getOrCreate(room.id(), room.signature());
		int k = room.rotationFrom(e.signature);
		if (k < 0) {
			Notify.chat("§cThis room is turned in a way that doesn't match the recorded one. Use §f/kumoe secrets clear§c to re-record it.");
			return null;
		}
		return new Object[] {room, e, k};
	}

	/** Offset of a world block from the anchor, in the room's stored rotation. */
	private static int[] toStored(Rooms.Room room, int k, BlockPos p) {
		int rx = p.getX() - room.anchorX(), rz = p.getZ() - room.anchorZ();
		int back = 4 - k;
		return new int[] {DungeonGrid.rotX(rx, rz, back), p.getY(), DungeonGrid.rotZ(rx, rz, back)};
	}

	static void addSecret(String type, String name) {
		Object[] t = recordTarget();
		if (t == null) return;
		Rooms.Room room = (Rooms.Room) t[0];
		SecretStore.Entry e = (SecretStore.Entry) t[1];
		int[] o = toStored(room, (Integer) t[2], target(Minecraft.getInstance()));
		SecretStore.Spot s = new SecretStore.Spot();
		s.type = type;
		s.name = name;
		s.dx = o[0];
		s.dy = o[1];
		s.dz = o[2];
		e.secrets.add(s);
		lastType = type;
		SecretStore.changed();
		Notify.chat("Added §f" + type + (name.isEmpty() ? "" : " " + name) + "§7 (" + e.secrets.size() + " in this room).");
	}

	static boolean removeNearest() {
		Minecraft mc = Minecraft.getInstance();
		Rooms.Room room = Rooms.current();
		if (mc.player == null || room == null) return false;
		SecretStore.Entry e = SecretStore.get(room.id());
		if (e == null) return false;
		int k = room.rotationFrom(e.signature);
		if (k < 0) return false;
		SecretStore.Spot best = null;
		double bestD = 6 * 6;
		for (SecretStore.Spot s : e.secrets) {
			double x = room.anchorX() + DungeonGrid.rotX(s.dx, s.dz, k) + 0.5, z = room.anchorZ() + DungeonGrid.rotZ(s.dx, s.dz, k) + 0.5;
			double d = mc.player.distanceToSqr(x, s.dy + 0.5, z);
			if (d < bestD) {
				bestD = d;
				best = s;
			}
		}
		if (best == null) return false;
		e.secrets.remove(best);
		SecretStore.changed();
		return true;
	}

	static boolean recording() {
		return recording != null;
	}

	static void startRoute(String name) {
		Object[] t = recordTarget();
		if (t == null) return;
		recording = new SecretStore.Route();
		recording.name = name.isBlank() ? "Route " + (((SecretStore.Entry) t[1]).routes.size() + 1) : name.trim();
		recordingRoom = ((Rooms.Room) t[0]).id();
		Notify.chat("Recording route §f" + recording.name + "§7: use the route point key or §f/kumoe secrets route point§7, then §f... route stop§7.");
	}

	static void recordPoint() {
		if (recording == null) {
			Notify.chat("§cNo route is being recorded. Start one with §f/kumoe secrets route start§c.");
			return;
		}
		Object[] t = recordTarget();
		if (t == null) return;
		if (!((Rooms.Room) t[0]).id().equals(recordingRoom)) {
			Notify.chat("§cYou left the room the route is recorded in.");
			return;
		}
		BlockPos p = Minecraft.getInstance().player.blockPosition();
		int[] o = toStored((Rooms.Room) t[0], (Integer) t[2], p);
		SecretStore.Point pt = new SecretStore.Point();
		pt.dx = o[0];
		pt.dy = o[1];
		pt.dz = o[2];
		recording.points.add(pt);
		Notify.chat("Route point §f" + recording.points.size() + "§7 added.");
	}

	static void undoPoint() {
		if (recording == null || recording.points.isEmpty()) return;
		recording.points.removeLast();
		Notify.chat("Removed the last route point.");
	}

	static void stopRoute() {
		if (recording == null) {
			Notify.chat("§cNo route is being recorded.");
			return;
		}
		SecretStore.Route r = recording;
		recording = null;
		SecretStore.Entry e = SecretStore.get(recordingRoom);
		if (e == null || r.points.size() < 2) {
			Notify.chat("§cA route needs at least two points; discarded.");
			return;
		}
		e.routes.removeIf(o -> o.name.equalsIgnoreCase(r.name));
		e.routes.add(r);
		routeName = r.name;
		SecretStore.changed();
		Notify.chat("Saved route §f" + r.name + "§7 with " + r.points.size() + " points.");
	}

	static void cancelRoute() {
		recording = null;
		Notify.chat("Route recording cancelled.");
	}

	/** Selects the displayed route of the room ("-" hides routes). */
	static boolean useRoute(String name) {
		Rooms.Room room = Rooms.current();
		if (!name.equals("-")) {
			SecretStore.Entry e = room == null ? null : SecretStore.get(room.id());
			if (e == null || e.routes.stream().noneMatch(r -> r.name.equalsIgnoreCase(name))) return false;
		}
		routeName = name;
		return true;
	}

	static List<String> routeNames() {
		Rooms.Room room = Rooms.current();
		SecretStore.Entry e = room == null ? null : SecretStore.get(room.id());
		List<String> out = new ArrayList<>();
		if (e != null) for (SecretStore.Route r : e.routes) out.add(r.name);
		return out;
	}

	static String lowerType(String s) {
		return s.toLowerCase(Locale.ROOT);
	}

	static boolean mismatch() {
		return mismatch;
	}
}
