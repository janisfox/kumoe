package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Ability cooldown timers. An ability use is recognised from the action bar mana message; its cooldown length is read
 * from the item lore (searching the held item, then the rest of the inventory) and remembered per ability name.
 */
final class AbilityWidget {
	/** {@code "-50 Mana (Instant Transmission)"}, possibly surrounded by health/defense text. */
	private static final Pattern MANA_USE = Patterns.compile("hudwidgets.AbilityWidget.MANA_USE", ".*?-[\\d,]+ Mana \\(([^)]+)\\).*");
	/** {@code "This ability is on cooldown for 5s."} */
	private static final Pattern ON_COOLDOWN = Patterns.compile("hudwidgets.AbilityWidget.ON_COOLDOWN", "^This ability is on cooldown for (\\d+(?:\\.\\d+)?)s\\.?$");
	/** Lore: {@code "Ability: Instant Transmission  RIGHT CLICK"}. */
	private static final Pattern LORE_ABILITY = Patterns.compile("hudwidgets.AbilityWidget.LORE_ABILITY", "^Ability: (.+?)(?:\\s+[A-Z][A-Z ]+)?$");
	/** Lore: {@code "Cooldown: 10s"} or {@code "Cooldown: 1.5s"}. */
	private static final Pattern LORE_COOLDOWN = Patterns.compile("hudwidgets.AbilityWidget.LORE_COOLDOWN", "^Cooldown: (\\d+(?:\\.\\d+)?)s$");

	private static final long RETRIGGER_GUARD_MS = 3000; // the mana text stays on the action bar for a while
	private static final long READY_SHOW_MS = 1500;

	static final Feature FEATURE = Features.register(new Feature("hud.abilities", Category.HUD, "Ability cooldowns")
		.description("Remaining cooldown of the abilities you used. Cooldown lengths come from the item lore."));
	static final BoolSetting SHOW_READY = Settings.register(new BoolSetting("hud.abilities.ready", Category.HUD, "Show \"ready\" briefly", true)
		.description("Keep an ability on the list for a moment after its cooldown ends.").parent(FEATURE));

	private static final Map<String, Long> END = new LinkedHashMap<>();
	private static final Map<String, Long> STARTED = new HashMap<>();
	private static final Map<String, Double> KNOWN_COOLDOWN = new HashMap<>();

	private AbilityWidget() {}

	static void init() {
		ChatHooks.onActionBar(MANA_USE, AbilityWidget::onManaUse);
		ChatHooks.onChat(ON_COOLDOWN, AbilityWidget::onCooldownMessage);
		TextHud.of("hud.abilities", "Ability cooldowns", AbilityWidget::lines)
			.refreshTicks(2)
			.minWidth(80)
			.at(0.01f, 0.34f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static void onManaUse(Matcher m) {
		if (!FEATURE.isEnabled()) return;
		String name = m.group(1).trim();
		long now = System.currentTimeMillis();
		Long started = STARTED.get(name);
		if (started != null && now - started < RETRIGGER_GUARD_MS) return;
		double cooldown = findCooldown(name);
		if (Double.isNaN(cooldown)) return;
		STARTED.put(name, now);
		END.remove(name);
		END.put(name, now + (long) (cooldown * 1000));
	}

	private static void onCooldownMessage(Matcher m) {
		if (!FEATURE.isEnabled()) return;
		double seconds = Double.parseDouble(m.group(1));
		LocalPlayer p = Minecraft.getInstance().player;
		String name = "Ability";
		if (p != null) {
			String held = abilityName(p.getMainHandItem());
			if (held != null) name = held;
		}
		long now = System.currentTimeMillis();
		END.remove(name);
		END.put(name, now + (long) (seconds * 1000));
	}

	/** Cooldown in seconds of the named ability, from the lore of the held item, then the inventory, then memory. NaN if unknown. */
	private static double findCooldown(String ability) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null) {
			double c = cooldownIn(p.getMainHandItem(), ability);
			if (Double.isNaN(c)) {
				for (int i = 0; i < p.getInventory().getContainerSize() && Double.isNaN(c); i++) {
					c = cooldownIn(p.getInventory().getItem(i), ability);
				}
			}
			if (!Double.isNaN(c)) {
				KNOWN_COOLDOWN.put(ability, c);
				return c;
			}
		}
		return KNOWN_COOLDOWN.getOrDefault(ability, Double.NaN);
	}

	private static double cooldownIn(ItemStack stack, String ability) {
		ItemLore lore = stack.isEmpty() ? null : stack.get(DataComponents.LORE);
		if (lore == null) return Double.NaN;
		boolean inAbility = false;
		for (Component line : lore.lines()) {
			String text = TextUtil.strip(line.getString()).trim();
			if (text.startsWith("Ability:")) {
				Matcher m = LORE_ABILITY.matcher(text);
				inAbility = m.matches() && m.group(1).equalsIgnoreCase(ability);
			} else if (inAbility) {
				Matcher m = LORE_COOLDOWN.matcher(text);
				if (m.matches()) return Double.parseDouble(m.group(1));
			}
		}
		return Double.NaN;
	}

	private static String abilityName(ItemStack stack) {
		ItemLore lore = stack.isEmpty() ? null : stack.get(DataComponents.LORE);
		if (lore == null) return null;
		for (Component line : lore.lines()) {
			Matcher m = LORE_ABILITY.matcher(TextUtil.strip(line.getString()).trim());
			if (m.matches()) return m.group(1);
		}
		return null;
	}

	private static List<Component> lines() {
		if (END.isEmpty()) return List.of();
		long now = System.currentTimeMillis();
		List<Component> out = new ArrayList<>(END.size());
		for (Iterator<Map.Entry<String, Long>> it = END.entrySet().iterator(); it.hasNext();) {
			Map.Entry<String, Long> e = it.next();
			long left = e.getValue() - now;
			if (left > 0) {
				out.add(Component.literal("§7" + e.getKey() + " §e" + String.format("%.1fs", left / 1000.0)));
			} else if (SHOW_READY.enabled() && -left < READY_SHOW_MS) {
				out.add(Component.literal("§7" + e.getKey() + " §aready"));
			} else {
				it.remove();
			}
		}
		return out;
	}
}
