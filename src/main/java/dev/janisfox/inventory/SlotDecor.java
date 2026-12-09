package dev.janisfox.inventory;

import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.Rarity;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Rarity backgrounds and small numbers (slot text) on items, in containers and on the hotbar. The result per stack is
 * cached by stack identity (weakly), so nothing is parsed or allocated per frame for stacks that were seen before.
 */
public final class SlotDecor {
	public static final Feature RARITY = Features.register(new Feature("inventory.rarity_background", Category.INVENTORY, "Rarity backgrounds")
		.description("Tints the slot behind SkyBlock items with the color of their rarity, in inventories and on the hotbar."));
	public static final BoolSetting RARITY_HOTBAR = Settings.register(
		new BoolSetting("inventory.rarity_background.hotbar", Category.INVENTORY, "Also on the hotbar", true).parent(RARITY));

	public static final Feature TEXT = Features.register(new Feature("inventory.slot_text", Category.INVENTORY, "Slot text")
		.description("Shows numbers on items: pet level, enchanted book level, minion tier, potion level, skill and collection level."));

	// Example: "[Lvl 100] Golden Dragon"
	private static final Pattern PET = Patterns.compile("inventory.SlotDecor.PET", "^\\[Lvl (\\d+)] .+$");
	// Example: "Cobblestone Minion XI"
	private static final Pattern MINION = Patterns.compile("inventory.SlotDecor.MINION", "^.+ Minion ([IVXL]+)$");
	// Example: "Farming XXIV" or "Farming 24" in the skill / collection menus
	private static final Pattern LEVELLED = Patterns.compile("inventory.SlotDecor.LEVELLED", "^[A-Z][A-Za-z' ]+ ([IVXLC]+|\\d{1,2})$");
	// Example (first lore line of an enchanted book): "Sharpness VI"
	private static final Pattern BOOK = Patterns.compile("inventory.SlotDecor.BOOK", "^[A-Za-z' ]+ ([IVXL]+|\\d{1,2})$");

	private static final Deco NONE = new Deco(0, null);
	private static final Map<ItemStack, Deco> CACHE = new WeakHashMap<>();

	private record Deco(int background, String text) {}

	private SlotDecor() {}

	public static void init() {
		// The tint goes behind the item (before it is drawn) so the item itself keeps its colors.
		ContainerHooks.slotBackground((screen, slot, g) -> {
			if (!RARITY.isEnabled() || !slot.hasItem() || !SkyBlock.inSkyBlock()) return;
			Deco d = decoOf(slot.getItem(), ContainerHooks.title(screen));
			if (d.background != 0) g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, d.background & 0x60FFFFFF | 0x60000000);
		});
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!TEXT.isEnabled() || !slot.hasItem() || !SkyBlock.inSkyBlock()) return;
			Deco d = decoOf(slot.getItem(), ContainerHooks.title(screen));
			if (d.text != null) drawText(g, d.text, slot.x, slot.y);
		});
	}

	/** Called by the hotbar mixin before the item is drawn. */
	public static void hotbarBackground(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		if (!RARITY.isEnabled() || !RARITY_HOTBAR.get() || stack.isEmpty() || !SkyBlock.inSkyBlock()) return;
		Deco d = decoOf(stack, "");
		if (d.background != 0) g.fill(x, y, x + 16, y + 16, d.background & 0x80FFFFFF | 0x80000000);
	}

	/** Called by the hotbar mixin after the item is drawn. */
	public static void hotbarText(GuiGraphicsExtractor g, int x, int y, ItemStack stack) {
		if (!TEXT.isEnabled() || stack.isEmpty() || !SkyBlock.inSkyBlock()) return;
		Deco d = decoOf(stack, "");
		if (d.text != null) drawText(g, d.text, x, y);
	}

	private static void drawText(GuiGraphicsExtractor g, String text, int x, int y) {
		g.text(Minecraft.getInstance().font, text, x + 1, y + 1, 0xFFFFFFFF, true);
	}

	private static Deco decoOf(ItemStack stack, String menuTitle) {
		// The menu title is part of the result for skill / collection levels; those stacks only live in that menu.
		Deco cached = CACHE.get(stack);
		if (cached != null) return cached;
		Deco d = compute(stack, menuTitle);
		CACHE.put(stack, d);
		return d;
	}

	private static Deco compute(ItemStack stack, String menuTitle) {
		int bg = 0;
		SkyBlockItem sb = SkyBlockItem.of(stack);
		if (sb != null && sb.rarity() != Rarity.UNKNOWN) bg = 0xFF000000 | rarityColor(sb.rarity());
		String text = text(stack, sb, menuTitle);
		return bg == 0 && text == null ? NONE : new Deco(bg, text);
	}

	private static String text(ItemStack stack, SkyBlockItem sb, String menuTitle) {
		String name = TextUtil.strip(stack.getHoverName().getString()).strip();
		Matcher m = PET.matcher(name);
		if (m.matches()) return m.group(1);
		m = MINION.matcher(name);
		if (m.matches()) return String.valueOf(roman(m.group(1)));
		if (sb != null && sb.id().equals("ENCHANTED_BOOK")) {
			String line = firstLore(stack);
			m = BOOK.matcher(line);
			if (m.matches()) return String.valueOf(number(m.group(1)));
			CompoundTag ench = sb.data().getCompoundOrEmpty("enchantments");
			if (ench.size() == 1) return String.valueOf(ench.getIntOr(ench.keySet().iterator().next(), 0));
			return null;
		}
		if (sb != null && sb.id().equals("POTION") && sb.data().contains("potion_level")) {
			return String.valueOf(sb.data().getIntOr("potion_level", 0));
		}
		String lower = menuTitle.toLowerCase(Locale.ROOT);
		if (lower.contains("skill") || lower.contains("collection")) {
			m = LEVELLED.matcher(name);
			if (m.matches()) return String.valueOf(number(m.group(1)));
		}
		return null;
	}

	private static String firstLore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null || lore.lines().isEmpty()) return "";
		return TextUtil.clean(lore.lines().get(0).getString());
	}

	private static int number(String s) {
		return Character.isDigit(s.charAt(0)) ? Integer.parseInt(s) : roman(s);
	}

	/** Roman numeral up to the hundreds (enough for levels and tiers). */
	static int roman(String s) {
		int total = 0, prev = 0;
		for (int i = s.length() - 1; i >= 0; i--) {
			int v = switch (s.charAt(i)) {
				case 'I' -> 1;
				case 'V' -> 5;
				case 'X' -> 10;
				case 'L' -> 50;
				case 'C' -> 100;
				default -> 0;
			};
			total += v < prev ? -v : v;
			prev = Math.max(prev, v);
		}
		return total;
	}

	/** Minecraft rarity colors (the {@code §} palette), not theme colors. */
	static int rarityColor(Rarity r) {
		return switch (r) {
			case COMMON -> 0xFFFFFF;
			case UNCOMMON -> 0x55FF55;
			case RARE -> 0x5555FF;
			case EPIC -> 0xAA00AA;
			case LEGENDARY -> 0xFFAA00;
			case MYTHIC -> 0xFF55FF;
			case DIVINE -> 0x55FFFF;
			case SPECIAL, VERY_SPECIAL -> 0xFF5555;
			case ULTIMATE, ADMIN -> 0xAA0000;
			default -> 0xAAAAAA;
		};
	}
}
