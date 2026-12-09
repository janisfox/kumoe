package dev.janisfox.dungeons.map;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudWidget;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * The dungeon map HUD and the room tracking behind it ({@link Rooms}, {@link MapLayout}). Call {@link #init()} once
 * from the dungeons module. Reads the map item in the hotbar, the sidebar, the tab list and the world; nothing else.
 */
public final class DungeonMap {
	// Sidebar: "Cleared: 60% (123)" (number in brackets is the game's own score estimate)
	private static final Pattern CLEARED = Patterns.compile("dungeons.map.DungeonMap.CLEARED", "^Cleared: (\\d+)%(?: \\((\\d+)\\))?$");
	// Sidebar: "The Catacombs (F7)"
	private static final Pattern FLOOR = Patterns.compile("dungeons.map.DungeonMap.FLOOR", "^The Catacombs \\(([FME]\\d?)\\)$");
	// Tab: "Secrets Found: 45%" or "Secrets Found: 45.5%"
	private static final Pattern SECRETS = Patterns.compile("dungeons.map.DungeonMap.SECRETS", "^Secrets Found: (\\d+(?:\\.\\d+)?)%$");
	// Tab: "Crypts: 3"
	private static final Pattern CRYPTS = Patterns.compile("dungeons.map.DungeonMap.CRYPTS", "^Crypts: (\\d+)$");
	// Tab: "Team Deaths: 1" or "Deaths: (1)"
	private static final Pattern DEATHS = Patterns.compile("dungeons.map.DungeonMap.DEATHS", "^(?:Team )?Deaths: \\(?(\\d+)\\)?$");
	// Chat: "Mimic Killed!" / "Mimic Dead!"
	private static final Pattern MIMIC = Patterns.compile("dungeons.map.DungeonMap.MIMIC", "^.*Mimic (?:Killed|Dead)!?.*$");
	// Action bar: "... 3/7 Secrets ..."
	private static final Pattern ACTION_SECRETS = Patterns.compile("dungeons.map.DungeonMap.ACTION_SECRETS", "^.*?(\\d+)/(\\d+) Secrets.*$");

	static volatile MapLayout layout;
	static String floor = "";
	static int score = -1, crypts, deaths;
	static String secretsPercent = "";
	static boolean mimicKilled;
	static int roomFound = -1, roomTotal = -1;
	static long roomSecretsAt;

	private static int ticks;
	private static boolean inited;

	private DungeonMap() {}

	public static void init() {
		if (inited) return;
		inited = true;
		MapSettings.init();
		RoomData.init();
		HudManager.register(new HudWidget("dungeons.map", "Dungeon map", new MapView(), 0.01f, 0.05f)
			.showWhen(() -> MapSettings.MAP.isEnabled() && active()));
		ChatHooks.onChat(MIMIC, m -> {
			if (active()) mimicKilled = true;
		});
		ChatHooks.onActionBar(ACTION_SECRETS, m -> {
			if (!active()) return;
			roomFound = Integer.parseInt(m.group(1));
			roomTotal = Integer.parseInt(m.group(2));
			roomSecretsAt = System.currentTimeMillis();
		});
		Safe.endTick(DungeonMap::tick);
	}

	static boolean active() {
		return SkyBlock.island() == Island.CATACOMBS;
	}

	/** Secrets of the current room from the action bar, or -1 when not shown recently. */
	static boolean roomSecretsFresh() {
		return roomFound >= 0 && System.currentTimeMillis() - roomSecretsAt < 6000;
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || mc.player == null || !active()) {
			if (layout != null || Rooms.current() != null) reset();
			return;
		}
		if (++ticks % 5 != 0) return;
		double px = mc.player.getX(), pz = mc.player.getZ();
		if (ticks % 10 == 0) {
			MapItemSavedData data = findMap(mc);
			layout = data == null ? null : MapLayout.read(data, px, pz);
			readInfo();
		}
		if (ticks % 20 == 0) Rooms.scanOdin(mc.level);
		Rooms.update(mc.level, px, pz, layout);
	}

	private static void reset() {
		layout = null;
		floor = "";
		score = -1;
		crypts = 0;
		deaths = 0;
		secretsPercent = "";
		mimicKilled = false;
		roomFound = roomTotal = -1;
		Rooms.reset();
		RoomInfo.reset();
	}

	/** The dungeon map: a filled map in the hotbar (it sits in the last slot during runs). */
	private static MapItemSavedData findMap(Minecraft mc) {
		for (int i = 8; i >= 0; i--) {
			ItemStack s = mc.player.getInventory().getItem(i);
			if (s.is(Items.FILLED_MAP) && s.has(DataComponents.MAP_ID)) {
				MapItemSavedData d = MapItem.getSavedData(s, mc.level);
				if (d != null) return d;
			}
		}
		return null;
	}

	private static void readInfo() {
		for (String line : SkyBlock.scoreboardLines()) {
			Matcher m;
			if ((m = CLEARED.matcher(line)).matches() && m.group(2) != null) score = Integer.parseInt(m.group(2));
			else if ((m = FLOOR.matcher(line)).matches()) floor = m.group(1);
		}
		for (String line : SkyBlock.tabLines()) {
			Matcher m;
			if ((m = SECRETS.matcher(line)).matches()) secretsPercent = m.group(1);
			else if ((m = CRYPTS.matcher(line)).matches()) crypts = Integer.parseInt(m.group(1));
			else if ((m = DEATHS.matcher(line)).matches()) deaths = Integer.parseInt(m.group(1));
		}
	}
}
