package dev.janisfox.mining;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Mining profit: increases of mining items in your inventory (gemstones, ores, glacite, ...) go to a
 * {@link ProfitTracker}. No screen may be open while counting, so moving items between containers is not counted.
 * Also highlights chests near you in the Crystal Hollows (powder and treasure chests).
 */
final class MiningProfit {
	/** Item ids: {@code FLAWED_RUBY_GEM}, {@code MITHRIL_ORE}, {@code ENCHANTED_TITANIUM}, {@code GLACITE_...}. */
	private static final Pattern ITEM = Pattern.compile(
		"^(?:(?:ROUGH|FLAWED|FINE|FLAWLESS|PERFECT)_[A-Z]+_GEM|(?:ENCHANTED_)?(?:MITHRIL|TITANIUM|HARD_STONE|GOLD|IRON|DIAMOND|EMERALD|REDSTONE|COBBLESTONE|COAL|LAPIS_LAZULI|OBSIDIAN|QUARTZ)(?:_ORE)?|GLACITE_[A-Z_]+|TUNGSTEN|UMBER|ENCHANTED_TUNGSTEN|ENCHANTED_UMBER|SULPHUR_ORE|TREASURITE|YOGGIE|PLASMA|PURE_MITHRIL)$");
	private static final int CHEST_RADIUS = 40;

	static final ProfitTracker TRACKER = new ProfitTracker("mining", "Mining", Category.MINING);
	private static Map<String, Integer> last = new HashMap<>();
	private static volatile BlockPos[] chests = new BlockPos[0];
	private static final Map<BlockPos, Long> FIRST_SEEN = new HashMap<>();
	private static int ticks;
	private static int chestTicks;

	private MiningProfit() {}

	static void init() {
		TrackerHud.register(TRACKER, () -> MiningModule.PROFIT.isEnabled() && MiningModule.inMiningArea(), 0.01f, 0.5f);
		SkyBlock.onIslandChange(i -> last.clear());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (MiningModule.PROFIT.isEnabled() && MiningModule.inMiningArea() && ++ticks >= 10) {
				ticks = 0;
				countItems(mc);
			}
			if (MiningModule.CHESTS.isEnabled() && SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) && ++chestTicks >= 20) {
				chestTicks = 0;
				scanChests(mc);
			} else if (!SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) && chests.length > 0) chests = new BlockPos[0];
		});
		WorldRender.onRender(ctx -> {
			if (!MiningModule.CHESTS.isEnabled()) return;
			long now = System.currentTimeMillis();
			for (BlockPos p : chests) {
				ctx.box(new AABB(p), 0x40A78BFA, 0xFFA78BFA, 2f, true);
				Long t0 = FIRST_SEEN.get(p);
				if (t0 != null) ctx.label(Vec3.atCenterOf(p).add(0, 1, 0), formatAge(now - t0), 0xFFFFFFFF, 0.8f, true, true);
			}
		});
	}

	private static void countItems(Minecraft mc) {
		if (mc.player == null) return;
		if (mc.gui.screen() != null) {
			last.clear();
			return;
		}
		Map<String, Integer> now = new HashMap<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String id = SkyBlockItem.idOf(s);
			if (id.isEmpty() || !ITEM.matcher(id).matches()) continue;
			now.merge(id, s.getCount(), Integer::sum);
		}
		if (!last.isEmpty()) {
			for (Map.Entry<String, Integer> e : now.entrySet()) {
				int gain = e.getValue() - last.getOrDefault(e.getKey(), 0);
				if (gain > 0 && gain < 2000) TRACKER.addItem(e.getKey(), gain);
			}
		}
		last = now;
	}

	/** Time since the chest was first seen near you ({@code 1:05}); powder chests despawn after a while. */
	private static String formatAge(long ms) {
		long s = ms / 1000;
		return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
	}

	private static void scanChests(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		BlockPos c = mc.player.blockPosition();
		java.util.List<BlockPos> found = new java.util.ArrayList<>();
		for (BlockPos p : BlockPos.betweenClosed(c.offset(-CHEST_RADIUS, -20, -CHEST_RADIUS), c.offset(CHEST_RADIUS, 20, CHEST_RADIUS))) {
			if (mc.level.getBlockState(p).is(Blocks.CHEST)) found.add(p.immutable());
		}
		long now = System.currentTimeMillis();
		for (BlockPos p : found) FIRST_SEEN.putIfAbsent(p, now);
		FIRST_SEEN.keySet().retainAll(found);
		chests = found.toArray(new BlockPos[0]);
	}
}
