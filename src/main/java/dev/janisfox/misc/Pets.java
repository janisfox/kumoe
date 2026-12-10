package dev.janisfox.misc;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.repo.KumoeData;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;

/** Pet extras: outline of the summoned pet in the pets menu, XP left and George's price in tooltips, and an autopet toast. */
final class Pets {
	/** Chat: {@code "Autopet equipped your [Lvl 100] Tiger! VIEW RULE"}. */
	private static final Pattern AUTOPET = Pattern.compile("^Autopet equipped your \\[Lvl (\\d+)] (.+?)! VIEW RULE$");
	/** Lore: {@code "Progress to Level 51: 45.6%"}, followed by a bar and {@code "1,234/5,678"}. */
	private static final Pattern PROGRESS = Pattern.compile("^Progress to Level \\d+: [\\d.]+%$");
	private static final Pattern XP = Pattern.compile("([\\d,.]+[kKmMbB]?)/([\\d,.]+[kKmMbB]?)\\s*$");
	/** Lore of the summoned pet in the menu. */
	private static final String DESPAWN = "Click to despawn";

	private Pets() {}

	private static GeorgePrices george;

	static void init() {
		KumoeData.json("pets/george.json", json -> george = GeorgePrices.parse(json));
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!MiscModule.GEORGE_PRICE.isEnabled() || george == null || lines.isEmpty()) return;
			String pet = GeorgePrices.petName(TextUtil.strip(lines.getFirst().getString()));
			if (pet == null) return;
			SkyBlockItem item = SkyBlockItem.of(stack);
			if (item == null) return;
			long coins = george.price(pet, item.rarity().name());
			if (coins >= 0) lines.add(Component.literal("§7George pays: §6" + TextUtil.formatCoins(coins) + " coins"));
		});
		ChatHooks.onChat(AUTOPET, m -> {
			if (MiscModule.AUTOPET.isEnabled()) Notify.toast("Autopet", m.group(2) + " (Lvl " + m.group(1) + ")");
		});
		ContainerHooks.slotOverlay(Pets::overlay);
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!MiscModule.PET_XP.isEnabled()) return;
			boolean seen = false;
			for (Component line : lines) {
				String t = TextUtil.strip(line.getString()).trim();
				if (!seen) {
					seen = PROGRESS.matcher(t).matches();
					continue;
				}
				Matcher m = XP.matcher(t);
				if (!m.find()) continue;
				double cur = TextUtil.parseNumber(m.group(1)), max = TextUtil.parseNumber(m.group(2));
				if (Double.isNaN(cur) || Double.isNaN(max) || max <= cur) return;
				lines.add(Component.literal("§7XP left: §e" + TextUtil.formatCoins(max - cur)));
				return;
			}
		});
	}

	private static final Pattern CANDY = Pattern.compile("^\\((\\d+)/(\\d+)\\) Pet Candy Used$");

	private static void candy(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!MiscModule.PET_CANDY.isEnabled() || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
		if (!MiscUtil.title(screen).startsWith("Pets")) return;
		for (String l : MiscUtil.lore(slot.getItem())) {
			Matcher m = CANDY.matcher(l.trim());
			if (!m.matches()) continue;
			String s = m.group(1);
			var font = net.minecraft.client.Minecraft.getInstance().font;
			g.text(font, s, slot.x + 17 - font.width(s), slot.y + 9, dev.janisfox.ui.Theme.current.textMuted(), true);
			return;
		}
	}

	private static void overlay(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		candy(screen, slot, g);
		if (!MiscModule.CURRENT_PET.isEnabled() || !ContainerHooks.isContainerSlot(slot) || !slot.hasItem()) return;
		if (!MiscUtil.title(screen).startsWith("Pets")) return;
		net.minecraft.world.item.component.ItemLore lore = slot.getItem().get(net.minecraft.core.component.DataComponents.LORE);
		if (lore == null) return;
		boolean current = false;
		for (Component l : lore.lines()) {
			if (l.getString().contains(DESPAWN)) {
				current = true;
				break;
			}
		}
		if (!current) return;
		int color = MiscModule.CURRENT_PET_COLOR.argb();
		g.outline(slot.x, slot.y, 16, 16, color);
	}
}
