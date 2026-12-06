package dev.janisfox.farming;

import java.time.Duration;
import java.util.List;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Crops per hour, coins per hour and blocks per second while farming in the Garden.
 *
 * <p><b>Crops/hour</b> come from the held tool's counters: {@code farmed_cultivating} (Cultivating enchant) and
 * {@code mined_crops} (crop counter), both in the item's SkyBlock attributes. The counter is diffed every tick; a
 * different tool uuid or counter resets the baseline so swapping tools doesn't count as a jump. Counters only update
 * when Hypixel refreshes the held item, so the rate is smooth over seconds, not per block.
 *
 * <p><b>Blocks per second</b> are counted client side: {@code ClientLevelMixin} reports every block that changes
 * from a crop block to air within 8 blocks of the player while a farming tool is held. Timestamps go in a ring
 * buffer and the BPS is the number of breaks within the configured window divided by the window. If no tool counter
 * has moved for 15 s while blocks are breaking, each broken block counts as one crop instead.
 */
public final class CropTracker {
	private static final int RING = 512;
	private static final double REACH = 8;
	private static final long NBT_ACTIVE_NANOS = 15_000_000_000L;

	private static final RateTracker RATE = new RateTracker(Duration.ofSeconds(10));
	private static final long[] BREAKS = new long[RING];
	private static int breakHead;
	private static int breakCount;

	private static String toolKey = "";
	private static long lastCounter = -1;
	private static long lastNbtGain;
	private static Crops crop;
	private static Crops blockCrop;
	private static boolean holdingTool;
	private static double bps;
	private static double cropValue;
	private static List<Component> lines = List.of();

	/** Best crops per hour reached per crop (name of {@link Crops}), shown by the garden info HUD. */
	public static final class Best {
		public java.util.Map<String, Double> perHour = new java.util.HashMap<>();
	}

	private static final dev.janisfox.util.DataStore<Best> BEST = dev.janisfox.util.DataStore.of("garden_best", Best.class, Best::new);
	private static long lastBlockBreak;

	private CropTracker() {}

	/** The crop currently farmed (from the tool, else from the last broken block), or null. */
	static Crops currentCrop() {
		return crop != null ? crop : blockCrop;
	}

	/** True while a farming tool is held. */
	static boolean isHoldingTool() { return holdingTool; }

	/** Nanos since the last crop block broke near the player (large when none did). */
	static long sinceLastBreak() { return lastBlockBreak == 0 ? Long.MAX_VALUE : System.nanoTime() - lastBlockBreak; }

	/** Best recorded crops/hour for a crop, 0 if none. */
	static double best(Crops c) { return BEST.get().perHour.getOrDefault(c.name(), 0.0); }

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(CropTracker::tick);
		TextHud.of("farming.crops", "Crops per hour", () -> lines)
			.title("Farming")
			.refreshTicks(5)
			.at(0.02f, 0.45f)
			.showWhen(() -> FarmingConfig.CROPS.isEnabled() && SkyBlock.isOn(Island.GARDEN))
			.register();
	}

	public static void reset() {
		RATE.reset();
		breakCount = 0;
		lines = List.of();
	}

	/** Called by the level mixin when a crop block turned into air near the player. */
	public static void onCropBroken(Crops broken, double distanceSq) {
		if (!holdingTool || !FarmingConfig.CROPS.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		if (distanceSq > REACH * REACH) return;
		blockCrop = broken;
		lastBlockBreak = System.nanoTime();
		BREAKS[breakHead] = System.nanoTime();
		breakHead = (breakHead + 1) % RING;
		if (breakCount < RING) breakCount++;
		if (System.nanoTime() - lastNbtGain > NBT_ACTIVE_NANOS) RATE.add(1);
	}

	private static void tick(Minecraft mc) {
		LocalPlayer player = mc.player;
		if (player == null || !FarmingConfig.CROPS.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) {
			holdingTool = false;
			return;
		}
		readTool(player.getMainHandItem());
		updateBps();
		rebuild();
	}

	private static void readTool(ItemStack stack) {
		CompoundTag tag = SkyBlockItem.attributes(stack);
		holdingTool = false;
		if (tag == null) return;
		String id = tag.getStringOr("id", "");
		boolean hasCounter = tag.contains("farmed_cultivating") || tag.contains("mined_crops");
		Crops byTool = Crops.ofTool(id);
		if (!hasCounter && byTool == null) return;
		holdingTool = true;
		if (byTool != null) crop = byTool;

		long counter = Math.max(counter(tag, "farmed_cultivating"), counter(tag, "mined_crops"));
		String key = tag.getStringOr("uuid", id);
		if (!key.equals(toolKey) || counter < lastCounter) {
			toolKey = key;
			lastCounter = counter;
			return;
		}
		long delta = counter - lastCounter;
		lastCounter = counter;
		// Guard against an absurd jump (item replaced by a different one with the same uuid).
		if (delta > 0 && delta < 100_000) {
			RATE.add(delta);
			lastNbtGain = System.nanoTime();
		}
	}

	private static long counter(CompoundTag tag, String key) {
		if (!tag.contains(key)) return 0;
		return tag.getLong(key).orElseGet(() -> (long) tag.getDoubleOr(key, 0));
	}

	private static void updateBps() {
		long window = FarmingConfig.BPS_WINDOW.get() * 1_000_000_000L;
		long now = System.nanoTime();
		int n = 0;
		for (int i = 0; i < breakCount; i++) {
			long t = BREAKS[(breakHead - 1 - i + RING * 2) % RING];
			if (now - t > window) break;
			n++;
		}
		bps = n / (window / 1e9);
	}

	private static void rebuild() {
		if (!RATE.isStarted()) {
			lines = List.of();
			return;
		}
		Crops shown = crop != null ? crop : blockCrop;
		cropValue = shown == null ? 0 : shown.value(FarmingConfig.PRICE_MODE.get());
		double perHour = RATE.perHour();
		if (shown != null && !RATE.isPaused() && RATE.total() > 500 && perHour > best(shown)) {
			String key = shown.name();
			double ph = perHour;
			BEST.edit(d -> d.perHour.put(key, ph));
		}
		String status = RATE.isPaused() ? " §8(paused)" : "";
		lines = List.of(
			Component.literal("§7Crop: §f" + (shown == null ? "?" : shown.displayName) + status),
			Component.literal("§7Crops/h: §f" + TextUtil.formatCoinsShort(perHour)),
			Component.literal("§7Coins/h: §6" + TextUtil.formatCoinsShort(perHour * cropValue)),
			Component.literal("§7BPS: §f" + String.format("%.1f", bps)),
			Component.literal("§7Total: §f" + TextUtil.formatCoinsShort(RATE.total())));
	}
}
