package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Magical power, soulflow and bits. Bits come from the sidebar ({@link ProfileState}); soulflow from the Internalized
 * line of the Soulflow item in your inventory; magical power from the accessory bag menu (remembered between
 * sessions, so open the bag once).
 */
final class StatsWidget {
	// Example (Soulflow item lore): "Internalized: 12,345⸎"
	private static final Pattern SOULFLOW = Patterns.compile("hudwidgets.StatsWidget.SOULFLOW", "^Internalized: ([\\d,]+)\\S*$");
	// Example (accessory bag item lore): "Magical Power: 1,234" / "Total Magical Power: 1,234"
	private static final Pattern MAGICAL_POWER = Patterns.compile("hudwidgets.StatsWidget.MAGICAL_POWER", "^(?:Total )?Magical Power: ([\\d,]+)$");
	// Example (chat/title): "Accessory Bag (1/3)"
	private static final Pattern BAG_TITLE = Patterns.compile("hudwidgets.StatsWidget.BAG_TITLE", "^Accessory Bag(?: \\(\\d+/\\d+\\))?$");

	static final class Data {
		int magicalPower = -1;
		long soulflow = -1;
	}

	static final Feature FEATURE = Features.register(new Feature("hud.stats", Category.HUD, "Magical power, soulflow and bits")
		.description("Magical power (from the accessory bag), soulflow (from the Soulflow item) and bits.")
		.defaultEnabled(false));
	static final BoolSetting SHOW_MP = Settings.register(new BoolSetting("hud.stats.mp", Category.HUD, "Show magical power", true).parent(FEATURE));
	static final BoolSetting SHOW_SOULFLOW = Settings.register(new BoolSetting("hud.stats.soulflow", Category.HUD, "Show soulflow", true).parent(FEATURE));
	static final BoolSetting SHOW_BITS = Settings.register(new BoolSetting("hud.stats.bits", Category.HUD, "Show bits", true).parent(FEATURE));

	private static final DataStore<Data> STORE = DataStore.ofProfile("hud_stats", Data.class, Data::new);
	private static int frames;

	private StatsWidget() {}

	static void init() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!FEATURE.isEnabled() || ++frames % 20 != 0) return;
			if (!BAG_TITLE.matcher(ContainerHooks.title(screen)).matches()) return;
			for (Slot s : screen.getMenu().slots) {
				if (!ContainerHooks.isContainerSlot(s) || s.getItem().isEmpty()) continue;
				int mp = (int) Math.round(readNumber(s.getItem(), MAGICAL_POWER));
				if (mp > 0 && mp != STORE.get().magicalPower) {
					STORE.get().magicalPower = mp;
					STORE.markDirty();
				}
			}
		});
		TextHud.of("hud.stats", "Magical power / soulflow / bits", StatsWidget::lines)
			.refreshTicks(20)
			.minWidth(100)
			.at(0.01f, 0.34f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	/** First number captured by {@code p} on any lore line, or NaN. */
	private static double readNumber(ItemStack stack, Pattern p) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return Double.NaN;
		for (Component line : lore.lines()) {
			Matcher m = p.matcher(TextUtil.strip(line.getString()).strip());
			if (m.matches()) return TextUtil.parseNumber(m.group(1));
		}
		return Double.NaN;
	}

	private static List<Component> lines() {
		Data d = STORE.get();
		Minecraft mc = Minecraft.getInstance();
		if (SHOW_SOULFLOW.enabled() && mc.player != null) {
			Inventory inv = mc.player.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack st = inv.getItem(i);
				if (st.isEmpty() || !st.getHoverName().getString().contains("Soulflow")) continue;
				double v = readNumber(st, SOULFLOW);
				if (!Double.isNaN(v) && Math.round(v) != d.soulflow) {
					d.soulflow = Math.round(v);
					STORE.markDirty();
				}
			}
		}
		List<Component> out = new ArrayList<>(3);
		if (SHOW_MP.enabled() && d.magicalPower >= 0) out.add(Component.literal(HudFormat.line("Magical power", "§6" + TextUtil.formatCoins(d.magicalPower))));
		if (SHOW_SOULFLOW.enabled() && d.soulflow >= 0) out.add(Component.literal(HudFormat.line("Soulflow", "§3" + TextUtil.formatCoins(d.soulflow))));
		if (SHOW_BITS.enabled() && ProfileState.bits() >= 0) out.add(Component.literal(HudFormat.line("Bits", "§b" + TextUtil.formatCoins(ProfileState.bits()))));
		return out;
	}
}
