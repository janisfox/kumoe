package dev.janisfox.hudwidgets;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Movement speed, and the nearby player counter for Legion / Bobbin' Time. */
final class MovementWidgets {
	// Example (tab list stats widget): "Speed: ✦400"
	private static final Pattern TAB_SPEED = Patterns.compile("hudwidgets.MovementWidgets.TAB_SPEED", "^Speed:\\s*\\S?\\s*(\\d+)$");
	private static final int COUNT_TICKS = 10;

	static final Feature SPEED = Features.register(new Feature("hud.speed", Category.HUD, "Movement speed")
		.description("Your speed stat (tab list) or the walking speed attribute when the tab list has no stats widget.")
		.defaultEnabled(false));
	static final Feature LEGION = Features.register(new Feature("hud.legion", Category.HUD, "Legion / Bobbin' Time counter")
		.description("Players near you, for Legion and Bobbin' Time. NPCs and fake players are not counted.")
		.defaultEnabled(false));
	static final IntSetting RADIUS = Settings.register(new IntSetting("hud.legion.radius", Category.HUD, "Radius", 30, 5, 60)
		.format(v -> v + " blocks")
		.description("Legion works within 30 blocks. Bobbin' Time uses a smaller radius, lower this for it.").parent(LEGION));

	private static int lastCount = -1;
	private static List<Component> legionLines = List.of();

	private MovementWidgets() {}

	static void init() {
		TextHud.of("hud.speed", "Movement speed", MovementWidgets::speedLines)
			.refreshTicks(10)
			.minWidth(70)
			.at(0.01f, 0.28f)
			.showWhen(() -> SPEED.isEnabled() && SkyBlock.inSkyBlock())
			.register();
		TextHud.of("hud.legion", "Legion / Bobbin' Time", MovementWidgets::legionLines)
			.refreshTicks(COUNT_TICKS)
			.minWidth(90)
			.at(0.01f, 0.22f)
			.showWhen(() -> LEGION.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static List<Component> speedLines() {
		Minecraft mc = Minecraft.getInstance();
		int speed = -1;
		for (String line : SkyBlock.tabLines()) {
			Matcher m = TAB_SPEED.matcher(line.strip());
			if (m.matches()) {
				speed = Integer.parseInt(m.group(1));
				break;
			}
		}
		if (speed < 0 && mc.player != null) speed = (int) Math.round(mc.player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1000);
		return speed < 0 ? List.of() : List.of(Component.literal(HudFormat.line("Speed", "§f✦" + speed)));
	}

	private static List<Component> legionLines() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return List.of();
		double r2 = (double) RADIUS.get() * RADIUS.get();
		int n = 0;
		for (Player p : mc.level.players()) {
			if (p == mc.player || p.getUUID().version() != 4) continue; // NPCs use other UUID versions
			if (p.distanceToSqr(mc.player) <= r2) n++;
		}
		if (n != lastCount) {
			lastCount = n;
			legionLines = List.of(Component.literal(HudFormat.line("Players nearby", "§f" + n + " §7(" + RADIUS.get() + "m)")));
		}
		return legionLines;
	}
}
