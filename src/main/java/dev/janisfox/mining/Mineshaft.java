package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;

/**
 * Glacite Mineshaft: counts the shafts you enter (session and total), marks corpses with waypoints and shows the keys
 * you carry. Corpses are armor stands wearing a corpse helmet; the item ids are guesses and need an in-game check.
 */
final class Mineshaft {
	/** Corpse helmets: lapis, tungsten (mineral), umber (yog) and vanguard corpses. */
	private static final Set<String> CORPSE_HELMETS = Set.of("LAPIS_ARMOR_HELMET", "MINERAL_HELMET", "ARMOR_OF_YOG_HELMET", "VANGUARD_HELMET");
	/** Keys that open corpses. */
	private static final String[] KEYS = {"LAPIS_KEY", "TUNGSTEN_KEY", "UMBER_KEY", "VANGUARD_KEY"};
	private static final String[] KEY_NAMES = {"Lapis", "Tungsten", "Umber", "Vanguard"};

	/** Persisted counters. */
	public static final class Data {
		public int shafts;
	}

	private static final WaypointGroup CORPSES = WaypointGroup.of("mining.corpses", "Mineshaft corpses").islands(Island.MINESHAFT);
	private static final Set<Integer> SEEN = new HashSet<>();
	private static final int[] KEY_COUNT = new int[KEYS.length];
	private static DataStore<Data> store;
	private static int session;
	private static int ticks;

	private Mineshaft() {}

	static void init() {
		store = DataStore.ofProfile("mining_mineshaft", Data.class, Data::new);
		SkyBlock.onIslandChange(i -> {
			SEEN.clear();
			CORPSES.clear();
			if (i == Island.MINESHAFT && MiningModule.MINESHAFT.isEnabled()) {
				session++;
				store.get().shafts++;
				store.markDirty();
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			if (!MiningModule.MINESHAFT.isEnabled() || !SkyBlock.inSkyBlock()) return;
			countKeys(mc);
			if (SkyBlock.isOn(Island.MINESHAFT) && mc.level != null) scanCorpses(mc);
		});
		TextHud.of("mining.mineshaft", "Mineshaft", Mineshaft::lines)
			.title("Mineshaft")
			.refreshTicks(20)
			.minWidth(100)
			.at(0.01f, 0.75f)
			.showWhen(() -> MiningModule.MINESHAFT.isEnabled() && (SkyBlock.isOn(Island.MINESHAFT) || session > 0))
			.register();
	}

	private static void scanCorpses(Minecraft mc) {
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand stand) || SEEN.contains(e.getId())) continue;
			ItemStack head = stand.getItemBySlot(EquipmentSlot.HEAD);
			if (head.isEmpty() || !CORPSE_HELMETS.contains(SkyBlockItem.idOf(head))) continue;
			SEEN.add(e.getId());
			CORPSES.add(corpseName(SkyBlockItem.idOf(head)), (int) Math.floor(e.getX()), (int) Math.floor(e.getY() + 1), (int) Math.floor(e.getZ()),
				Theme.current.accent());
		}
	}

	private static String corpseName(String helmet) {
		return switch (helmet) {
			case "LAPIS_ARMOR_HELMET" -> "Lapis corpse";
			case "MINERAL_HELMET" -> "Tungsten corpse";
			case "ARMOR_OF_YOG_HELMET" -> "Umber corpse";
			default -> "Vanguard corpse";
		};
	}

	private static void countKeys(Minecraft mc) {
		if (mc.player == null) return;
		java.util.Arrays.fill(KEY_COUNT, 0);
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String id = SkyBlockItem.idOf(s);
			for (int k = 0; k < KEYS.length; k++) if (KEYS[k].equals(id)) KEY_COUNT[k] += s.getCount();
		}
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>();
		out.add(Component.literal("Shafts: " + session + " (total " + store.get().shafts + ")").withColor(t.text()));
		if (SkyBlock.isOn(Island.MINESHAFT)) out.add(Component.literal("Corpses found: " + CORPSES.list().size()).withColor(t.textMuted()));
		StringBuilder keys = new StringBuilder();
		for (int k = 0; k < KEYS.length; k++) if (KEY_COUNT[k] > 0) keys.append(KEY_NAMES[k]).append(' ').append(KEY_COUNT[k]).append("  ");
		if (!keys.isEmpty()) out.add(Component.literal("Keys: " + keys.toString().trim()).withColor(t.accent()));
		return out;
	}
}
