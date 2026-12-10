package dev.janisfox.misc;

import java.lang.reflect.Type;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.reflect.TypeToken;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Measured minion profit, shown above the minion menu: the market value of what the minion put into its storage
 * between your looks, per hour, minus the fuel's cost per hour. Built for Inferno minions, whose output depends on
 * fuel and rare drops, and works for every minion. See {@link MinionTrack} for what is counted.
 *
 * <p>The menu layout is the standard minion menu, written from memory: storage in columns 4 to 8 of rows 3 to 5,
 * fuel and upgrades in the columns left of it. Fuel is recognized by its "Minion Fuel" lore line, verified against
 * the item repo.
 */
final class MinionProfit {
	private static final Type MAP = new TypeToken<Map<String, MinionTrack>>() {}.getType();
	private static final DataStore<Map<String, MinionTrack>> STORE = DataStore.ofProfile("minion_profit", MAP, HashMap::new);
	/** Ticks to wait after the menu opens, so its items have arrived. */
	private static final int SETTLE_TICKS = 20;

	private static AbstractContainerScreen<?> screen;
	private static String key;
	private static int openTicks;
	private static int ticks;
	private static String line = "";

	private MinionProfit() {}

	static void init() {
		Safe.endTick(MinionProfit::tick);
		ContainerHooks.onRender((s, g, mx, my) -> {
			if (line.isEmpty() || s != screen) return;
			g.text(Minecraft.getInstance().font, line, ContainerHooks.left(s), ContainerHooks.top(s) - 11, Theme.current.text(), true);
		});
	}

	private static void tick(Minecraft mc) {
		AbstractContainerScreen<?> s = mc.gui.screen() instanceof AbstractContainerScreen<?> c ? c : null;
		if (s == null || !MiscModule.MINION_PROFIT.isEnabled() || !SkyBlock.isOn(Island.PRIVATE_ISLAND)
			|| !Minions.isMinionMenu(MiscUtil.title(s))) {
			screen = null;
			line = "";
			return;
		}
		if (s != screen) {
			screen = s;
			key = Minions.openedKey();
			openTicks = 0;
			line = "";
		}
		if (key == null || ++openTicks < SETTLE_TICKS || ++ticks < 10) return;
		ticks = 0;
		observe(s);
	}

	private static void observe(AbstractContainerScreen<?> s) {
		Map<String, Integer> counts = new HashMap<>();
		boolean full = true;
		boolean any = false;
		ItemStack fuel = ItemStack.EMPTY;
		for (Slot slot : ContainerHooks.containerSlots(s)) {
			int i = slot.getContainerSlot();
			int row = i / 9, col = i % 9;
			ItemStack stack = slot.getItem();
			if (row >= 2 && row <= 4 && col >= 3 && col <= 7) {
				if (stack.isEmpty()) {
					full = false;
					continue;
				}
				if (MiscUtil.isPane(stack)) continue; // locked slot
				String id = idOf(stack);
				if (id.isEmpty()) continue;
				counts.merge(id, stack.getCount(), Integer::sum);
				any = true;
			} else if (col <= 2 && !stack.isEmpty() && isFuel(stack)) {
				fuel = stack;
			}
		}
		if (!any && full) return; // menu not filled yet
		String k = key;
		boolean isFull = full;
		long now = System.currentTimeMillis();
		STORE.edit(m -> m.computeIfAbsent(k, x -> new MinionTrack()).observe(counts, isFull, now));
		line = describe(STORE.get().get(k), fuel);
	}

	private static String describe(MinionTrack t, ItemStack fuel) {
		if (t == null || t.hours() < MinionTrack.MIN_HOURS) {
			return "§7Minion profit: §8measuring (" + String.format("%.1f", t == null ? 0 : t.hours()) + " of "
				+ (int) MinionTrack.MIN_HOURS + " h). Open this minion again later.";
		}
		double gross = t.valuePerHour(MinionProfit::sellPrice);
		double fuelCost = fuel.isEmpty() ? 0 : MinionTrack.fuelPerHour(MinionTrack.fuelHours(MiscUtil.lore(fuel)), buyPrice(fuel));
		StringBuilder out = new StringBuilder("§7Measured over " + String.format("%.0f", t.hours()) + " h: §6"
			+ TextUtil.formatCoinsShort(gross) + "/h");
		if (fuelCost < 0) return out.append(" §7· fuel price §8unknown").toString();
		if (fuelCost > 0) out.append(" §7· fuel §c-").append(TextUtil.formatCoinsShort(fuelCost)).append("/h");
		double net = gross - fuelCost;
		return out.append(" §7· profit ").append(net >= 0 ? "§a" : "§c").append(TextUtil.formatCoinsShort(net))
			.append("/h §8(").append(TextUtil.formatCoinsShort(net * 24)).append("/day)").toString();
	}

	private static boolean isFuel(ItemStack stack) {
		List<String> lore = MiscUtil.lore(stack);
		return !lore.isEmpty() && "Minion Fuel".equals(lore.get(0).trim());
	}

	private static String idOf(ItemStack stack) {
		String id = SkyBlockItem.idOf(stack);
		if (!id.isEmpty()) return id;
		RepoItems.Item item = RepoItems.byName(MiscUtil.name(stack));
		return item == null ? "" : item.id();
	}

	/** What a produced item sells for now: Bazaar instant sell, else lowest BIN, else NPC price. */
	private static double sellPrice(String id) {
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz != null && bz.instantSell() > 0) return bz.instantSell();
		Double bin = Prices.lowestBin(id);
		if (bin != null && bin > 0) return bin;
		Double npc = Prices.npcSell(id);
		return npc == null ? 0 : npc;
	}

	/** What one more of this fuel costs: Bazaar instant buy, else lowest BIN; 0 when unknown. */
	private static double buyPrice(ItemStack fuel) {
		PriceKeys keys = PriceKeys.of(fuel);
		if (keys == null) return 0;
		Prices.BazaarPrice bz = keys.bazaar() == null ? null : Prices.bazaar(keys.bazaar());
		if (bz != null && bz.instantBuy() > 0) return bz.instantBuy();
		Double bin = keys.auction() == null ? null : Prices.lowestBin(keys.auction());
		return bin == null ? 0 : bin;
	}
}
