package dev.janisfox.events;

import java.util.List;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.misc.GeorgePrices;
import dev.janisfox.price.ItemValue;
import dev.janisfox.repo.KumoeData;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * In the Dark Auction, adds the item's minimum bid next to its market value to its tooltip, so you can see before
 * bidding how much room there is ({@code data/events/dark_auction.json}).
 */
final class DarkAuctionItems {
	private static List<DarkAuctionData.Entry> entries = List.of();

	private DarkAuctionItems() {}

	static void init() {
		KumoeData.json("events/dark_auction.json", json -> entries = DarkAuctionData.parse(json));
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!EventsModule.DA_ITEMS.isEnabled() || entries.isEmpty() || lines.isEmpty() || !SkyBlock.isOn(Island.DARK_AUCTION)) return;
			SkyBlockItem item = SkyBlockItem.of(stack);
			if (item == null) return;
			String name = TextUtil.strip(lines.getFirst().getString()).strip();
			DarkAuctionData.Entry e = DarkAuctionData.find(entries, name, GeorgePrices.petName(name), item.rarity().name(), item.enchants());
			if (e == null) return;
			lines.add(Component.literal("§7Dark Auction minimum bid: §6" + TextUtil.formatCoinsShort(e.minBid())));
			ItemValue.Estimate estimate = ItemValue.estimate(stack);
			double value = estimate == null ? 0 : estimate.total();
			if (value > 0) {
				double room = value - e.minBid();
				lines.add(Component.literal("§7Market value ~§6" + TextUtil.formatCoinsShort(value)
					+ (room > 0 ? " §a(+" + TextUtil.formatCoinsShort(room) + " at the minimum)" : " §c(below the minimum bid)")));
			}
		});
	}
}
