package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.price.Prices;
import dev.janisfox.price.Recipes;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Garden visitor helper. The visitor's menu is titled with the visitor's name; its "Accept Offer" item has lore like
 * <pre>
 * Items Required:
 *  Enchanted Hay Bale x12
 *  Wheat x3
 * Rewards:
 *  +20 Copper
 *  +1 Garden Experience
 *  Overgrown Grass
 * </pre>
 * Required items are costed with {@link Recipes#buyPrice} (Bazaar instant buy, else lowest BIN, else NPC shop) and
 * {@link Recipes#craftCost} as the last resort; names are mapped to ids by {@link ItemNames}. Rewards: Copper at the
 * configured coins-per-copper, item rewards at their sell value (Bazaar instant sell, lowest BIN, NPC), XP ignored.
 * The last request of every visitor is cached in a {@link DataStore} for the waiting-visitors HUD (a returning visitor
 * asks for different items, so the HUD cost is "last known").
 */
public final class VisitorHelper {
	/** Lore line {@code Items Required:}. */
	private static final String REQUIRED = "Items Required:";
	private static final String REWARDS = "Rewards:";
	/** {@code Enchanted Hay Bale x12} or just {@code Wheat}. */
	private static final Pattern REQ_LINE = Pattern.compile("^(.+?)(?: x([\\d,]+))?$");
	/** {@code +20 Copper}, {@code +1 Garden Experience}, {@code 2x Overgrown Grass}. */
	private static final Pattern REW_LINE = Pattern.compile("^\\+?([\\d,]+)x? (.+)$");
	/** Tab list: {@code Visitors: (3)}. */
	private static final Pattern TAB_VISITORS = Pattern.compile("^\\s*Visitors: \\((\\d+)\\)");

	/** One required item (display name and count). */
	public static final class Req {
		public String name = "";
		public int count = 1;
		Req() {}
		Req(String name, int count) { this.name = name; this.count = count; }
		@Override public boolean equals(Object o) { return o instanceof Req r && r.name.equals(name) && r.count == count; }
		@Override public int hashCode() { return Objects.hash(name, count); }
	}

	/** Cached last request of a visitor. */
	public static final class Request {
		public List<Req> items = new ArrayList<>();
		public long copper;
	}

	public static final class Data {
		public Map<String, Request> visitors = new java.util.HashMap<>();
	}

	/** Result of analyzing an Accept Offer stack. */
	private record Analysis(List<Req> items, long copper, List<Req> rewardItems, double cost, int unknownCost,
			double rewardValue, int unknownReward, Object source, long stamp) {
		double profit() { return rewardValue - cost; }
	}

	private static final DataStore<Data> STORE = DataStore.of("garden_visitors", Data.class, Data::new);
	private static Analysis cached;
	private static List<Component> panel = List.of();
	private static List<Component> hud = List.of();
	private static int hudTicks;

	private VisitorHelper() {}

	static void init() {
		ContainerHooks.onRender(VisitorHelper::renderPanel);
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!isOffer(stack) || !FarmingConfig.VISITORS.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
			Analysis a = analyze(stack);
			if (a == null) return;
			lines.add(Component.empty());
			for (Component c : summary(a)) lines.add(c);
		});
		TextHud.of("farming.visitors", "Visitors", () -> hud)
			.title("Visitors")
			.refreshTicks(20)
			.at(0.02f, 0.25f)
			.showWhen(() -> FarmingConfig.VISITOR_HUD.isEnabled() && SkyBlock.isOn(Island.GARDEN))
			.register();
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!FarmingConfig.VISITOR_HUD.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
			if (++hudTicks % 20 == 0) rebuildHud();
		});
	}

	private static boolean isOffer(ItemStack stack) {
		return !stack.isEmpty() && "Accept Offer".equals(TextUtil.clean(stack.getHoverName().getString()));
	}

	// ---------------------------------------------------------------- analysis

	private static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (Component c : lore.lines()) out.add(TextUtil.clean(c.getString()));
		return out;
	}

	private static Analysis analyze(ItemStack stack) {
		ItemLore loreComp = stack.get(DataComponents.LORE);
		if (loreComp == null) return null;
		Analysis c = cached;
		if (c != null && c.source == loreComp && c.stamp == Prices.stamp()) return c;
		ItemNames.ensureLoaded();

		List<Req> items = new ArrayList<>();
		List<Req> rewards = new ArrayList<>();
		long copper = 0;
		int mode = 0;
		for (String line : lore(stack)) {
			if (line.isEmpty()) { mode = 0; continue; }
			if (line.equals(REQUIRED)) { mode = 1; continue; }
			if (line.equals(REWARDS)) { mode = 2; continue; }
			if (mode == 1) {
				Matcher m = REQ_LINE.matcher(line);
				if (m.matches()) items.add(new Req(m.group(1).trim(), m.group(2) == null ? 1 : (int) TextUtil.parseNumber(m.group(2))));
			} else if (mode == 2) {
				Matcher m = REW_LINE.matcher(line);
				int n = 1;
				String name = line;
				if (m.matches()) {
					n = (int) TextUtil.parseNumber(m.group(1));
					name = m.group(2).trim();
				}
				if (name.equalsIgnoreCase("Copper")) copper += n;
				else rewards.add(new Req(name, n));
			}
		}
		if (items.isEmpty() && copper == 0 && rewards.isEmpty()) return null;

		double cost = 0;
		int unknownCost = 0;
		for (Req r : items) {
			Double unit = buyUnit(ItemNames.idOf(r.name));
			if (unit == null) unknownCost++; else cost += unit * r.count;
		}
		double reward = copper * (double) FarmingConfig.COINS_PER_COPPER.get();
		int unknownReward = 0;
		List<Req> valued = new ArrayList<>();
		for (Req r : rewards) {
			String lower = r.name.toLowerCase(java.util.Locale.ROOT);
			if (lower.contains("experience") || lower.endsWith(" xp") || lower.equals("bits") || lower.equals("gems")) continue;
			valued.add(r);
			Double unit = sellUnit(ItemNames.idOf(r.name));
			if (unit == null) unknownReward++; else reward += unit * r.count;
		}
		Analysis a = new Analysis(items, copper, valued, cost, unknownCost, reward, unknownReward, loreComp, Prices.stamp());
		cached = a;
		return a;
	}

	private static Double buyUnit(String id) {
		if (id == null) return null;
		Double p = Recipes.buyPrice(id);
		return p != null ? p : Recipes.craftCost(id);
	}

	private static Double sellUnit(String id) {
		if (id == null) return null;
		Prices.BazaarPrice bz = Prices.bazaar(id);
		if (bz != null && bz.instantSell() > 0) return bz.instantSell();
		Double bin = Prices.lowestBin(id);
		if (bin != null && bin > 0) return bin;
		return Prices.npcSell(id);
	}

	private static List<Component> summary(Analysis a) {
		String q = a.unknownCost > 0 ? " §8(+" + a.unknownCost + " unpriced)" : "";
		String rq = a.unknownReward > 0 ? " §8(+" + a.unknownReward + " unpriced)" : "";
		double profit = a.profit();
		return List.of(
			Component.literal("§7Cost: §6" + TextUtil.formatCoins(a.cost) + q),
			Component.literal("§7Rewards: §6" + TextUtil.formatCoins(a.rewardValue) + rq),
			Component.literal("§7Copper: §f" + a.copper + " §8(" + FarmingConfig.COINS_PER_COPPER.get() + " each)"),
			Component.literal("§7Profit: " + (profit >= 0 ? "§a+" : "§c") + TextUtil.formatCoins(profit)));
	}

	// ---------------------------------------------------------------- container panel

	private static void renderPanel(AbstractContainerScreen<?> screen, net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY) {
		if (!FarmingConfig.VISITORS.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		ItemStack offer = null;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			if (isOffer(s.getItem())) { offer = s.getItem(); break; }
		}
		if (offer == null) return;
		Analysis a = analyze(offer);
		if (a == null) return;
		remember(ContainerHooks.title(screen), a);

		if (panel.isEmpty() || a != panelFor) {
			panelFor = a;
			List<Component> lines = new ArrayList<>();
			lines.add(Component.literal("§l" + ContainerHooks.title(screen)));
			for (Req r : a.items) {
				Double unit = buyUnit(ItemNames.idOf(r.name));
				lines.add(Component.literal("§7" + r.count + "x §f" + r.name + (unit == null ? " §8?" : " §6" + TextUtil.formatCoinsShort(unit * r.count))));
			}
			lines.addAll(summary(a));
			panel = lines;
		}
		Font font = Minecraft.getInstance().font;
		Theme t = Theme.current;
		int w = 0;
		for (Component c : panel) w = Math.max(w, font.width(c));
		int pw = w + 12, ph = panel.size() * (font.lineHeight + 2) + 8;
		int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 6;
		if (x + pw > screen.width) x = Math.max(2, ContainerHooks.left(screen) - pw - 6);
		int y = ContainerHooks.top(screen);
		Draw.box(g, x, y, pw, ph, t.panel(), t.border());
		int ty = y + 5;
		for (int i = 0; i < panel.size(); i++) {
			g.text(font, panel.get(i), x + 6, ty, i == 0 ? t.accent() : t.text(), false);
			ty += font.lineHeight + 2;
		}
	}

	private static Analysis panelFor;

	private static void remember(String visitor, Analysis a) {
		if (visitor.isEmpty()) return;
		Request old = STORE.get().visitors.get(visitor);
		if (old != null && old.copper == a.copper && old.items.equals(a.items)) return;
		Request r = new Request();
		r.items = new ArrayList<>(a.items);
		r.copper = a.copper;
		STORE.edit(d -> d.visitors.put(visitor, r));
	}

	// ---------------------------------------------------------------- HUD

	private static void rebuildHud() {
		List<Component> out = new ArrayList<>();
		boolean inSection = false;
		double total = 0;
		int known = 0;
		for (String raw : SkyBlock.tabLines()) {
			String line = TextUtil.clean(raw);
			if (!inSection) {
				if (TAB_VISITORS.matcher(line).find()) inSection = true;
				continue;
			}
			if (line.isEmpty() || line.endsWith(":") || line.contains(": (")) break;
			Request req = lookup(line);
			if (req == null) {
				out.add(Component.literal("§f" + line + " §8?"));
				continue;
			}
			double cost = 0;
			for (Req r : req.items) {
				Double unit = buyUnit(ItemNames.idOf(r.name));
				if (unit != null) cost += unit * r.count;
			}
			total += cost;
			known++;
			out.add(Component.literal("§f" + line + " §6" + TextUtil.formatCoinsShort(cost)));
		}
		if (known > 1) out.add(Component.literal("§7Total: §6" + TextUtil.formatCoinsShort(total)));
		hud = out;
	}

	private static Request lookup(String tabName) {
		Map<String, Request> map = STORE.get().visitors;
		Request r = map.get(tabName);
		if (r != null) return r;
		for (Map.Entry<String, Request> e : map.entrySet()) {
			if (tabName.contains(e.getKey())) return e.getValue();
		}
		return null;
	}
}
