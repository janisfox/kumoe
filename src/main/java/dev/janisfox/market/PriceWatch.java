package dev.janisfox.market;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.SoundSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.Prices;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;

/**
 * Price watchlist: {@code /kumoe watch above|below <price> <item>} adds an alert that fires once when the item's price
 * crosses the threshold (Bazaar instant buy price, or lowest BIN for auction items), and again only after it went back.
 * Checked after every Bazaar refresh and whenever the auction prices change.
 */
public final class PriceWatch {
	public static final Feature WATCH = Features.register(new Feature("market.watch", Category.BAZAAR_AH, "Price watchlist")
		.description("Alerts when a watched item's price goes above or below your threshold. Add items with /kumoe watch above|below <price> <item>, list them with /kumoe watch."));
	public static final SoundSetting SOUND = Settings.register(
		new SoundSetting("market.watch.sound", Category.BAZAAR_AH, "Alert sound", "minecraft:block.note_block.pling", 70).parent(WATCH));

	/** One watched price. {@code fired} is true while the condition holds, so each crossing alerts once. */
	public static final class Watch {
		public String key = "";
		public boolean bazaar;
		public boolean above;
		public double price;
		public boolean fired;
	}

	private static final DataStore<List<Watch>> STORE =
		DataStore.of("price_watch", new TypeToken<List<Watch>>() {}.getType(), ArrayList::new);
	private static final int CHECK_TICKS = 100;

	private static long seenPrices = -1;
	private static int ticks;

	private PriceWatch() {}

	static void init() {
		BazaarData.onRefresh(PriceWatch::check);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < CHECK_TICKS) return;
			ticks = 0;
			if (!active() || !SkyBlock.onHypixel()) return;
			BazaarData.refresh(false);
			if (hasAuctionWatch()) Prices.refresh(false);
			if (Prices.stamp() != seenPrices) {
				seenPrices = Prices.stamp();
				check();
			}
		});
		KumoeCommands.sub(PriceWatch::command);
	}

	/** Whether the Bazaar needs fetching for the watchlist. */
	static boolean active() {
		return WATCH.isEnabled() && !STORE.get().isEmpty();
	}

	private static boolean hasAuctionWatch() {
		for (Watch w : STORE.get()) if (!w.bazaar) return true;
		return false;
	}

	// ---------------------------------------------------------------- checking

	private static void check() {
		if (!WATCH.isEnabled()) return;
		boolean changed = false;
		for (Watch w : STORE.get()) {
			double now = price(w);
			if (now <= 0) continue;
			boolean hit = w.above ? now >= w.price : now <= w.price;
			if (hit && !w.fired) {
				w.fired = true;
				changed = true;
				String name = name(w);
				String body = name + " is " + (w.above ? "above " : "below ") + TextUtil.formatCoinsShort(w.price)
					+ ": " + TextUtil.formatCoinsShort(now);
				Notify.toast("Price alert", body, SOUND);
				Notify.chat(Component.literal("§ePrice alert: §f" + body));
			} else if (!hit && w.fired) {
				w.fired = false;
				changed = true;
			}
		}
		if (changed) STORE.markDirty();
	}

	private static double price(Watch w) {
		if (w.bazaar) {
			BazaarData.Product p = BazaarData.get(w.key);
			return p == null ? 0 : p.instantBuy();
		}
		Double bin = Prices.lowestBin(w.key);
		return bin == null ? 0 : bin;
	}

	private static String name(Watch w) {
		return w.bazaar ? BazaarData.displayName(w.key) : BazaarData.prettify(w.key);
	}

	// ---------------------------------------------------------------- command

	private static LiteralArgumentBuilder<FabricClientCommandSource> command() {
		return literal("watch")
			.executes(PriceWatch::list)
			.then(literal("list").executes(PriceWatch::list))
			.then(literal("clear").executes(ctx -> {
				STORE.edit(List::clear);
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Watchlist cleared."));
				return Command.SINGLE_SUCCESS;
			}))
			.then(literal("remove").then(argument("number", IntegerArgumentType.integer(1)).executes(ctx -> {
				int n = IntegerArgumentType.getInteger(ctx, "number");
				List<Watch> list = STORE.get();
				if (n > list.size()) {
					ctx.getSource().sendError(Component.literal("[Kumoe] No watch #" + n + "."));
					return 0;
				}
				Watch removed = list.remove(n - 1);
				STORE.markDirty();
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Removed " + name(removed) + "."));
				return Command.SINGLE_SUCCESS;
			})))
			.then(add("above", true))
			.then(add("below", false));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> add(String word, boolean above) {
		return literal(word).then(argument("price", StringArgumentType.word())
			.then(argument("item", StringArgumentType.greedyString())
				.suggests((ctx, builder) -> {
					BazaarData.preload();
					String rem = builder.getRemaining().toUpperCase(Locale.ROOT);
					int n = 0;
					for (String k : BazaarData.completionKeys()) {
						if (k.startsWith(rem)) {
							builder.suggest(k);
							if (++n >= 60) break;
						}
					}
					return builder.buildFuture();
				})
				.executes(ctx -> addWatch(ctx, above))));
	}

	private static int addWatch(CommandContext<FabricClientCommandSource> ctx, boolean above) {
		double price = TextUtil.parseNumber(StringArgumentType.getString(ctx, "price"));
		if (Double.isNaN(price) || price <= 0) {
			ctx.getSource().sendError(Component.literal("[Kumoe] Give a price like 1.5m or 250k."));
			return 0;
		}
		String raw = StringArgumentType.getString(ctx, "item").trim();
		String key = raw.toUpperCase(Locale.ROOT).replace(' ', '_');
		boolean bazaar = BazaarData.get(key) != null;
		if (!bazaar) {
			String byName = BazaarData.idForName(raw);
			if (byName != null) {
				key = byName;
				bazaar = true;
			}
		}
		Watch w = new Watch();
		w.key = key;
		w.bazaar = bazaar;
		w.above = above;
		w.price = price;
		w.fired = false;
		STORE.edit(list -> list.add(w));
		if (!WATCH.isEnabled()) WATCH.setEnabled(true);
		ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Watching §f" + name(w) + " §7(" + (bazaar ? "Bazaar" : "lowest BIN")
			+ ") " + (above ? "above " : "below ") + "§e" + TextUtil.formatCoinsShort(price)));
		BazaarData.refresh(false);
		return Command.SINGLE_SUCCESS;
	}

	private static int list(CommandContext<FabricClientCommandSource> ctx) {
		List<Watch> list = STORE.get();
		if (list.isEmpty()) {
			ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7No watched prices. Add one with §f/kumoe watch above|below <price> <item>§7."));
			return Command.SINGLE_SUCCESS;
		}
		ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Watched prices:"));
		for (int i = 0; i < list.size(); i++) {
			Watch w = list.get(i);
			double now = price(w);
			ctx.getSource().sendFeedback(Component.literal("§7" + (i + 1) + ". §f" + name(w) + " §7" + (w.above ? "above " : "below ")
				+ "§e" + TextUtil.formatCoinsShort(w.price) + " §7now " + (now > 0 ? TextUtil.formatCoinsShort(now) : "?")
				+ (w.fired ? " §a(reached)" : "")));
		}
		ctx.getSource().sendFeedback(Component.literal("§7Remove one with §f/kumoe watch remove <number>§7."));
		return Command.SINGLE_SUCCESS;
	}
}
