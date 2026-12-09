package dev.janisfox.farming;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Garden level, farming fortune, crop milestone and best crops/hour, read from the tab list and scoreboard. Every
 * pattern below is from memory and unverified.
 */
final class GardenInfo {
	/** Tab / scoreboard: {@code Garden Level: 7} or {@code Garden Level: VII}. */
	private static final Pattern LEVEL = Patterns.compile("farming.GardenInfo.LEVEL", "(?i)garden level:?\\s*([\\dIVXL]+)");
	/** Tab: {@code Farming Fortune: ☘1,234.5}. */
	private static final Pattern FORTUNE = Patterns.compile("farming.GardenInfo.FORTUNE", "Farming Fortune:?\\s*☘?\\s*([\\d,.]+)");
	/** Tab milestone widget: {@code Wheat 35: 12.3%}. */
	private static final Pattern MILESTONE = Patterns.compile("farming.GardenInfo.MILESTONE", "^\\s*([A-Z][A-Za-z ]+?) (\\d+): ([\\d.]+)%");
	/** Tab: {@code Speed: ✦123}. */
	private static final Pattern SPEED = Patterns.compile("farming.GardenInfo.SPEED", "^\\s*Speed:?\\s*✦?\\s*(\\d+)");

	private static String level = "", fortune = "", milestone = "";
	private static int speed = -1;
	private static int ticks;
	private static List<Component> lines = List.of();

	private GardenInfo() {}

	static int speed() { return speed; }

	static void init() {
		Safe.endTick(GardenInfo::tick);
		TextHud.of("farming.garden_info", "Garden info", () -> lines)
			.title("Garden")
			.refreshTicks(10)
			.at(0.02f, 0.2f)
			.showWhen(() -> FarmingConfig.GARDEN_INFO.isEnabled() && SkyBlock.isOn(Island.GARDEN))
			.register();
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || !SkyBlock.isOn(Island.GARDEN)) return;
		if (++ticks % 10 != 0) return;
		boolean info = FarmingConfig.GARDEN_INFO.isEnabled();
		if (!info && !FarmingConfig.SPEED_ANGLES.isEnabled()) return;
		read(SkyBlock.tabLines());
		read(SkyBlock.scoreboardLines());
		if (!info) return;
		List<Component> out = new ArrayList<>(5);
		if (!level.isEmpty()) out.add(Component.literal("§7Level: §a" + level));
		if (!fortune.isEmpty()) out.add(Component.literal("§7Fortune: §6☘" + fortune));
		if (!milestone.isEmpty()) out.add(Component.literal("§7Milestone: §f" + milestone));
		Crops c = CropTracker.currentCrop();
		if (c != null) {
			double best = CropTracker.best(c);
			if (best > 0) out.add(Component.literal("§7Best " + c.displayName + ": §f" + TextUtil.formatCoinsShort(best) + "/h"));
		}
		lines = out;
	}

	private static void read(List<String> src) {
		for (String raw : src) {
			String line = TextUtil.clean(raw);
			Matcher m;
			if ((m = LEVEL.matcher(line)).find()) level = m.group(1);
			else if ((m = FORTUNE.matcher(line)).find()) fortune = m.group(1);
			else if ((m = SPEED.matcher(line)).find()) speed = Integer.parseInt(m.group(1));
			else if ((m = MILESTONE.matcher(line)).find()) {
				Crops crop = Crops.byName(m.group(1));
				if (crop != null) milestone = crop.displayName + " " + m.group(2) + " (" + m.group(3) + "%)";
			}
		}
	}
}
