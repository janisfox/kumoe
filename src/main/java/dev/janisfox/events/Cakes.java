package dev.janisfox.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * New Year cake tracker. Reads the cakes out of the {@link StorageCache} (open the storage menus once so they are
 * cached) by their name, {@code New Year Cake (Year 400)}, and lists the years you are missing. Price APIs do not price
 * cakes per year, so the cheapest missing years come from Auction House listings seen in game ({@link CakePrices}):
 * search "New Year Cake" in the Auction House and page through the results.
 */
final class Cakes {
	// Example item name: "New Year Cake (Year 400)"
	private static final Pattern CAKE = Patterns.compile("events.Cakes.CAKE", "New Year Cake \\(Year (\\d+)\\)");
	// Example lore of an Auction House listing: "Buy it now: 45,000 coins"
	private static final Pattern BIN = Patterns.compile("events.Cakes.BIN", "^Buy it now: ([\\d,]+) coins$");
	private static final int SHOWN = 8;

	private static final DataStore<CakePrices.Book> PRICES = DataStore.of("cake_prices", CakePrices.Book.class, CakePrices.Book::new);
	private static int ticks;

	private Cakes() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < 10) return;
			ticks = 0;
			if (EventsModule.CAKES.isEnabled() && mc.gui.screen() instanceof AbstractContainerScreen<?> screen
				&& ContainerHooks.title(screen).toLowerCase(Locale.ROOT).contains("auction")) {
				scan(screen);
			}
		});
		KumoeCommands.sub(() -> ClientCommands.literal("cakes").executes(ctx -> {
			if (!EventsModule.CAKES.isEnabled()) {
				Notify.chat("The cake tracker is off.");
				return Command.SINGLE_SUCCESS;
			}
			Set<Integer> owned = owned();
			int current = SkyBlockCalendar.now().year();
			List<Integer> missing = new ArrayList<>();
			for (int y = current; y >= 1 && missing.size() < 12; y--) if (!owned.contains(y)) missing.add(y);
			Notify.chat("New Year cakes in cached storage: " + owned.size() + (owned.isEmpty() ? " (open your storage menus to cache them)" : "") + ".");
			if (!missing.isEmpty()) Notify.chat("Latest missing years: " + missing + ".");
			List<CakePrices.Offer> offers = CakePrices.cheapestMissing(PRICES.get(), owned, System.currentTimeMillis());
			if (offers.isEmpty()) {
				Notify.chat("No cake prices yet: search \"New Year Cake\" in the Auction House and page through it.");
			} else {
				StringBuilder sb = new StringBuilder("Cheapest missing in the Auction House (last 3 days): ");
				for (int i = 0; i < Math.min(SHOWN, offers.size()); i++) {
					CakePrices.Offer o = offers.get(i);
					if (i > 0) sb.append(", ");
					sb.append("Year ").append(o.year()).append(" §6").append(TextUtil.formatCoinsShort(o.price())).append("§r");
				}
				Notify.chat(sb.append('.').toString());
			}
			long now = System.currentTimeMillis();
			long year400 = SkyBlockCalendar.startOf(400, SkyBlockCalendar.Month.EARLY_SPRING, 1);
			if (year400 > now) Notify.chat("Year 400 starts in " + EventsUtil.clock(year400 - now) + ".");
			else if (!owned.contains(400)) Notify.chat("You are missing the Year 400 cake.");
			return Command.SINGLE_SUCCESS;
		}));
	}

	/** Records the BIN price of every cake listing in an Auction House menu. */
	private static void scan(AbstractContainerScreen<?> screen) {
		long now = System.currentTimeMillis();
		boolean changed = false;
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			Matcher year = CAKE.matcher(EventsUtil.name(stack));
			if (!year.find()) continue;
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				Matcher m = BIN.matcher(TextUtil.strip(line.getString()).trim());
				if (!m.matches()) continue;
				double price = TextUtil.parseNumber(m.group(1));
				changed |= CakePrices.record(PRICES.get(), Integer.parseInt(year.group(1)), price, now);
				break;
			}
		}
		if (changed) PRICES.markDirty();
	}

	static Set<Integer> owned() {
		Set<Integer> years = new TreeSet<>();
		for (StorageCache.Found f : StorageCache.find(s -> !s.isEmpty() && EventsUtil.name(s).contains("New Year Cake"))) {
			Matcher m = CAKE.matcher(EventsUtil.name(f.stack()));
			if (m.find()) years.add(Integer.parseInt(m.group(1)));
		}
		return years;
	}
}
