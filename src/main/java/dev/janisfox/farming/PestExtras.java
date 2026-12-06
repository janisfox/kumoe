package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.price.Prices;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

/**
 * Pest extras on top of {@link PestTracker}: a waypoint group for infested plots, a profit tracker, spray timers, the
 * "too many pests" warning and a price line on bait tooltips. Chat formats are guesses, see the patterns.
 */
final class PestExtras {
	/** Chat: {@code SPRAYONATOR! You sprayed Plot - 4 with Compost!}. */
	private static final Pattern SPRAY = Pattern.compile("SPRAYONATOR! You sprayed Plot - (\\d+) with (.+?)!?");
	/** Chat: {@code You received 3x Mutant Nether Wart for killing a Pest!}. */
	private static final Pattern DROP = Pattern.compile(".*?(?:received|got) (?:(\\d+)x )?(.+?) (?:from|for) (?:killing|squashing) (?:a |an )?.*?[Pp]ests?.*?!?");
	/** Chat: {@code ൠ You killed a Fly!} (also counts squashed pests). */
	private static final Pattern KILL = Pattern.compile("ൠ.*?(?:killed|squashed|defeated) (?:a |an )?(.+?)!?");
	private static final long SPRAY_MS = 30 * 60_000L;

	private static final WaypointGroup GROUP = WaypointGroup.of("farming_pests", "Pests").islands(Island.GARDEN);
	private static final ProfitTracker TRACKER = new ProfitTracker("pests", "Pests", Category.FARMING);
	private static final Map<Integer, long[]> SPRAYS = new ConcurrentHashMap<>(); // plot -> {expiry}
	private static final Map<Integer, String> SPRAY_NAMES = new ConcurrentHashMap<>();
	private static Set<Integer> shownPlots = Set.of();
	private static boolean warned;
	private static List<Component> sprayLines = List.of();
	private static int ticks;

	private PestExtras() {}

	static void init() {
		TrackerHud.register(TRACKER, () -> FarmingConfig.PEST_PROFIT.isEnabled() && SkyBlock.isOn(Island.GARDEN), 0.02f, 0.75f);
		ChatHooks.onChat(DROP, m -> {
			if (!FarmingConfig.PEST_PROFIT.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
			ItemNames.ensureLoaded();
			String name = m.group(2).trim();
			int n = m.group(1) == null ? 1 : (int) TextUtil.parseNumber(m.group(1));
			String id = ItemNames.idOf(name);
			if (id != null) TRACKER.addItem(id, n); else TRACKER.addCount(name, n);
		});
		ChatHooks.onChat(KILL, m -> {
			if (FarmingConfig.PEST_PROFIT.isEnabled() && SkyBlock.isOn(Island.GARDEN)) TRACKER.addCount("Pests killed");
		});
		ChatHooks.onChat(SPRAY, m -> {
			if (!SkyBlock.isOn(Island.GARDEN)) return;
			int plot = Integer.parseInt(m.group(1));
			SPRAYS.put(plot, new long[] {System.currentTimeMillis() + SPRAY_MS});
			SPRAY_NAMES.put(plot, m.group(2));
		});
		TextHud.of("farming.sprays", "Spray timers", () -> sprayLines)
			.title("Sprays")
			.refreshTicks(20)
			.at(0.02f, 0.85f)
			.showWhen(() -> FarmingConfig.PEST_SPRAY.isEnabled() && SkyBlock.isOn(Island.GARDEN) && !sprayLines.isEmpty())
			.register();
		ClientTickEvents.END_CLIENT_TICK.register(PestExtras::tick);
		SkyBlock.onIslandChange(i -> {
			GROUP.clear();
			shownPlots = Set.of();
			warned = false;
		});
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!FarmingConfig.PEST_BAIT.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
			String id = dev.janisfox.item.SkyBlockItem.idOf(stack);
			if (id == null || !id.contains("BAIT")) return;
			Prices.BazaarPrice bz = Prices.bazaar(id);
			if (bz != null && bz.instantBuy() > 0) lines.add(Component.literal("§7Bazaar buy: §6" + TextUtil.formatCoins(bz.instantBuy())));
		});
	}

	/** Called by {@link PestTracker} every half second with the infested plots and the alive count. */
	static void update(List<Integer> infested, int alive) {
		Minecraft mc = Minecraft.getInstance();
		if (FarmingConfig.PEST_FINDER.isEnabled() && mc.player != null) {
			Set<Integer> now = new HashSet<>(infested);
			if (!now.equals(shownPlots)) {
				GROUP.clear();
				int y = mc.player.blockPosition().getY();
				for (int plot : infested) {
					AABB b = GardenPlots.bounds(plot);
					if (b == null) continue;
					GROUP.add("Plot " + plot, (int) ((b.minX + b.maxX) / 2), y, (int) ((b.minZ + b.maxZ) / 2), 0xFFEF4444);
				}
				shownPlots = now;
			}
		} else if (!shownPlots.isEmpty()) {
			GROUP.clear();
			shownPlots = Set.of();
		}
		if (FarmingConfig.PEST_WARN.isEnabled()) {
			int at = FarmingConfig.PEST_WARN_AT.get();
			if (alive >= at && !warned) {
				warned = true;
				Notify.title("Pests: " + alive, "Crops stop growing at " + at + "+ pests", true);
			} else if (alive < at) {
				warned = false;
			}
		}
	}

	private static void tick(Minecraft mc) {
		if (++ticks % 20 != 0 || !FarmingConfig.PEST_SPRAY.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>();
		SPRAYS.entrySet().removeIf(e -> e.getValue()[0] <= now);
		for (var e : new java.util.TreeMap<>(SPRAYS).entrySet()) {
			long s = (e.getValue()[0] - now) / 1000;
			out.add(Component.literal("§7Plot " + e.getKey() + " §f" + SPRAY_NAMES.getOrDefault(e.getKey(), "?") + " §a" + s / 60 + ":" + String.format("%02d", s % 60)));
		}
		sprayLines = out;
	}
}
