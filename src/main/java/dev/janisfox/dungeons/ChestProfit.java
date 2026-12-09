package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.economy.ValueSettings;
import dev.janisfox.price.ItemValue;
import dev.janisfox.price.Prices;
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
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Dungeon chest profit. In an opened reward chest ("Wood Chest" ... "Bedrock Chest") the item stacks are valued and
 * the cost is read from the "Open Reward Chest" lore. In Croesus, every chest whose lore lists its contents gets a
 * profit number on the slot and a detail panel while hovered. Display only.
 */
final class ChestProfit {
	private static final Set<String> CHEST_TITLES = Set.of("Wood Chest", "Gold Chest", "Diamond Chest", "Emerald Chest", "Obsidian Chest", "Bedrock Chest");
	// Titles of Croesus screens: "Croesus", "The Catacombs - Floor VII", "Master Mode The Catacombs - Floor VII"
	private static final Pattern CROESUS = Patterns.compile("dungeons.ChestProfit.CROESUS", "Croesus|Catacombs - Floor");
	// Lore: " 1,000,000 Coins" (after the "Cost" header)
	private static final Pattern COINS = Patterns.compile("dungeons.ChestProfit.COINS", "^\\s*([\\d,]+) Coins\\s*$");
	// Item name or lore line: "Wither Essence x20" / "Wither Essence (x20)"
	private static final Pattern ESSENCE = Patterns.compile("dungeons.ChestProfit.ESSENCE", "^\\s*(\\w+) Essence(?: x| \\(x?)(\\d+)\\)?\\s*$");
	// Lore line: "Enchanted Book (Ultimate Wise V)" or just "Ultimate Wise V"
	private static final Pattern BOOK = Patterns.compile("dungeons.ChestProfit.BOOK", "^\\s*(?:Enchanted Book \\()?([A-Za-z' ]+?) ([IVXLC]+|\\d+)\\)?\\s*$");
	private static final String OPEN_BUTTON = "Open Reward Chest";
	private static final Set<String> NON_ITEMS = Set.of(OPEN_BUTTON, "Reroll Chest", "Reroll", "Go Back", "Close", "");

	private record Entry(String label, double value) {}

	/** A valued chest: either the opened one or one Croesus slot. */
	private static final class Chest {
		String title = "";
		double value, cost, key;
		int unpriced;
		final List<Entry> items = new ArrayList<>();

		double profit() { return value - cost - (DungeonSettings.INCLUDE_KEY.get() ? key : 0); }
	}

	private static AbstractContainerScreen<?> cachedScreen;
	private static boolean cachedMatch;
	private static long lastKey = Long.MIN_VALUE;
	private static boolean ready;
	private static Chest opened;
	private static final Map<Integer, Chest> CROESUS_CHESTS = new HashMap<>();
	private static final Map<Integer, String> SLOT_TEXT = new HashMap<>();
	private static int bestSlot = -1;
	private static double kismet = -1;

	private ChestProfit() {}

	static void init() {
		ContainerHooks.slotOverlay(ChestProfit::slot);
		ContainerHooks.onRender(ChestProfit::panel);
	}

	private static boolean relevant(AbstractContainerScreen<?> screen) {
		if (screen != cachedScreen) {
			cachedScreen = screen;
			String title = ContainerHooks.title(screen);
			cachedMatch = CHEST_TITLES.contains(title) || CROESUS.matcher(title).find();
			lastKey = Long.MIN_VALUE;
			ready = false;
		}
		return cachedMatch && DungeonSettings.CHEST_PROFIT.isEnabled() && SkyBlock.inSkyBlock();
	}

	private static void refresh(AbstractContainerScreen<?> screen) {
		long key = Prices.stamp() * 31 + (DungeonSettings.INCLUDE_KEY.get() ? 1 : 0);
		for (Slot s : screen.getMenu().slots) {
			if (!ContainerHooks.isContainerSlot(s)) continue;
			ItemStack st = s.getItem();
			key = key * 31 + (st.isEmpty() ? 0 : System.identityHashCode(st) * 17L + st.getCount());
		}
		if (key == lastKey) return;
		lastKey = key;
		rebuild(screen);
	}

