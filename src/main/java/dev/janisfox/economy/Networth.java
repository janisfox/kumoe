package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.janisfox.price.ItemValue;
import dev.janisfox.price.Prices;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Networth of your own profile: inventory and armor, remembered storage ({@link StorageCache}), purse and bank.
 * Item values use {@link ItemValue}; sack contents use the stored amount times the unit price. Recomputed every
 * few seconds (and when prices change) on the client thread, the HUD only reads the cached strings.
 */
public final class Networth {
	private static final long REFRESH_MS = 5_000;

	private static long lastCompute;
	private static long lastStamp = -1;
	private static List<Component> lines = List.of();
	private static double total;

	private Networth() {}

	static void init() {
		TextHud.of("economy.networth", "Networth", Networth::lines)
			.title("Networth")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.02f, 0.18f)
			.showWhen(() -> ValueSettings.NETWORTH.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	/** Last computed total in coins (0 before the first computation). */
	public static double total() { return total; }

	/** Recomputes the total if it is older than a few seconds or prices changed, and returns it. Client thread. */
	public static double refresh() {
		lines();
		return total;
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		if (now - lastCompute >= REFRESH_MS || Prices.stamp() != lastStamp) {
			lastCompute = now;
			lastStamp = Prices.stamp();
			compute();
		}
		return lines;
	}

	private static void compute() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			lines = List.of();
			return;
		}
		double inv = 0;
		Inventory inventory = mc.player.getInventory();
		for (int i = 0; i < inventory.getContainerSize(); i++) inv += value(inventory.getItem(i));

		double storage = 0, sacks = 0;
		if (ValueSettings.NETWORTH_STORAGE.get()) {
			for (Map.Entry<String, StorageCache.Snapshot> menu : StorageCache.menus().entrySet()) {
				boolean sack = menu.getKey().startsWith("sack:");
				if (sack) {
					for (StorageCache.Entry e : menu.getValue().items) sacks += SackValue.unitPrice(e.id) * e.stored;
				}
			}
			for (StorageCache.Found f : StorageCache.find(s -> true)) {
				if (f.menu().startsWith("sack:")) continue;
				storage += value(f.stack());
			}
		}
		double purse = Math.max(0, PurseTracker.purse());
		double bank = Math.max(0, PurseTracker.bank());
		double sum = inv + storage + sacks + purse + bank;
		total = sum;

		List<Component> out = new ArrayList<>(7);
		out.add(Component.literal("§f" + TextUtil.formatCoins(sum) + " §7coins"));
		if (ValueSettings.NETWORTH_BREAKDOWN.get()) {
			add(out, "Inventory", inv);
			add(out, "Storage", storage);
			add(out, "Sacks", sacks);
			add(out, "Purse", purse);
			add(out, "Bank", bank);
		}
		lines = out;
	}

	private static double value(ItemStack stack) {
		if (stack.isEmpty()) return 0;
		ItemValue.Estimate est = ItemValue.estimate(stack);
		return est == null ? 0 : est.total(ValueSettings.ENABLED);
	}

	private static void add(List<Component> out, String label, double value) {
		if (value > 0) out.add(Component.literal("§7" + label + " §r" + TextUtil.formatCoinsShort(value)));
	}
}
