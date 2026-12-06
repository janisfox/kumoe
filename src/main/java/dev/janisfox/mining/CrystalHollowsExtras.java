package dev.janisfox.mining;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Crystal Hollows extras: an area label HUD (area name and distance to the Crystal Nucleus at the middle of the map)
 * and a nucleus run counter (each entry to the nucleus area counts one run, with time per run).
 */
final class CrystalHollowsExtras {
	/** The nucleus sits in the middle of the 624 block wide hollows (x/z 202 to 823). */
	private static final double CENTER = 513;

	static final ProfitTracker NUCLEUS = new ProfitTracker("nucleus", "Nucleus runs", Category.MINING);
	private static boolean inNucleus;
	private static long enteredAt;
	private static String lastArea = "";
	private static int ticks;
	private static Map<String, Integer> inventory = new HashMap<>();

	/** Heat starts at this height; the nucleus box is slightly misaligned with the map center on purpose. */
	private static final double HEAT_Y = 65, MAX_Y = 190, MAP = 1024, WALL_RANGE = 48;
	private static final AABB NUCLEUS_BOX = new AABB(463, HEAT_Y, 460, 560, MAX_Y, 563);
	private static volatile AABB[] walls = new AABB[0];
	private static int wallTicks;

	private CrystalHollowsExtras() {}

	static void init() {
		TrackerHud.register(NUCLEUS, () -> MiningModule.NUCLEUS_RUNS.isEnabled() && SkyBlock.isOn(Island.CRYSTAL_HOLLOWS), 0.01f, 0.62f);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			lastArea = SkyBlock.area() == null ? "" : SkyBlock.area();
			boolean now = SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) && lastArea.contains("Crystal Nucleus");
			if (now && MiningModule.NUCLEUS_RUNS.isEnabled()) countLoot(mc);
			else if (!inventory.isEmpty()) inventory = new HashMap<>();
			if (now && !inNucleus && MiningModule.NUCLEUS_RUNS.isEnabled()) {
				NUCLEUS.addCount("Runs");
				enteredAt = System.currentTimeMillis();
			} else if (!now && inNucleus && MiningModule.NUCLEUS_RUNS.isEnabled()) {
				NUCLEUS.addCount("Seconds in nucleus", (System.currentTimeMillis() - enteredAt) / 1000);
			}
			inNucleus = now;
		});
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++wallTicks < 5) return;
			wallTicks = 0;
			if (!MiningModule.HOLLOWS_WALLS.isEnabled() || !SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) || mc.player == null) {
				if (walls.length > 0) walls = new AABB[0];
				return;
			}
			double px = mc.player.getX(), py = mc.player.getY(), pz = mc.player.getZ();
			double x0 = Math.max(0, px - WALL_RANGE), x1 = Math.min(MAP, px + WALL_RANGE);
			double z0 = Math.max(0, pz - WALL_RANGE), z1 = Math.min(MAP, pz + WALL_RANGE);
			double y0 = Math.max(0, py - 24), y1 = Math.min(MAX_Y, py + 24);
			List<AABB> out = new java.util.ArrayList<>(3);
			if (Math.abs(px - CENTER) < WALL_RANGE) out.add(new AABB(CENTER - 0.05, y0, z0, CENTER + 0.05, y1, z1));
			if (Math.abs(pz - CENTER) < WALL_RANGE) out.add(new AABB(x0, y0, CENTER - 0.05, x1, y1, CENTER + 0.05));
			if (Math.abs(py - HEAT_Y) < 24) out.add(new AABB(x0, HEAT_Y - 0.05, z0, x1, HEAT_Y + 0.05, z1));
			walls = out.toArray(new AABB[0]);
		});
		WorldRender.onRender(ctx -> {
			if (!MiningModule.HOLLOWS_WALLS.isEnabled() || !SkyBlock.isOn(Island.CRYSTAL_HOLLOWS)) return;
			Theme t = Theme.current;
			AABB[] list = walls;
			for (int i = 0; i < list.length; i++) {
				int c = i == 2 ? t.danger() : t.accent();
				ctx.filledBox(list[i], (c & 0xFFFFFF) | 0x28000000, false);
			}
			ctx.outlineBox(NUCLEUS_BOX, t.success() | 0xFF000000, 1.5f, false);
		});
		TextHud.of("mining.area", "Hollows area", CrystalHollowsExtras::lines)
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.1f)
			.showWhen(() -> MiningModule.AREA_LABELS.isEnabled() && SkyBlock.isOn(Island.CRYSTAL_HOLLOWS))
			.register();
	}

	/** Items that enter your inventory while you are in the nucleus count as the run's loot. */
	private static void countLoot(Minecraft mc) {
		if (mc.player == null || mc.gui.screen() != null) return;
		Map<String, Integer> now = new HashMap<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String id = SkyBlockItem.idOf(s);
			if (!id.isEmpty()) now.merge(id, s.getCount(), Integer::sum);
		}
		if (!inventory.isEmpty()) {
			for (Map.Entry<String, Integer> e : now.entrySet()) {
				int gain = e.getValue() - inventory.getOrDefault(e.getKey(), 0);
				if (gain > 0 && gain < 2000) NUCLEUS.addItem(e.getKey(), gain);
			}
		}
		inventory = now;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		Minecraft mc = Minecraft.getInstance();
		Component area = Component.literal(lastArea.isEmpty() ? "Crystal Hollows" : lastArea).withColor(t.text());
		if (mc.player == null) return List.of(area);
		double dx = mc.player.getX() - CENTER, dz = mc.player.getZ() - CENTER;
		long dist = Math.round(Math.sqrt(dx * dx + dz * dz));
		return List.of(area, Component.literal("Nucleus: " + dist + "m").withColor(t.textMuted()));
	}
}