	private static void rebuild(AbstractContainerScreen<?> screen) {
		opened = null;
		CROESUS_CHESTS.clear();
		SLOT_TEXT.clear();
		bestSlot = -1;
		ready = false;
		Double k = Prices.lowestBin("KISMET_FEATHER");
		var bz = Prices.bazaar("KISMET_FEATHER");
		kismet = k != null ? k : bz != null ? bz.instantBuy() : -1;

		List<Slot> slots = ContainerHooks.containerSlots(screen);
		Slot button = null;
		for (Slot s : slots) if (s.hasItem() && LoreUtil.name(s.getItem()).equals(OPEN_BUTTON)) button = s;

		if (button != null) {
			Chest c = new Chest();
			c.title = ContainerHooks.title(screen);
			readCost(LoreUtil.lore(button.getItem()), c);
			for (Slot s : slots) {
				ItemStack st = s.getItem();
				if (st.isEmpty() || s == button) continue;
				String name = LoreUtil.name(st);
				if (NON_ITEMS.contains(name)) continue;
				double v = valueOfStack(st, name);
				add(c, st.getCount() > 1 && !ESSENCE.matcher(name).matches() ? st.getCount() + "x " + name : name, v);
			}
			opened = c;
			ready = true;
			return;
		}
		double best = Double.NEGATIVE_INFINITY;
		for (Slot s : slots) {
			ItemStack st = s.getItem();
			if (st.isEmpty()) continue;
			List<String> lore = LoreUtil.lore(st);
			if (!lore.contains("Contents")) continue;
			Chest c = new Chest();
			c.title = LoreUtil.name(st);
			boolean inContents = false;
			for (String line : lore) {
				String t = line.trim();
				if (t.equals("Contents")) { inContents = true; continue; }
				if (t.isEmpty() || t.equals("Cost")) inContents = false;
				if (inContents) add(c, t, valueOfLine(t));
			}
			readCost(lore, c);
			CROESUS_CHESTS.put(s.index, c);
			SLOT_TEXT.put(s.index, (c.profit() >= 0 ? "+" : "-") + TextUtil.formatCoinsShort(Math.abs(c.profit())));
			if (c.profit() > best) {
				best = c.profit();
				bestSlot = s.index;
			}
		}
		ready = !CROESUS_CHESTS.isEmpty();
	}

	private static void add(Chest c, String label, double value) {
		if (value > 0) {
			c.value += value;
			c.items.add(new Entry(label, value));
		} else {
			c.unpriced++;
		}
	}

	/** Cost section of a lore: "Cost" header, then coins and/or "Dungeon Chest Key". */
	private static void readCost(List<String> lore, Chest c) {
		boolean inCost = false;
		for (String line : lore) {
			String t = line.trim();
			if (t.equals("Cost")) { inCost = true; continue; }
			if (!inCost) continue;
			if (t.isEmpty()) { inCost = false; continue; }
			Matcher m = COINS.matcher(t);
			if (m.matches()) c.cost += TextUtil.parseNumber(m.group(1));
			else if (t.equals("Dungeon Chest Key")) {
				var p = Prices.bazaar("DUNGEON_CHEST_KEY");
				if (p != null) c.key += p.instantBuy();
			}
		}
	}

	private static double bazaarSell(String id) {
		var p = Prices.bazaar(id);
		return p == null ? 0 : p.instantSell();
	}

	private static double valueOfStack(ItemStack st, String name) {
		Matcher m = ESSENCE.matcher(name);
		if (m.matches()) return bazaarSell("ESSENCE_" + LoreUtil.upper(m.group(1))) * Integer.parseInt(m.group(2));
		ItemValue.Estimate est = ItemValue.estimate(st);
		if (est != null) {
			double v = est.total(ValueSettings.ENABLED);
			if (v > 0) return v;
		}
		if (name.equals("Enchanted Book")) {
			for (String line : LoreUtil.lore(st)) {
				double v = bookValue(line.trim());
				if (v > 0) return v;
			}
		}
		return 0;
	}

	private static double bookValue(String line) {
		Matcher m = BOOK.matcher(line);
		if (!m.matches()) return 0;
		String id = "ENCHANTMENT_" + LoreUtil.upper(m.group(1).replace("'", "").trim().replace(' ', '_')) + "_" + LoreUtil.roman(m.group(2));
		return bazaarSell(id);
	}

