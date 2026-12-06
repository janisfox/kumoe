package dev.janisfox.fishing;

import java.util.HashMap;
import java.util.Map;

import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Fishing profit tracker. Items are noticed by comparing the inventory every half second: while a bobber was out in the
 * last {@value #WINDOW_SECONDS} seconds, every SkyBlock item that grew counts as a catch. Catches of sea creatures are
 * counted as counters. Display only.
 */
final class FishingProfit {
	private static final int WINDOW_SECONDS = 45;

	private static ProfitTracker tracker;
	private static final Map<String, Integer> LAST = new HashMap<>();
	private static final Map<String, Integer> NOW = new HashMap<>();
	private static long fishingUntil;
	private static int ticks;
	private static boolean primed;

	private FishingProfit() {}

	static void init() {
		tracker = new ProfitTracker("fishing", "Fishing", Category.FISHING);
		TrackerHud.register(tracker, FishingModule.PROFIT::isEnabled, 0.01f, 0.2f);
		ClientTickEvents.END_CLIENT_TICK.register(FishingProfit::tick);
	}

	static void reset() {
		if (tracker != null) tracker.resetSession();
	}

	static void onCatch(String creature, int n) {
		if (tracker != null && FishingModule.PROFIT.isEnabled()) tracker.addCount(creature, n);
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		if (mc.player.fishing != null) fishingUntil = System.currentTimeMillis() + WINDOW_SECONDS * 1000L;
		if (++ticks < 10) return;
		ticks = 0;
		if (!FishingModule.PROFIT.isEnabled()) {
			LAST.clear();
			primed = false;
			return;
		}
		NOW.clear();
		for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) continue;
			String id = SkyBlockItem.idOf(stack);
			if (!id.isEmpty()) NOW.merge(id, stack.getCount(), Integer::sum);
		}
		if (primed && System.currentTimeMillis() < fishingUntil) {
			for (Map.Entry<String, Integer> e : NOW.entrySet()) {
				int gained = e.getValue() - LAST.getOrDefault(e.getKey(), 0);
				if (gained > 0) tracker.addItem(e.getKey(), gained);
			}
		}
		LAST.clear();
		LAST.putAll(NOW);
		primed = true;
	}
}
