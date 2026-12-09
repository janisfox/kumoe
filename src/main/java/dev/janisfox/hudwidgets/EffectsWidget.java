package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffectInstance;

/**
 * Active potion effects, God Potion and Booster Cookie, read from the tab list; the vanilla mob effects are the
 * fallback when the tab list shows nothing.
 */
final class EffectsWidget {
	/** Tab list header: {@code "Active Effects"} or {@code "Active Effects: (3)"}. */
	private static final Pattern EFFECTS_HEADER = Patterns.compile("hudwidgets.EffectsWidget.EFFECTS_HEADER", "^Active Effects\\b.*$");
	/** Tab list: {@code "You have a God Potion active! 22:10:15"}. */
	private static final Pattern GOD_POTION = Patterns.compile("hudwidgets.EffectsWidget.GOD_POTION", "^You have a God Potion active! (\\S+)$");
	/** Tab list effect row: {@code "Strength VII 08:03"} or {@code "Speed 3 1:02:03"}. */
	private static final Pattern EFFECT_ROW = Patterns.compile("hudwidgets.EffectsWidget.EFFECT_ROW", "^(.+?) (\\d+:\\d{2}(?::\\d{2})?)$");
	/** Tab list: {@code "Cookie Buff"} (value on the next line) or {@code "Cookie Buff: 3d 22h"}. */
	private static final Pattern COOKIE = Patterns.compile("hudwidgets.EffectsWidget.COOKIE", "^Cookie Buff:?\\s*(.*)$");
	private static final int MAX_EFFECTS = 8;

	static final Feature FEATURE = Features.register(new Feature("hud.effects", Category.HUD, "Active effects")
		.description("Potion effects with time left, God Potion and Booster Cookie."));
	static final BoolSetting COOKIE_SHOW = Settings.register(new BoolSetting("hud.effects.cookie", Category.HUD, "Show Booster Cookie", true).parent(FEATURE));
	static final BoolSetting VANILLA = Settings.register(new BoolSetting("hud.effects.vanilla", Category.HUD, "Fall back to vanilla effects", true)
		.description("List the Minecraft status effects when the tab list has no effect info.").parent(FEATURE));

	private EffectsWidget() {}

	static void init() {
		TextHud.of("hud.effects", "Active effects", EffectsWidget::lines)
			.title("Effects")
			.refreshTicks(20)
			.minWidth(90)
			.at(0.01f, 0.58f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static List<Component> lines() {
		List<String> tab = SkyBlock.tabLines();
		List<Component> out = new ArrayList<>();
		String cookie = null;
		int effects = 0;
		for (int i = 0; i < tab.size(); i++) {
			String line = tab.get(i);
			Matcher god = GOD_POTION.matcher(line);
			if (god.matches()) {
				out.add(Component.literal("§dGod Potion §r" + god.group(1)));
				effects++;
				continue;
			}
			if (EFFECTS_HEADER.matcher(line).matches()) {
				for (int j = i + 1; j < tab.size() && effects < MAX_EFFECTS; j++) {
					Matcher god2 = GOD_POTION.matcher(tab.get(j));
					Matcher row = EFFECT_ROW.matcher(tab.get(j));
					if (god2.matches()) {
						out.add(Component.literal("§dGod Potion §r" + god2.group(1)));
					} else if (row.matches()) {
						out.add(Component.literal("§7" + row.group(1) + " §r" + row.group(2)));
					} else {
						break;
					}
					effects++;
					i = j;
				}
				continue;
			}
			Matcher c = COOKIE.matcher(line);
			if (c.matches() && cookie == null) {
				String value = c.group(1).trim();
				if (value.isEmpty() && i + 1 < tab.size()) value = tab.get(i + 1);
				cookie = value;
			}
		}
		if (COOKIE_SHOW.enabled() && cookie != null && !cookie.isEmpty()) {
			boolean off = cookie.toLowerCase().startsWith("not active");
			out.add(Component.literal("§6Cookie §r" + (off ? "§8inactive" : cookie)));
		}
		if (effects == 0 && VANILLA.enabled()) addVanilla(out);
		return out;
	}

	private static void addVanilla(List<Component> out) {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return;
		Collection<MobEffectInstance> active = p.getActiveEffects();
		int n = 0;
		for (MobEffectInstance e : active) {
			if (n++ >= MAX_EFFECTS) break;
			String name = e.getEffect().value().getDisplayName().getString();
			String level = e.getAmplifier() > 0 ? " " + (e.getAmplifier() + 1) : "";
			String time = e.isInfiniteDuration() ? "∞" : HudFormat.duration(e.getDuration() / 20);
			out.add(Component.literal("§7" + name + level + " §r" + time));
		}
	}
}
