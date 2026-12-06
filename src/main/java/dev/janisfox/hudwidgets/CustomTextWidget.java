package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import dev.janisfox.config.StringSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.economy.PurseTracker;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Your own text with placeholders, e.g. {@code Purse: {purse} | {area}}. Lines are separated by {@code \n}; color
 * codes with {@code &} work ({@code &a} green). Unknown placeholders stay as written.
 */
final class CustomTextWidget {
	static final Feature FEATURE = Features.register(new Feature("hud.custom_text", Category.HUD, "Custom text")
		.description("Your own HUD text with placeholders: {purse} {bank} {bits} {motes} {profile} {island} {area} {x} {y} {z} {fps} {ping} {speed} {time}. "
			+ "Separate lines with \\n, use & for color codes.")
		.defaultEnabled(false));
	static final StringSetting TEXT = Settings.register(new StringSetting("hud.custom_text.text", Category.HUD, "Text",
		"&7Purse: &6{purse}\\n&7{area}").maxLength(300).placeholder("Purse: {purse}").parent(FEATURE));

	private static final Map<String, Supplier<String>> PLACEHOLDERS = Map.ofEntries(
		Map.entry("purse", () -> coins(ProfileState.purse() >= 0 ? ProfileState.purse() : PurseTracker.purse())),
		Map.entry("bank", () -> coins(PurseTracker.bank())),
		Map.entry("bits", () -> coins(ProfileState.bits())),
		Map.entry("motes", () -> coins(ProfileState.motes())),
		Map.entry("profile", ProfileState::name),
		Map.entry("island", SkyBlock::islandName),
		Map.entry("area", SkyBlock::area),
		Map.entry("x", () -> pos(0)),
		Map.entry("y", () -> pos(1)),
		Map.entry("z", () -> pos(2)),
		Map.entry("fps", () -> String.valueOf(Minecraft.getInstance().getFps())),
		Map.entry("ping", CustomTextWidget::ping),
		Map.entry("speed", CustomTextWidget::speed),
		Map.entry("time", () -> java.time.LocalTime.now().withNano(0).toString()));

	private CustomTextWidget() {}

	static void init() {
		TextHud.of("hud.custom_text", "Custom text", CustomTextWidget::lines)
			.refreshTicks(10)
			.minWidth(60)
			.at(0.50f, 0.02f)
			.showWhen(() -> FEATURE.isEnabled() && Minecraft.getInstance().level != null)
			.register();
	}

	private static List<Component> lines() {
		String text = TEXT.get();
		if (text.isBlank()) return List.of();
		String[] parts = text.split("\\\\n");
		List<Component> out = new ArrayList<>(parts.length);
		for (String part : parts) out.add(Component.literal(expand(part).replace('&', '§')));
		return out;
	}

	/** Replaces every known {@code {name}} in {@code line}. */
	static String expand(String line) {
		StringBuilder sb = new StringBuilder(line.length() + 16);
		int i = 0;
		while (i < line.length()) {
			int open = line.indexOf('{', i);
			int close = open < 0 ? -1 : line.indexOf('}', open);
			if (open < 0 || close < 0) {
				sb.append(line, i, line.length());
				break;
			}
			sb.append(line, i, open);
			Supplier<String> value = PLACEHOLDERS.get(line.substring(open + 1, close).toLowerCase(java.util.Locale.ROOT));
			if (value != null) sb.append(value.get());
			else sb.append(line, open, close + 1);
			i = close + 1;
		}
		return sb.toString();
	}

	private static String coins(double v) {
		return Double.isNaN(v) || v < 0 ? "?" : TextUtil.formatCoins(v);
	}

	private static String pos(int axis) {
		var p = Minecraft.getInstance().player;
		if (p == null) return "?";
		return String.valueOf((int) Math.floor(axis == 0 ? p.getX() : axis == 1 ? p.getY() : p.getZ()));
	}

	private static String ping() {
		var conn = Minecraft.getInstance().getConnection();
		var p = Minecraft.getInstance().player;
		if (conn == null || p == null) return "?";
		var info = conn.getPlayerInfo(p.getUUID());
		return info == null || info.getLatency() <= 0 ? "?" : String.valueOf(info.getLatency());
	}

	private static String speed() {
		var p = Minecraft.getInstance().player;
		return p == null ? "?" : String.valueOf(Math.round(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) * 1000));
	}
}
