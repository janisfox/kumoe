package dev.janisfox.market;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.Locale;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.module.Module;
import dev.janisfox.price.PriceKeys;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Entry point of the Bazaar and auction house (W5) workstream: order tracker ({@link OrderTracker}), flip helper
 * ({@link Flips}, {@link FlipTooltip}, {@code /kumoe flips}), AH deal overlay ({@link AuctionHelper}) and
 * {@code /kumoe price [item]} ({@link PriceScreen}).
 */
public final class MarketModule implements Module {
	@Override
	public void init() {
		MarketSettings.init();
		BazaarData.init();
		OrderTracker.init();
		FlipTooltip.init();
		AuctionHelper.init();
		MarketGuard.init();
		TradeValue.init();
		BazaarExtras.init();
		AhExtras.init();
		SignComplete.init();
		NpcShop.init();
		PriceWatch.init();
		CurrencyShops.init();
		AuctionTotals.init();

		KumoeCommands.sub(() -> literal("flips").executes(ctx -> {
			KumoeClient.openScreen(new FlipsScreen(null));
			return Command.SINGLE_SUCCESS;
		})
			.then(literal("bazaar").executes(ctx -> {
				KumoeClient.openScreen(new FlipsScreen(null));
				return Command.SINGLE_SUCCESS;
			}))
			.then(literal("craft").executes(ctx -> recipeFlips(RecipeFlips.Mode.CRAFT)))
			.then(literal("forge").executes(ctx -> recipeFlips(RecipeFlips.Mode.FORGE)))
			.then(literal("npc").executes(ctx -> recipeFlips(RecipeFlips.Mode.NPC)))
			.then(literal("kat").executes(ctx -> recipeFlips(RecipeFlips.Mode.KAT)))
			.then(literal("ah").executes(ctx -> recipeFlips(RecipeFlips.Mode.AUCTION))));
		KumoeCommands.sub(() -> literal("price")
			.executes(MarketModule::priceHeld)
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
				.executes(ctx -> priceOf(ctx, StringArgumentType.getString(ctx, "item")))));
	}

	private static int recipeFlips(RecipeFlips.Mode mode) {
		KumoeClient.openScreen(new RecipeFlipsScreen(mode, null));
		return Command.SINGLE_SUCCESS;
	}

	private static int priceHeld(CommandContext<FabricClientCommandSource> ctx) {
		ItemStack held = ctx.getSource().getPlayer().getMainHandItem();
		PriceKeys keys = PriceKeys.of(held);
		if (keys == null) {
			ctx.getSource().sendError(Component.literal("[Kumoe] Hold a SkyBlock item or give an item id."));
			return 0;
		}
		if (BazaarData.get(keys.bazaar()) != null) KumoeClient.openScreen(new PriceScreen(keys.bazaar(), true, null));
		else KumoeClient.openScreen(new PriceScreen(keys.auction(), false, null));
		return Command.SINGLE_SUCCESS;
	}

	private static int priceOf(CommandContext<FabricClientCommandSource> ctx, String input) {
		BazaarData.refresh(false);
		String raw = input.trim();
		String key = raw.toUpperCase(Locale.ROOT).replace(' ', '_');
		if (BazaarData.get(key) != null) {
			KumoeClient.openScreen(new PriceScreen(key, true, null));
			return Command.SINGLE_SUCCESS;
		}
		String byName = BazaarData.idForName(raw);
		if (byName != null) {
			KumoeClient.openScreen(new PriceScreen(byName, true, null));
			return Command.SINGLE_SUCCESS;
		}
		// Not a known Bazaar product: treat it as a lowest BIN key / auction item tag.
		KumoeClient.openScreen(new PriceScreen(raw.toUpperCase(Locale.ROOT).replace(' ', '_'), false, null));
		return Command.SINGLE_SUCCESS;
	}
}
