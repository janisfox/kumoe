package dev.janisfox.hudwidgets;

import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Active arrow type and count from the quiver item in the inventory, plus a warning when Hypixel says the quiver is
 * running low or empty.
 */
final class QuiverWidget {
	// Example (chat): "You only have 50 arrows left in your Quiver!"
	private static final Pattern LOW = Patterns.compile("hudwidgets.QuiverWidget.LOW", "^You only have ([\\d,]+) arrows? left in your Quiver!$");
	// Example (chat): "You don't have any more arrows left in your Quiver!"
	private static final Pattern EMPTY = Patterns.compile("hudwidgets.QuiverWidget.EMPTY", "^You don't have any more arrows left in your Quiver!$");
	// Example (quiver item lore): "Active Arrow: Flint Arrow"
	private static final Pattern ACTIVE = Patterns.compile("hudwidgets.QuiverWidget.ACTIVE", "^Active Arrow: (.+)$");
	// Example (quiver item lore): "Amount: 1,234" or "Arrows: 1,234"
	private static final Pattern AMOUNT = Patterns.compile("hudwidgets.QuiverWidget.AMOUNT", "^(?:Amount|Arrows|Count): ([\\d,]+)$");

	static final Feature FEATURE = Features.register(new Feature("hud.quiver", Category.HUD, "Quiver display")
		.description("Active arrow type and how many arrows are left, with a warning when the quiver runs low.")
		.defaultEnabled(false));
	static final BoolSetting WARN = Settings.register(new BoolSetting("hud.quiver.warn", Category.HUD, "Low arrows warning", true)
		.description("Show a title when Hypixel reports a low or empty quiver.").parent(FEATURE));
	static final IntSetting LOW_AT = Settings.register(new IntSetting("hud.quiver.low", Category.HUD, "Low threshold", 100, 10, 1000)
		.step(10).description("Arrow count below which the display turns red.").parent(FEATURE));

	private static String arrow = "";
	private static int count = -1;
	private static long warnedAt;

	private QuiverWidget() {}

	static void init() {
		ChatHooks.onChat(LOW, m -> {
			count = (int) Math.round(TextUtil.parseNumber(m.group(1)));
			warn("Low arrows: " + count + " left");
		});
		ChatHooks.onChat(EMPTY, m -> {
			count = 0;
			warn("Out of arrows");
		});
		TextHud.of("hud.quiver", "Quiver", QuiverWidget::lines)
			.refreshTicks(20)
			.minWidth(80)
			.at(0.01f, 0.40f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static void warn(String text) {
		if (!FEATURE.isEnabled() || !WARN.enabled()) return;
		long now = System.currentTimeMillis();
		if (now - warnedAt < 10_000) return;
		warnedAt = now;
		Notify.title("§c" + text, "");
	}

	private static List<Component> lines() {
		scan();
		if (arrow.isEmpty() && count < 0) return List.of();
		String color = count >= 0 && count < LOW_AT.get() ? "§c" : "§f";
		String amount = count >= 0 ? color + TextUtil.formatCoins(count) : "§7?";
		return List.of(Component.literal("§7" + (arrow.isEmpty() ? "Arrows" : arrow) + " §r" + amount));
	}

	/** Reads the quiver item in the inventory, if the lore has the expected lines. */
	private static void scan() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		Inventory inv = mc.player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			String name = TextUtil.strip(st.getHoverName().getString());
			if (!name.contains("Quiver")) continue;
			ItemLore lore = st.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				String s = TextUtil.strip(line.getString()).strip();
				var a = ACTIVE.matcher(s);
				if (a.matches()) arrow = a.group(1);
				var n = AMOUNT.matcher(s);
				if (n.matches()) count = (int) Math.round(TextUtil.parseNumber(n.group(1)));
			}
		}
	}
}
