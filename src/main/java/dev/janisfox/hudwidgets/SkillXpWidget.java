package dev.janisfox.hudwidgets;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Skill XP tracker fed from the action bar: XP per hour per skill and the time to the next level.
 *
 * <p>Hypixel repeats the same action bar text for a few seconds, so a gain is only counted when the XP counter (or
 * percentage) moved since the last message of that skill.
 */
final class SkillXpWidget {
	/** {@code "+12.5 Farming (1,234/5,000)"} or {@code "+12.5 Farming (45.6%)"}, possibly surrounded by health/mana text. */
	private static final Pattern GAIN = Patterns.compile("hudwidgets.SkillXpWidget.GAIN", 
		".*?\\+([\\d,.]+) ([A-Za-z]+) \\((?:([\\d,.]+[kKmMbB]?)/([\\d,.]+[kKmMbB]?)|([\\d.]+)%)\\).*");

	static final Feature FEATURE = Features.register(new Feature("hud.skillxp", Category.HUD, "Skill XP tracker")
		.description("XP per hour and time to the next level for the skill you are training, read from the action bar."));
	static final IntSetting IDLE = Settings.register(new IntSetting("hud.skillxp.idle", Category.HUD, "Hide after idle (seconds)", 30, 0, 300)
		.step(5).format(v -> v == 0 ? "never" : v + "s")
		.description("Hide the widget this long after the last XP gain.").parent(FEATURE));
	static final BoolSetting SHOW_ETA = Settings.register(new BoolSetting("hud.skillxp.eta", Category.HUD, "Show time to level", true).parent(FEATURE));
	static final BoolSetting SHOW_TOTAL = Settings.register(new BoolSetting("hud.skillxp.total", Category.HUD, "Show session total", true).parent(FEATURE));
	static final ActionSetting RESET = Settings.register(new ActionSetting("hud.skillxp.reset", Category.HUD, "Reset tracker", "Reset", SkillXpWidget::reset)
		.parent(FEATURE));

	private static final class Skill {
		final String name;
		final RateTracker xp = new RateTracker(Duration.ofSeconds(90));
		final RateTracker pct = new RateTracker(Duration.ofSeconds(90));
		double current = Double.NaN, needed = Double.NaN, percent = Double.NaN;
		double lastGain;
		String lastKey = "";

		Skill(String name) {
			this.name = name;
		}
	}

	private static final Map<String, Skill> SKILLS = new HashMap<>();
	private static Skill last;
	private static long lastGainMillis;

	private SkillXpWidget() {}

	static void init() {
		ChatHooks.onActionBar(GAIN, SkillXpWidget::onGain);
		TextHud.of("hud.skillxp", "Skill XP", SkillXpWidget::lines)
			.refreshTicks(10)
			.minWidth(80)
			.at(0.01f, 0.20f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	/** Current XP per hour of {@code skill} (e.g. {@code "Farming"}), 0 when not tracked this session. */
	static double perHour(String skill) {
		Skill s = SKILLS.get(skill);
		return s == null ? 0 : s.xp.perHour();
	}

	private static void reset() {
		SKILLS.clear();
		last = null;
	}

	private static void onGain(Matcher m) {
		if (!FEATURE.isEnabled()) return;
		double amount = TextUtil.parseNumber(m.group(1));
		if (Double.isNaN(amount)) return;
		String name = m.group(2);
		Skill s = SKILLS.computeIfAbsent(name, Skill::new);
		last = s;
		boolean known = m.group(3) != null;
		double cur = known ? TextUtil.parseNumber(m.group(3)) : Double.NaN;
		double need = known ? TextUtil.parseNumber(m.group(4)) : Double.NaN;
		double pct = known ? Double.NaN : TextUtil.parseNumber(m.group(5));
		String key = amount + "|" + (known ? m.group(3) : m.group(5));
		if (!key.equals(s.lastKey)) {
			s.lastKey = key;
			s.xp.add(amount);
			if (!known && !Double.isNaN(pct)) s.pct.update(pct);
			lastGainMillis = System.currentTimeMillis();
		}
		s.lastGain = amount;
		s.current = cur;
		s.needed = need;
		s.percent = pct;
	}

	private static List<Component> lines() {
		Skill s = last;
		if (s == null) return List.of();
		int idle = IDLE.value();
		if (idle > 0 && System.currentTimeMillis() - lastGainMillis > idle * 1000L) return List.of();

		List<Component> out = new ArrayList<>(4);
		String progress = !Double.isNaN(s.percent) ? String.format(" §7(%.1f%%)", s.percent)
			: !Double.isNaN(s.needed) ? " §7(" + TextUtil.formatCoinsShort(s.current) + "/" + TextUtil.formatCoinsShort(s.needed) + ")" : "";
		out.add(Component.literal("§7" + s.name + " §r+" + TextUtil.formatCoins(s.lastGain) + progress));
		double perHour = s.xp.perHour();
		out.add(Component.literal(HudFormat.line("XP/h", TextUtil.formatCoinsShort(perHour))));
		if (SHOW_ETA.enabled()) {
			double remaining = Double.NaN, rate = 0;
			if (!Double.isNaN(s.needed) && !Double.isNaN(s.current)) {
				remaining = s.needed - s.current;
				rate = perHour;
			} else if (!Double.isNaN(s.percent)) {
				remaining = 100 - s.percent;
				rate = s.pct.perHour();
			}
			String eta = Double.isNaN(remaining) || rate <= 0 || remaining <= 0 ? "-" : HudFormat.duration((long) (remaining / rate * 3600));
			out.add(Component.literal(HudFormat.line("Next level", eta)));
		}
		if (SHOW_TOTAL.enabled()) out.add(Component.literal(HudFormat.line("Gained", TextUtil.formatCoinsShort(s.xp.total()))));
		return out;
	}
}