	private static double valueOfLine(String line) {
		Matcher m = ESSENCE.matcher(line);
		if (m.matches()) return bazaarSell("ESSENCE_" + LoreUtil.upper(m.group(1))) * Integer.parseInt(m.group(2));
		double v = bookValue(line);
		if (v > 0) return v;
		String id = LoreUtil.upper(line.replace("'s", "").replace("'", "").trim().replaceAll("[^A-Za-z0-9]+", "_"));
		Double bin = Prices.lowestBin(id);
		if (bin != null) return bin;
		return bazaarSell(id);
	}

	private static void slot(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!relevant(screen)) return;
		refresh(screen);
		if (!ready) return;
		String text = SLOT_TEXT.get(slot.index);
		if (text == null) return;
		Theme t = Theme.current;
		Chest c = CROESUS_CHESTS.get(slot.index);
		if (slot.index == bestSlot) Draw.border(g, slot.x, slot.y, 16, 16, t.accent());
		Font font = Minecraft.getInstance().font;
		g.pose().pushMatrix();
		g.pose().translate(slot.x + 16, slot.y + 16 - 6);
		g.pose().scale(0.7f, 0.7f);
		g.text(font, text, -font.width(text), 0, c.profit() >= 0 ? t.success() : t.danger(), true);
		g.pose().popMatrix();
	}

	private static void panel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!relevant(screen)) return;
		refresh(screen);
		if (!ready) return;
		Chest c = opened;
		if (c == null) {
			Slot h = ContainerHooks.hoveredSlot(screen);
			if (h != null) c = CROESUS_CHESTS.get(h.index);
		}
		if (c == null) return;

		Theme t = Theme.current;
		Font font = Minecraft.getInstance().font;
		List<String> labels = new ArrayList<>(), values = new ArrayList<>();
		List<Integer> colors = new ArrayList<>();
		row(labels, values, colors, "Value", TextUtil.formatCoinsShort(c.value), t.text());
		row(labels, values, colors, "Cost", TextUtil.formatCoinsShort(c.cost), t.text());
		if (c.key > 0 && DungeonSettings.INCLUDE_KEY.get()) row(labels, values, colors, "Key", TextUtil.formatCoinsShort(c.key), t.text());
		double p = c.profit();
		row(labels, values, colors, "Profit", (p >= 0 ? "+" : "-") + TextUtil.formatCoinsShort(Math.abs(p)), p >= 0 ? t.success() : t.danger());
		List<Entry> top = c.items.stream().sorted(Comparator.comparingDouble(Entry::value).reversed()).limit(5).toList();
		if (!top.isEmpty()) row(labels, values, colors, "", "", t.textMuted());
		for (Entry e : top) row(labels, values, colors, font.plainSubstrByWidth(e.label, 100), TextUtil.formatCoinsShort(e.value), t.textMuted());
		if (c.unpriced > 0) row(labels, values, colors, c.unpriced + " unpriced", "", t.textMuted());
		if (kismet > 0) row(labels, values, colors, "Kismet reroll ~", TextUtil.formatCoinsShort(kismet), t.textMuted());

		int w = font.width(c.title.isEmpty() ? "Chest profit" : c.title);
		for (int i = 0; i < labels.size(); i++) w = Math.max(w, font.width(labels.get(i)) + 12 + font.width(values.get(i)));
		w += 10;
		int h = 10 + (labels.size() + 1) * 11 + 2;
		int x = ContainerHooks.left(screen) - w - 4;
		if (x < 2) {
			x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4;
			if (x + w > g.guiWidth() - 2) x = 2;
		}
		int y = Math.max(2, Math.min(ContainerHooks.top(screen), g.guiHeight() - h - 2));
		Draw.box(g, x, y, w, h, t.panel(), t.border());
		int cy = y + 5;
		g.text(font, c.title.isEmpty() ? "Chest profit" : c.title, x + 5, cy, t.accent());
		cy += 13;
		for (int i = 0; i < labels.size(); i++) {
			g.text(font, labels.get(i), x + 5, cy, colors.get(i));
			g.text(font, values.get(i), x + w - 5 - font.width(values.get(i)), cy, colors.get(i));
			cy += 11;
		}
	}

	private static void row(List<String> l, List<String> v, List<Integer> c, String label, String value, int color) {
		l.add(label);
		v.add(value);
		c.add(color);
	}
}
