package dev.janisfox.combat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Bestiary progress. Opening a Bestiary menu saves, per mob, the "current/needed" kills from the item lore; the HUD
 * then shows that progress for the mob you are fighting, plus the kills counted since the menu was read (a kill is a
 * name tag that disappears within 20 blocks of you). The lore wording is from memory.
 */
public final class Bestiary {
	/** Saved progress per mob: {current, needed}. */
	public static final class Data {
		public Map<String, long[]> mobs = new TreeMap<>();
	}

	// "Kills: 1,234/2,000", "Progress to Tier 5: 1,234/2,000"
	private static final Pattern PROGRESS = Patterns.compile("combat.Bestiary.PROGRESS", "([\\d,]+)\\s*/\\s*([\\d,]+)");
	// trailing tier: "Zombie 12", "Zombie V"
	private static final Pattern TIER = Patterns.compile("combat.Bestiary.TIER", "\\s+(?:\\d+|[IVXL]+)$");

	private static DataStore<Data> store;
	private static final Map<String, Integer> SINCE = new HashMap<>();
	private static int ticks;

	private Bestiary() {}

	public static void init() {
		store = DataStore.ofProfile("bestiary", Data.class, Data::new);
		MobDetector.onMobDespawn(Bestiary::onDespawn);
		Safe.endTick(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			if (CombatSettings.BESTIARY.isEnabled() && mc.gui.screen() instanceof AbstractContainerScreen<?> screen
				&& ContainerHooks.title(screen).contains("Bestiary")) read(screen);
		});
		TextHud.of("combat.bestiary", "Bestiary", Bestiary::lines)
			.title("Bestiary")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.02f, 0.75f)
			.showWhen(() -> CombatSettings.BESTIARY.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static void onDespawn(SkyBlockMob mob) {
		Minecraft mc = Minecraft.getInstance();
		if (!CombatSettings.BESTIARY.isEnabled() || mc.player == null || mob.entity() == null
			|| mob.entity().distanceToSqr(mc.player) > 20 * 20) return;
		SINCE.merge(mob.name().toLowerCase(Locale.ROOT), 1, Integer::sum);
	}

	private static void read(AbstractContainerScreen<?> screen) {
		Data d = store.get();
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			ItemStack stack = slot.getItem();
			ItemLore lore = stack.get(DataComponents.LORE);
			if (lore == null) continue;
			for (Component line : lore.lines()) {
				Matcher m = PROGRESS.matcher(TextUtil.strip(line.getString()));
				if (!m.find()) continue;
				String name = TIER.matcher(TextUtil.strip(stack.getHoverName().getString()).strip()).replaceFirst("");
				String key = name.toLowerCase(Locale.ROOT);
				d.mobs.put(key, new long[] {(long) TextUtil.parseNumber(m.group(1)), (long) TextUtil.parseNumber(m.group(2))});
				SINCE.remove(key);
				break;
			}
		}
		store.save();
	}

	private static List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || store == null) return List.of();
		SkyBlockMob nearest = null;
		double best = 15 * 15;
		for (SkyBlockMob mob : MobDetector.mobs()) {
			if (mob.entity() == null) continue;
			double dist = mob.entity().distanceToSqr(mc.player);
			if (dist < best && store.get().mobs.containsKey(mob.name().toLowerCase(Locale.ROOT))) {
				best = dist;
				nearest = mob;
			}
		}
		if (nearest == null) return List.of();
		String key = nearest.name().toLowerCase(Locale.ROOT);
		long[] p = store.get().mobs.get(key);
		long cur = p[0] + SINCE.getOrDefault(key, 0);
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>(2);
		out.add(Component.literal(nearest.name()).withStyle(s -> s.withColor(t.accent() & 0xFFFFFF)));
		out.add(Component.literal(TextUtil.formatCoins(cur) + " / " + TextUtil.formatCoins(p[1])
			+ (p[1] > 0 ? String.format(Locale.ROOT, " (%.0f%%)", Math.min(100.0, cur * 100.0 / p[1])) : "")));
		return out;
	}
}
