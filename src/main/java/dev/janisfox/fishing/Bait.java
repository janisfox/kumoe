package dev.janisfox.fishing;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;

/**
 * Bait display and warnings. Counts the bait items in the inventory (names ending in {@code Bait}) and shows the bait
 * line of the held rod when it has one. Warns when you cast without any bait or with few left. Display only.
 */
final class Bait {
	/** Rod lore: {@code "Bait: Whale Bait"} (unverified wording). */
	private static final Pattern ROD_BAIT = Patterns.compile("fishing.Bait.ROD_BAIT", "^(?:Active )?Bait: (.+)$");
	/** Item name: {@code "Carrot Bait"}, {@code "Whale Bait"}. */
	private static final Pattern BAIT_NAME = Patterns.compile("fishing.Bait.BAIT_NAME", "^(.+ Bait)$");

	private static int total;
	private static String summary = "";
	private static String rodBait = "";
	private static boolean holdingRod;
	private static long warnedAt;
	private static int ticks;

	private Bait() {}

	static void init() {
		Safe.endTick(Bait::tick);
		TextHud.of("fishing.bait", "Bait", Bait::lines)
			.refreshTicks(10)
			.minWidth(70)
			.at(0.5f, 0.66f)
			.showWhen(() -> FishingModule.BAIT.isEnabled() && holdingRod)
			.register();
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null) return;
		holdingRod = mc.player.getMainHandItem().is(Items.FISHING_ROD);
		if (++ticks < 20) return;
		ticks = 0;
		if (!FishingModule.BAIT.isEnabled() || !holdingRod) return;
		rodBait = rodBait(mc.player.getMainHandItem());
		int sum = 0;
		StringBuilder sb = new StringBuilder();
		for (ItemStack stack : mc.player.getInventory().getNonEquipmentItems()) {
			if (stack.isEmpty()) continue;
			Matcher m = BAIT_NAME.matcher(TextUtil.strip(stack.getHoverName().getString()).trim());
			if (!m.matches()) continue;
			sum += stack.getCount();
			if (sb.length() < 60) sb.append(sb.isEmpty() ? "" : ", ").append(m.group(1).replace(" Bait", "")).append(" x").append(stack.getCount());
		}
		total = sum;
		summary = sb.toString();
		if (mc.player.fishing != null && FishingModule.BAIT_WARN.get()) {
			long now = System.currentTimeMillis();
			if (total <= FishingModule.BAIT_LOW.get() && rodBait.isEmpty() && now - warnedAt > 60_000) {
				warnedAt = now;
				Notify.title(total == 0 ? "No bait!" : "Low on bait", total + " left in the inventory", FishingModule.ALERT_SOUND.get());
			}
		}
	}

	private static String rodBait(ItemStack rod) {
		ItemLore lore = rod.get(DataComponents.LORE);
		if (lore == null) return "";
		for (Component line : lore.lines()) {
			Matcher m = ROD_BAIT.matcher(TextUtil.strip(line.getString()).trim());
			if (m.matches()) return m.group(1);
		}
		return "";
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		if (!rodBait.isEmpty()) return List.of(Component.literal("Bait: " + rodBait).withColor(t.text()));
		if (total == 0) return List.of(Component.literal("No bait").withColor(t.accent()));
		return List.of(Component.literal("Bait: " + total).withColor(t.text()),
			Component.literal(summary).withColor(t.textMuted()));
	}
}
