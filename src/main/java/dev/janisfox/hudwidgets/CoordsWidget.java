package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/** Coordinates, facing direction and current island / area. */
final class CoordsWidget {
	private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

	static final Feature FEATURE = Features.register(new Feature("hud.coords", Category.HUD, "Coordinates")
		.description("Your position, facing direction and the current island and area."));
	static final BoolSetting FACING = Settings.register(new BoolSetting("hud.coords.facing", Category.HUD, "Show facing", true)
		.description("Compass direction you are looking at.").parent(FEATURE));
	static final BoolSetting AREA = Settings.register(new BoolSetting("hud.coords.area", Category.HUD, "Show island and area", true)
		.description("Island and area name from the tab list and sidebar.").parent(FEATURE));
	static final BoolSetting ANYWHERE = Settings.register(new BoolSetting("hud.coords.anywhere", Category.HUD, "Show outside SkyBlock", false)
		.description("Also show the coordinates in other worlds and servers.").parent(FEATURE));

	private CoordsWidget() {}

	static void init() {
		TextHud.of("hud.coords", "Coordinates", CoordsWidget::lines)
			.refreshTicks(2)
			.minWidth(70)
			.at(0.01f, 0.02f)
			.showWhen(() -> FEATURE.isEnabled() && (SkyBlock.inSkyBlock() || ANYWHERE.enabled()) && Minecraft.getInstance().player != null)
			.register();
	}

	private static List<Component> lines() {
		LocalPlayer p = Minecraft.getInstance().player;
		if (p == null) return List.of();
		List<Component> out = new ArrayList<>(3);
		StringBuilder sb = new StringBuilder("§7X §r").append(Math.round(p.getX() - 0.5))
			.append(" §7Y §r").append(Math.round(p.getY() - 0.5))
			.append(" §7Z §r").append(Math.round(p.getZ() - 0.5));
		out.add(Component.literal(sb.toString()));
		if (FACING.enabled()) {
			float yaw = p.getYRot();
			out.add(Component.literal("§7Facing §r" + COMPASS[Math.floorMod(Math.round((yaw + 180f) / 45f), 8)]));
		}
		if (AREA.enabled() && SkyBlock.inSkyBlock()) {
			String island = SkyBlock.islandName();
			if (!island.isEmpty()) out.add(Component.literal("§7" + island));
			String area = SkyBlock.area();
			if (!area.isEmpty() && !area.equals(island)) out.add(Component.literal(area));
		}
		return out;
	}
}
