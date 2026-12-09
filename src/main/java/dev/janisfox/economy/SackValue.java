package dev.janisfox.economy;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Sack menus: the value of the stored amount in each item's tooltip, a total panel beside the menu and optionally
 * dimmed worthless items. Amounts come from the {@code Stored:} lore line, prices are the instant sell price (the
 * NPC price on Ironman / Stranded).
 */
public final class SackValue {
	/** Examples: "Mining Sack", "Enchanted Agronomy Sack" (not "Sack of Sacks"). */
	private static final Pattern SACK_TITLE = Patterns.compile("economy.SackValue.SACK_TITLE", "^(?!Sack of Sacks).*\\bSack$");
	/** Sack item lore: "Stored: 12,345/20,000" or "Stored: 1.2M/2.4M". */
	private static final Pattern STORED = Patterns.compile("economy.SackValue.STORED", "^Stored: ([\\d,.]+[kKmMbB]?)(?:/.*)?$");
	private static final int PAD = 5;
	private static final int ROW = 11;

	private record Row(String name, double value) {}

	private static AbstractContainerScreen<?> lastScreen;
	private static long lastKey = Long.MIN_VALUE;
	private static boolean[] worthless = new boolean[0];
	private static double total;
	private static String totalText = "";
	private static List<Row> top = List.of();
	private static int panelW, panelH;

	private SackValue() {}

	static void init() {
		ContainerHooks.onRender(SackValue::render);
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!ValueSettings.SACK_HIDE_WORTHLESS.get() || !ValueSettings.SACK_VALUE.isEnabled() || !isSack(screen)) return;
			ensure(screen);
			if (slot.index < worthless.length && worthless[slot.index]) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, dev.janisfox.ui.Theme.current.dim());
		});
	}

	static boolean isSack(AbstractContainerScreen<?> screen) {
		return SACK_TITLE.matcher(ContainerHooks.title(screen)).matches();
	}

	/** Price of one unit of an item for stored goods: Bazaar instant sell, lowest BIN / average, else NPC. */
	public static double unitPrice(String skyBlockId) {
		if (skyBlockId == null || skyBlockId.isEmpty()) return 0;
		if (ValueSettings.npcOnly()) {
			Double npc = Prices.npcSell(skyBlockId);
			return npc == null ? 0 : npc;
		}
		Prices.BazaarPrice bz = Prices.bazaar(skyBlockId);
		if (bz != null) {
			if (bz.instantSell() > 0) return bz.instantSell();
			if (bz.instantBuy() > 0) return bz.instantBuy();
		}
		Double bin = Prices.binPrice(skyBlockId);
		if (bin != null && bin > 0) return bin;
		Double npc = Prices.npcSell(skyBlockId);
		return npc == null ? 0 : npc;
	}

	/** Amount from the {@code Stored:} line of a sack item, or -1. */
	static long stored(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return -1;
		for (Component line : lore.lines()) {
			Matcher m = STORED.matcher(TextUtil.strip(line.getString()).strip());
			if (m.matches()) {
				double v = TextUtil.parseNumber(m.group(1));
				if (!Double.isNaN(v)) return Math.round(v);
			}
		}
		return -1;
	}

	/** SkyBlock ID of a sack item (by item data, else by display name through the repo). */
	private static String idOf(ItemStack stack) {
		String id = SkyBlockItem.idOf(stack);
		if (id != null && !id.isEmpty()) return id;
		RepoItems.Item item = RepoItems.byName(TextUtil.strip(stack.getHoverName().getString()).strip());
		return item == null ? "" : item.id();
	}

	/** Tooltip line {@code Stored value 1.2M} for a sack item, or null outside sack menus. */
	static Component tooltip(ItemStack stack) {
		if (!ValueSettings.SACK_VALUE.isEnabled() || stack == null || stack.isEmpty()) return null;
		if (!(Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> screen) || !isSack(screen)) return null;
		long amount = stored(stack);
		if (amount <= 0) return null;
		double unit = unitPrice(idOf(stack));
		if (unit <= 0) return null;
		Theme t = Theme.current;
		MutableComponent line = Component.literal("Stored value ").withColor(t.textMuted() & 0xFFFFFF);
		line.append(Component.literal(TextUtil.formatCoinsShort(unit * amount)).withColor(t.text() & 0xFFFFFF));
		line.append(Component.literal("  " + TextUtil.formatCoinsShort(unit) + " ea").withColor(t.textMuted() & 0xFFFFFF));
		return line;
	}

	private static void ensure(AbstractContainerScreen<?> screen) {
		List<Slot> slots = screen.getMenu().slots;
		long key = Prices.stamp() * 31 + ValueSettings.TOP_ITEMS.get() + (ValueSettings.npcOnly() ? 1 : 0);
		for (Slot s : slots) {
			if (!ContainerHooks.isContainerSlot(s)) continue;
			ItemStack st = s.getItem();
			key = key * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st) * 17L + st.getCount());
		}
		if (screen == lastScreen && key == lastKey) return;
		lastScreen = screen;
		lastKey = key;
		rebuild(slots);
	}

	private static void rebuild(List<Slot> slots) {
		worthless = new boolean[slots.size()];
		List<Row> rows = new ArrayList<>();
		double sum = 0;
		for (Slot s : slots) {
			if (!ContainerHooks.isContainerSlot(s)) continue;
			ItemStack st = s.getItem();
			if (st.isEmpty()) continue;
			long amount = stored(st);
			if (amount < 0) continue;
			double v = unitPrice(idOf(st)) * amount;
			if (v < 1) worthless[s.index] = true;
			else {
				sum += v;
				rows.add(new Row(TextUtil.strip(st.getHoverName().getString()).strip(), v));
			}
		}
		rows.sort(Comparator.comparingDouble(Row::value).reversed());
		total = sum;
		totalText = TextUtil.formatCoins(sum) + " coins";
		top = rows.subList(0, Math.min(rows.size(), ValueSettings.TOP_ITEMS.get()));
		Font font = Minecraft.getInstance().font;
		int w = Math.max(font.width(totalText), font.width("Sack value"));
		for (Row r : top) w = Math.max(w, Math.min(110, font.width(r.name())) + 10 + font.width(TextUtil.formatCoinsShort(r.value())));
		panelW = w + PAD * 2;
		panelH = PAD * 2 + ROW * 2 + 2 + top.size() * ROW;
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!ValueSettings.SACK_VALUE.isEnabled() || !SkyBlock.inSkyBlock() || !isSack(screen)) return;
		ensure(screen);
		if (total <= 0) return;
		int x = ContainerHooks.left(screen) - panelW - 4;
		if (x < 2) {
			x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
			if (x + panelW > g.guiWidth() - 2) x = 2;
		}
		int y = Math.max(2, Math.min(ContainerHooks.top(screen), g.guiHeight() - panelH - 2));
		Theme t = Theme.current;
		Font font = Minecraft.getInstance().font;
		Draw.box(g, x, y, panelW, panelH, t.panel(), t.border());
		int cy = y + PAD;
		g.text(font, "Sack value", x + PAD, cy, t.accent());
		cy += ROW;
		g.text(font, totalText, x + PAD, cy, t.text());
		cy += ROW + 2;
		for (Row r : top) {
			String shown = font.width(r.name()) > 110 ? font.plainSubstrByWidth(r.name(), 110) : r.name();
			String v = TextUtil.formatCoinsShort(r.value());
			g.text(font, shown, x + PAD, cy, t.textMuted());
			g.text(font, v, x + panelW - PAD - font.width(v), cy, t.text());
			cy += ROW;
		}
	}
}
