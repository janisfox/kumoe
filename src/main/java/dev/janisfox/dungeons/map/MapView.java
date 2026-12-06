package dev.janisfox.dungeons.map;

import dev.janisfox.dungeons.map.MapLayout.Mark;
import dev.janisfox.dungeons.map.MapLayout.Type;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.hud.HudEditorScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.player.AbstractClientPlayer;

/** HUD body of the dungeon map: room grid, doors, marks, player heads and a few info lines below. */
final class MapView extends UIComponent<MapView> {
	private static final int CELL = 14, GAP = 4, PAD = 5, GRID = 6 * CELL + 5 * GAP;
	private static final int INFO_REFRESH_MS = 500;

	private static int roomColor(Type type, Theme t) {
		return switch (type) {
			case NONE -> 0;
			case UNEXPLORED -> t.roomUnexplored();
			case ENTRANCE -> t.roomEntrance();
			case NORMAL -> t.roomNormal();
			case PUZZLE -> t.roomPuzzle();
			case TRAP -> t.roomTrap();
			case FAIRY -> t.roomFairy();
			case MINIBOSS -> t.roomMiniboss();
			case BLOOD -> t.roomBlood();
			default -> 0;
		};
	}

	private String[] info = new String[0];
	private long infoAt;

	@Override
	public void layout() {
		long now = System.currentTimeMillis();
		if (now - infoAt > INFO_REFRESH_MS) {
			infoAt = now;
			info = MapSettings.INFO.get() ? buildInfo() : new String[0];
		}
		width = GRID + PAD * 2;
		height = GRID + PAD * 2 + (info.length == 0 ? 0 : 3 + info.length * (font().lineHeight + 1));
	}

	private static String[] buildInfo() {
		Rooms.Room room = Rooms.current();
		String name = room == null ? "Room: ?" : "Room: " + displayName(room);
		RoomData.Info known = room == null || !MapSettings.ROOM_SECRETS.get() ? null : RoomInfo.infoOf(room.cells());
		if (known != null && RoomNames.get(room.id()) == null) name = "Room: " + known.name();
		if (DungeonMap.roomSecretsFresh()) name += "  " + DungeonMap.roomFound + "/" + DungeonMap.roomTotal;
		else if (known != null && known.maxSecrets() > 0) name += "  " + known.maxSecrets() + " secrets";
		String run = (DungeonMap.floor.isEmpty() ? "" : DungeonMap.floor + "  ")
			+ (DungeonMap.score < 0 ? "" : "Score " + DungeonMap.score + "  ")
			+ (DungeonMap.secretsPercent.isEmpty() ? "" : DungeonMap.secretsPercent + "% secrets");
		String extra = "Crypts " + DungeonMap.crypts + "  Deaths " + DungeonMap.deaths
			+ (hasMimic() ? "  Mimic " + (DungeonMap.mimicKilled ? "§aok" : "§c?") : "");
		return new String[] {name, run, extra};
	}

	private static boolean hasMimic() {
		String f = DungeonMap.floor;
		return f.startsWith("M") || f.equals("F6") || f.equals("F7");
	}

	private static String displayName(Rooms.Room room) {
		String n = RoomNames.get(room.id());
		return n != null ? n : room.type();
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		Draw.rect(g, x, y, width, height, t.panel());
		Draw.border(g, x, y, width, height, t.border());
		int ox = x + PAD, oy = y + PAD;
		MapLayout l = DungeonMap.layout;
		boolean editor = Minecraft.getInstance().gui.screen() instanceof HudEditorScreen;
		if (l == null || !l.valid) {
			if (editor) {
				for (int i = 0; i < 36; i++) Draw.rect(g, ox + (i % 6) * (CELL + GAP), oy + (i / 6) * (CELL + GAP), CELL, CELL, t.widget());
			} else {
				g.text(font(), "Hold the dungeon map", ox + 4, oy + GRID / 2 - 8, t.textMuted(), false);
				g.text(font(), "in your hotbar", ox + 4, oy + GRID / 2 + 2, t.textMuted(), false);
			}
		} else {
			drawRooms(g, l, ox, oy, t);
		}
		if (MapSettings.HEADS.get() && l != null && l.valid) drawHeads(g, ox, oy, t);
		int ty = oy + GRID + PAD - 1;
		for (String line : info) {
			if (line.isEmpty()) continue;
			g.text(font(), line, x + PAD, ty, t.text(), false);
			ty += font().lineHeight + 1;
		}
	}

