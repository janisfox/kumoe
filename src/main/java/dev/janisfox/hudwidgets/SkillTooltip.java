package dev.janisfox.hudwidgets;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Skill progress in the Skills menu: XP left to the next level and, if you trained that skill this session, the time
 * it takes at your current XP per hour ({@link SkillXpWidget}). Works with Roman and Arabic level numbers.
 */
final class SkillTooltip {
	static final Feature FEATURE = Features.register(new Feature("hud.skill_tooltip", Category.HUD, "Skill progress tooltips")
		.description("In the Skills menu, adds XP left to the next level and the time to reach it at your current XP/h."));

	/** Lore: {@code "Progress to Level XXVI: 45.2%"} or {@code "Progress to Level 26: 45.2%"}. */
	private static final Pattern PROGRESS = Patterns.compile("hudwidgets.SkillTooltip.PROGRESS", "^Progress to Level ([IVXLCDM]+|\\d+): [\\d.]+%$");
	/** Line under the progress bar: {@code "--------- 1,234.5/5,000"} (also with k/M suffixes). */
	private static final Pattern XP = Patterns.compile("hudwidgets.SkillTooltip.XP", "([\\d,.]+[kKmMbB]?)/([\\d,.]+[kKmMbB]?)\\s*$");
	/** Skill item names: {@code "Farming XXV"}, {@code "Farming 25"}, {@code "Runecrafting"}. */
	private static final Pattern NAME = Patterns.compile("hudwidgets.SkillTooltip.NAME", "^([A-Z][a-z]+)(?: (?:[IVXLCDM]+|\\d+))?$");

	private SkillTooltip() {}

	static void init() {
		Safe.tooltip((stack, context, flag, lines) -> {
			if (!FEATURE.isEnabled() || !SkyBlock.inSkyBlock()) return;
			Matcher name = NAME.matcher(TextUtil.strip(stack.getHoverName().getString()).trim());
			if (!name.matches()) return;
			Component extra = line(name.group(1), lines);
			if (extra != null) lines.add(extra);
		});
	}

	private static Component line(String skill, List<Component> lines) {
		boolean seen = false;
		boolean roman = false;
		for (Component line : lines) {
			String t = TextUtil.strip(line.getString()).trim();
			if (!seen) {
				Matcher p = PROGRESS.matcher(t);
				if (p.matches()) {
					seen = true;
					roman = !Character.isDigit(p.group(1).charAt(0));
				}
				continue;
			}
			Matcher m = XP.matcher(t);
			if (!m.find()) continue;
			double cur = TextUtil.parseNumber(m.group(1)), max = TextUtil.parseNumber(m.group(2));
			if (Double.isNaN(cur) || Double.isNaN(max) || max <= cur) return null;
			double left = max - cur;
			double rate = SkillXpWidget.perHour(skill);
			StringBuilder sb = new StringBuilder();
			// The pet XP line already covers Arabic numbers when it is on; avoid saying "XP left" twice.
			if (roman || !dev.janisfox.misc.MiscModule.PET_XP.isEnabled()) sb.append("§7XP left: §e").append(TextUtil.formatCoins(left));
			if (rate > 0) {
				if (!sb.isEmpty()) sb.append("  ");
				long minutes = (long) Math.ceil(left / rate * 60);
				sb.append("§7at ").append(TextUtil.formatCoinsShort(rate)).append("/h: §e").append(duration(minutes));
			}
			return sb.isEmpty() ? null : Component.literal(sb.toString());
		}
		return null;
	}

	private static String duration(long minutes) {
		if (minutes < 60) return minutes + "m";
		long h = minutes / 60;
		if (h < 48) return h + "h " + (minutes % 60) + "m";
		return (h / 24) + "d " + (h % 24) + "h";
	}
}
