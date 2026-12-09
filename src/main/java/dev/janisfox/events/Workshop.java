package dev.janisfox.events;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Jerry's Workshop: frozen treasure and gift profit (items that appear in the inventory shortly after the opening
 * message are counted), unique gift counter and the Reindrake alert with a warp key. The key is one player trigger and
 * goes through {@link CommandSender}.
 */
final class Workshop {
	// Example: "You found a Frozen Treasure!" / "FROZEN TREASURE! You found ..."
	private static final Pattern TREASURE = Patterns.compile("events.Workshop.TREASURE", "^(?:.* )?(?:Frozen Treasure|FROZEN TREASURE).*$");
	// Example: "You opened a Gift!" / "GIFT! You received ..." (guessed, not verified)
	private static final Pattern GIFT = Patterns.compile("events.Workshop.GIFT", "^(?:.*)\\b(?:opened|found|received)\\b.*\\b(?:Gift|Present)\\b.*$");
	// Example: "The Reindrake has spawned!" / "WINTER ISLAND The Reindrake has been summoned" (guessed)
	private static final Pattern REINDRAKE = Patterns.compile("events.Workshop.REINDRAKE", "^.*Reindrake.*(?:spawned|summoned|appeared).*$");
	private static final long WINDOW_MS = 8000;

	static final class Data {
		Set<String> uniqueGifts = new TreeSet<>();
	}

	private static ProfitTracker tracker;
	private static DataStore<Data> store;
	private static final Map<String, Integer> LAST = new HashMap<>();
	private static final Map<String, Integer> NOW = new HashMap<>();
	private static long windowUntil;
	private static boolean giftWindow;
	private static boolean primed;
	private static int ticks;

	private Workshop() {}

	static void init() {
		tracker = new ProfitTracker("events_workshop", "Jerry's Workshop", Category.EVENTS);
		store = DataStore.ofProfile("events_workshop", Data.class, Data::new);
		TrackerHud.register(tracker, () -> EventsModule.WORKSHOP.isEnabled() && SkyBlock.isOn(Island.JERRYS_WORKSHOP), 0.01f, 0.35f);

		ChatHooks.onChat(TREASURE, m -> {
			if (!EventsModule.WORKSHOP.isEnabled()) return;
			tracker.addCount("Frozen treasures");
			open(false);
		});
		ChatHooks.onChat(GIFT, m -> {
			if (!EventsModule.WORKSHOP.isEnabled()) return;
			tracker.addCount("Gifts");
			open(true);
		});
		ChatHooks.onChat(REINDRAKE, m -> {
			if (!EventsModule.REINDRAKE.isEnabled()) return;
			Notify.title("Reindrake", "has spawned", true);
		});
		Safe.endTick(Workshop::tick);
	}

	private static void open(boolean gift) {
		windowUntil = System.currentTimeMillis() + WINDOW_MS;
		giftWindow = gift;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		// A key press is the player trigger for the warp.
		while (EventsModule.REINDRAKE_KEY.consumeClick()) {
			if (!EventsModule.REINDRAKE.isEnabled()) continue;
			CommandSender.trigger(() -> CommandSender.send(EventsModule.REINDRAKE_WARP.get()));
		}
		if (++ticks < 10) return;
		ticks = 0;
		if (!EventsModule.WORKSHOP.isEnabled()) {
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
		if (primed && System.currentTimeMillis() < windowUntil) {
			for (Map.Entry<String, Integer> e : NOW.entrySet()) {
				int gained = e.getValue() - LAST.getOrDefault(e.getKey(), 0);
				if (gained <= 0) continue;
				tracker.addItem(e.getKey(), gained);
				if (giftWindow && store.get().uniqueGifts.add(e.getKey())) {
					store.markDirty();
					Notify.chat("New unique gift item: " + e.getKey() + " (" + store.get().uniqueGifts.size() + " unique).");
				}
			}
		}
		LAST.clear();
		LAST.putAll(NOW);
		primed = true;
	}
}
