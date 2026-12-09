package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.price.Prices;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Notify;
import net.minecraft.world.phys.AABB;
import dev.janisfox.price.Recipes;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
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
	private static final Pattern REQ_LINE = Patterns.compile("farming.VisitorHelper.REQ_LINE", "^(.+?)(?: x([\\d,]+))?$");
	/** {@code +20 Copper}, {@code +1 Garden Experience}, {@code 2x Overgrown Grass}. */
	private static final Pattern REW_LINE = Patterns.compile("farming.VisitorHelper.REW_LINE", "^\\+?([\\d,]+)x? (.+)$");
	/** Tab list: {@code Visitors: (3)}. */
	private static final Pattern TAB_VISITORS = Patterns.compile("farming.VisitorHelper.TAB_VISITORS", "^\\s*Visitors: \\((\\d+)\\)");
	/** Tab list: {@code Next Visitor: 2m 10s}. */
	private static final Pattern TAB_NEXT = Patterns.compile("farming.VisitorHelper.TAB_NEXT", "^\\s*Next Visitor:\\s*(.+)$");
	/** Chat: {@code [NPC] Jack: Hello there!} (visitor dialogue). */
	private static final Pattern NPC_CHAT = Patterns.compile("farming.VisitorHelper.NPC_CHAT", "\\[NPC\\] .+?: .*");
	/** Reward names that are always worth a warning (substring, lower case). Unverified list. */
	private static final String[] RARE_REWARDS = {"space helmet", "dedication", "cultivating", "turbo-", "overgrown grass", "jungle key", "rune", "pet", "bandana", "fine flour"};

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
	private static List<Component> shopping = List.of();
	private static List<Component> timer = List.of();
	private static volatile List<String> waiting = List.of();
	private static volatile List<AABB> visitorBoxes = List.of();
	private static ChatHooks.Hook compactHook;
	private static Analysis warnedFor;

	private VisitorHelper() {}

	static void init() {
		ContainerHooks.onRender(VisitorHelper::renderPanel);
		Safe.tooltip((stack, context, flag, lines) -> {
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
		TextHud.of("farming.visitor_shopping", "Visitor shopping list", () -> shopping)
			.title("Shopping list")
			.refreshTicks(20)
			.at(0.02f, 0.15f)
			.showWhen(() -> FarmingConfig.VISITOR_SHOPPING.isEnabled() && SkyBlock.isOn(Island.GARDEN) && !shopping.isEmpty())
			.register();
		TextHud.of("farming.visitor_timer", "Next visitor", () -> timer)
			.refreshTicks(20)
			.at(0.02f, 0.12f)
			.showWhen(() -> FarmingConfig.VISITOR_TIMER.isEnabled() && SkyBlock.isOn(Island.GARDEN) && !timer.isEmpty())
			.register();
		dev.janisfox.util.Safe.endTick(mc -> {
			boolean garden = SkyBlock.isOn(Island.GARDEN);
			boolean compact = garden && FarmingConfig.VISITOR_COMPACT.isEnabled();
			if (compact && compactHook == null) compactHook = ChatHooks.hide(NPC_CHAT);
			else if (!compact && compactHook != null) { compactHook.remove(); compactHook = null; }
			if (!garden) return;
			if (!FarmingConfig.VISITOR_HUD.isEnabled() && !FarmingConfig.VISITOR_SHOPPING.isEnabled()
				&& !FarmingConfig.VISITOR_TIMER.isEnabled() && !FarmingConfig.VISITOR_HIGHLIGHT.isEnabled()) return;
			if (++hudTicks % 20 == 0) {
				rebuildHud();
				scanVisitors(mc);
			}
		});
		WorldRender.onRender(ctx -> {
			if (!FarmingConfig.VISITOR_HIGHLIGHT.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
			int stroke = Colors.withAlpha(Theme.current.accent(), 0xFF), fill = Colors.withAlpha(Theme.current.accent(), 0x28);
			for (AABB b : visitorBoxes) ctx.box(b, fill, stroke, 2f, true);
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
		String warn = warning(a);
		if (warn != null) {
			return List.of(
				Component.literal("§7Cost: §6" + TextUtil.formatCoins(a.cost) + q),
				Component.literal("§7Rewards: §6" + TextUtil.formatCoins(a.rewardValue) + rq),
				Component.literal("§7Copper: §f" + a.copper + " §8(" + FarmingConfig.COINS_PER_COPPER.get() + " each)"),
				Component.literal("§7Profit: " + (profit >= 0 ? "§a+" : "§c") + TextUtil.formatCoins(profit)),
				Component.literal("§c! " + warn));
		}
		return List.of(
			Component.literal("§7Cost: §6" + TextUtil.formatCoins(a.cost) + q),
			Component.literal("§7Rewards: §6" + TextUtil.formatCoins(a.rewardValue) + rq),
			Component.literal("§7Copper: §f" + a.copper + " §8(" + FarmingConfig.COINS_PER_COPPER.get() + " each)"),
			Component.literal("§7Profit: " + (profit >= 0 ? "§a+" : "§c") + TextUtil.formatCoins(profit)));
	}

	/** Why this offer deserves attention (rare reward, much Copper, valuable item), or null. */
	private static String warning(Analysis a) {
		if (!FarmingConfig.VISITOR_WARN.isEnabled()) return null;
		if (FarmingConfig.WARN_COPPER.get() > 0 && a.copper >= FarmingConfig.WARN_COPPER.get()) return a.copper + " Copper reward";
		double itemValue = a.rewardValue - a.copper * (double) FarmingConfig.COINS_PER_COPPER.get();
		if (FarmingConfig.WARN_COINS.get() > 0 && itemValue >= FarmingConfig.WARN_COINS.get()) return "Reward worth " + TextUtil.formatCoinsShort(itemValue);
		for (Req r : a.rewardItems) {
			String lower = r.name.toLowerCase(java.util.Locale.ROOT);
			for (String rare : RARE_REWARDS) if (lower.contains(rare)) return "Rare reward: " + r.name;
		}
		return null;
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
		if (a != warnedFor) {
			warnedFor = a;
			String w = warning(a);
			if (w != null) Notify.toast("Visitor reward", w, true);
		}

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
		List<String> names = new ArrayList<>();
		Map<String, Integer> need = new java.util.TreeMap<>();
		List<Component> nextTimer = List.of();
		for (String raw : SkyBlock.tabLines()) {
			String line = TextUtil.clean(raw);
			Matcher nm = TAB_NEXT.matcher(line);
			if (nm.find()) nextTimer = List.of(Component.literal("§7Next visitor: §f" + nm.group(1).trim()));
			if (!inSection) {
				if (TAB_VISITORS.matcher(line).find()) inSection = true;
				continue;
			}
			if (line.isEmpty() || line.endsWith(":") || line.contains(": (")) break;
			names.add(line);
			Request req = lookup(line);
			if (req != null) for (Req r : req.items) need.merge(r.name, r.count, Integer::sum);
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
		hud = FarmingConfig.VISITOR_HUD.isEnabled() ? out : List.of();
		waiting = names;
		timer = nextTimer;
		List<Component> list = new ArrayList<>();
		double cost = 0;
		for (Map.Entry<String, Integer> e : need.entrySet()) {
			Double unit = buyUnit(ItemNames.idOf(e.getKey()));
			if (unit != null) cost += unit * e.getValue();
			list.add(Component.literal("§7" + e.getValue() + "x §f" + e.getKey() + (unit == null ? " §8?" : " §6" + TextUtil.formatCoinsShort(unit * e.getValue()))));
		}
		if (!list.isEmpty()) list.add(Component.literal("§7Total: §6" + TextUtil.formatCoinsShort(cost)));
		shopping = list;
	}

	/** Boxes around nametags that carry a waiting visitor's name. */
	private static void scanVisitors(Minecraft mc) {
		if (mc.level == null || mc.player == null || !FarmingConfig.VISITOR_HIGHLIGHT.isEnabled() || waiting.isEmpty()) {
			visitorBoxes = List.of();
			return;
		}
		List<AABB> boxes = new ArrayList<>();
		for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || !e.hasCustomName() || e.distanceToSqr(mc.player) > 96 * 96) continue;
			String name = TextUtil.clean(e.getCustomName().getString());
			for (String w : waiting) {
				if (!w.isEmpty() && name.contains(w)) {
					AABB b = e.getBoundingBox();
					boxes.add(new AABB(b.minX - 0.4, b.minY - 2.2, b.minZ - 0.4, b.maxX + 0.4, b.maxY, b.maxZ + 0.4));
					break;
				}
			}
		}
		visitorBoxes = boxes;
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