	private void drawRooms(GuiGraphicsExtractor g, MapLayout l, int ox, int oy, Theme t) {
		boolean doors = MapSettings.DOORS.get(), marks = MapSettings.MARKS.get(), roomSecrets = MapSettings.ROOM_SECRETS.get();
		for (int i = 0; i < 36; i++) {
			Type type = l.type[i];
			if (type == Type.NONE) continue;
			int cx = ox + (i % 6) * (CELL + GAP), cy = oy + (i / 6) * (CELL + GAP);
			int color = roomColor(type, t);
			Draw.rect(g, cx, cy, CELL, CELL, color);
			if (l.mergedRight[i]) Draw.rect(g, cx + CELL, cy, GAP, CELL, color);
			if (l.mergedDown[i]) Draw.rect(g, cx, cy + CELL, CELL, GAP, color);
			if (l.mergedRight[i] && l.mergedDown[i]) Draw.rect(g, cx + CELL, cy + CELL, GAP, GAP, color);
			if (doors) {
				if (l.doorRight[i] != MapLayout.DOOR_NONE) Draw.rect(g, cx + CELL, cy + CELL / 2 - 2, GAP, 4, doorColor(l.doorRight[i], t));
				if (l.doorDown[i] != MapLayout.DOOR_NONE) Draw.rect(g, cx + CELL / 2 - 2, cy + CELL, 4, GAP, doorColor(l.doorDown[i], t));
			}
			if (roomSecrets && l.mark[i] == Mark.NONE && i == lowestCell(l, i)) {
				RoomData.Info info = RoomInfo.infoOf(l.roomCells(i));
				if (info != null && info.maxSecrets() > 0) {
					String n = String.valueOf(info.maxSecrets());
					g.text(font(), n, cx + (CELL - font().width(n)) / 2, cy + (CELL - font().lineHeight) / 2 + 1, t.textMuted(), false);
				}
			}
			if (marks && l.mark[i] != Mark.NONE) {
				String glyph = switch (l.mark[i]) {
					case CLEARED -> "✔";
					case SECRETS -> "✔";
					default -> "✖";
				};
				int mc = switch (l.mark[i]) {
					case CLEARED -> t.text();
					case SECRETS -> t.success();
					default -> t.danger();
				};
				g.text(font(), glyph, cx + (CELL - font().width(glyph)) / 2, cy + (CELL - font().lineHeight) / 2 + 1, mc, false);
			}
		}
		Rooms.Room room = Rooms.current();
		if (room != null) {
			for (int c : room.cells()) {
				Draw.border(g, ox + (c % 6) * (CELL + GAP) - 1, oy + (c / 6) * (CELL + GAP) - 1, CELL + 2, CELL + 2, t.accent());
			}
		}
	}

	private static int lowestCell(MapLayout l, int cell) {
		int min = cell;
		for (int c : l.roomCells(cell)) min = Math.min(min, c);
		return min;
	}

	private static int doorColor(int kind, Theme t) {
		return switch (kind) {
			case MapLayout.DOOR_WITHER -> t.doorWither();
			case MapLayout.DOOR_BLOOD -> t.danger();
			default -> t.textDisabled();
		};
	}

	private void drawHeads(GuiGraphicsExtractor g, int ox, int oy, Theme t) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		double perBlock = (CELL + GAP) / (double) DungeonGrid.PITCH;
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p.getUUID().version() != 4 || p.isSpectator()) continue; // NPCs have version 2 ids
			double gx = (p.getX() - DungeonGrid.ORIGIN) * perBlock, gz = (p.getZ() - DungeonGrid.ORIGIN) * perBlock;
			if (gx < 0 || gz < 0 || gx > GRID + GAP || gz > GRID + GAP) continue;
			boolean self = p == mc.player;
			int size = self ? 9 : 8;
			int hx = ox + (int) gx - size / 2, hy = oy + (int) gz - size / 2;
			if (self) Draw.rect(g, hx - 1, hy - 1, size + 2, size + 2, t.accent());
			PlayerFaceExtractor.extractRenderState(g, p.getSkin(), hx, hy, size);
		}
	}
}
