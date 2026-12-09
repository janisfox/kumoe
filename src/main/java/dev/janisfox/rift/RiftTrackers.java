package dev.janisfox.rift;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Vermin tracker, Crux talisman progress and Living Metal suit progress. Display only. */
final class RiftTrackers {
	/** Chat: {@code "You vacuumed a Silverfish!"} (unverified). */
	private static final Pattern VACUUMED = Patterns.compile("rift.RiftTrackers.VACUUMED", "^You vacuumed an? (?:\\S+ )?(Silverfish|Spider|Fly|Mosquito)\\b.*");
	/** Crux lore: {@code "3 Shy: 88/100 kills"} or {@code "4 Puff: MAXED"} (tier may be a digit, roman numeral or dash). */
	private static final Pattern CRUX_LINE = Patterns.compile("rift.RiftTrackers.CRUX_LINE", "^\\s*[IV\\d-]+\\s+(\\w+): (?:(\\d+)/(\\d+)(?: kills)?|MAXED).*");
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

	private static final ProfitTracker VERMIN = new ProfitTracker("rift_vermin", "Vermin", Category.RIFT);
	private static List<Component> crux = List.of(), metal = List.of();
	private static int ticks;

	private RiftTrackers() {}

	static void init() {
		ChatHooks.onChat(VACUUMED, m -> {
			if (!RiftModule.VERMIN.isEnabled()) return;
			String name = m.group(1);
			VERMIN.addCount(name.equals("Mosquito") ? "Fly" : name);
		});
		TrackerHud.register(VERMIN, () -> RiftModule.VERMIN.isEnabled() && SkyBlock.isOn(Island.THE_RIFT), 0.02f, 0.55f);

		Safe.endTick(mc -> {
			if (++ticks < 40) return;
			ticks = 0;
			crux = RiftModule.CRUX.isEnabled() && mc.player != null ? buildCrux(mc) : List.of();
			metal = RiftModule.LIVING_METAL.isEnabled() && mc.player != null ? buildMetal(mc) : List.of();
		});
		TextHud.of("rift.crux", "Crux talisman", () -> crux)
			.title("Crux Talisman").refreshTicks(20).minWidth(90).at(0.80f, 0.3f)
			.showWhen(() -> RiftModule.CRUX.isEnabled() && visible()).register();
		TextHud.of("rift.living_metal", "Living Metal suit", () -> metal)
			.title("Living Metal").refreshTicks(20).minWidth(90).at(0.80f, 0.5f)
			.showWhen(() -> RiftModule.LIVING_METAL.isEnabled() && visible()).register();
	}

	private static boolean visible() {
		return RiftModule.SHOW_ALWAYS.get() ? SkyBlock.inSkyBlock() : SkyBlock.isOn(Island.THE_RIFT);
	}

	private static List<Component> buildCrux(Minecraft mc) {
		ItemStack talisman = null;
		for (ItemStack s : mc.player.getInventory().getNonEquipmentItems()) {
			if (SkyBlockItem.idOf(s).startsWith("CRUX_TALISMAN")) {
				talisman = s;
				break;
			}
		}
		if (talisman == null) return List.of();
		ItemLore lore = talisman.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<Component> out = new ArrayList<>();
		int sum = 0, count = 0;
		for (Component line : lore.lines()) {
			Matcher m = CRUX_LINE.matcher(TextUtil.strip(line.getString()));
			if (!m.matches()) continue;
			int pct;
			String text;
			if (m.group(2) == null) {
				pct = 100;
				text = "§a§lMAXED";
			} else {
				int have = Integer.parseInt(m.group(2)), need = Math.max(1, Integer.parseInt(m.group(3)));
				pct = Math.min(100, have * 100 / need);
				text = "§e" + have + "§7/§a" + need;
			}
			sum += pct;
			count++;
			out.add(Component.literal("§7" + m.group(1) + ": " + text));
		}
		if (count == 0) return List.of();
		out.add(0, Component.literal("§7Total: §a" + sum / count + "%"));
		return out;
	}

	private static List<Component> buildMetal(Minecraft mc) {
		List<Component> out = new ArrayList<>();
		int sum = 0, count = 0;
		for (EquipmentSlot slot : ARMOR) {
			ItemStack s = mc.player.getItemBySlot(slot);
			CompoundTag tag = SkyBlockItem.attributes(s);
			if (tag == null || !SkyBlockItem.idOf(s).startsWith("LIVING_METAL")) continue;
			int pct = Math.min(100, tag.getIntOr("lm_evo", 0));
			sum += pct;
			count++;
			out.add(Component.literal("§7" + TextUtil.strip(s.getHoverName().getString()) + ": " + (pct >= 100 ? "§a§lMAXED" : "§b" + pct + "%")));
		}
		if (count == 0) return List.of();
		out.add(0, Component.literal("§7Total: §a" + sum / count + "%"));
		return out;
	}
}
