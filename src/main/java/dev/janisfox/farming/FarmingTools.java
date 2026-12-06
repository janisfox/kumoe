package dev.janisfox.farming;

import java.util.EnumMap;
import java.util.Map;

import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Small player-side helpers: optimal speed and yaw/pitch display, the hold-to-lower-sensitivity key, lane switch notice
 * and plot borders. Nothing here aims, moves or clicks: the sensitivity key only scales the mouse sensitivity setting
 * while the player holds it, and everything else is display.
 */
final class FarmingTools {
	/** Reference values per crop: speed stat, pitch, yaw note. Remembered from community guides, unverified. */
	private record Ref(int speed, String pitch, String yaw) {}

	private static final Map<Crops, Ref> REF = new EnumMap<>(Crops.class);
	static {
		REF.put(Crops.WHEAT, new Ref(93, "3", "axis aligned"));
		REF.put(Crops.CARROT, new Ref(93, "3", "axis aligned"));
		REF.put(Crops.POTATO, new Ref(93, "3", "axis aligned"));
		REF.put(Crops.NETHER_WART, new Ref(265, "3", "axis aligned"));
		REF.put(Crops.PUMPKIN, new Ref(267, "-58", "axis aligned"));
		REF.put(Crops.MELON, new Ref(367, "-58", "axis aligned"));
		REF.put(Crops.MUSHROOM, new Ref(233, "-45", "axis aligned"));
		REF.put(Crops.COCOA, new Ref(155, "-45", "axis aligned"));
		REF.put(Crops.CACTUS, new Ref(464, "0", "axis aligned"));
		REF.put(Crops.SUGAR_CANE, new Ref(328, "0", "45 degrees"));
	}

	private static double savedSens = -1;
	private static boolean farming;
	private static boolean laneNotified;
	private static List<Component> lines = List.of();
	private static int ticks;

	private FarmingTools() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(FarmingTools::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> restoreSensitivity(mc));
		ClientLifecycleEvents.CLIENT_STOPPING.register(FarmingTools::restoreSensitivity);
		TextHud.of("farming.speed", "Farming speed and angles", () -> lines)
			.title("Angles")
			.refreshTicks(5)
			.at(0.02f, 0.35f)
			.showWhen(() -> FarmingConfig.SPEED_ANGLES.isEnabled() && SkyBlock.isOn(Island.GARDEN) && !lines.isEmpty())
			.register();
		WorldRender.onRender(FarmingTools::render);
	}

	private static void tick(Minecraft mc) {
		sensitivity(mc);
		if (mc.player == null || !SkyBlock.isOn(Island.GARDEN)) return;
		lane();
		if (++ticks % 5 != 0 || !FarmingConfig.SPEED_ANGLES.isEnabled()) return;
		Crops c = CropTracker.isHoldingTool() ? CropTracker.currentCrop() : null;
		Ref r = c == null ? null : REF.get(c);
		if (r == null) {
			lines = List.of();
			return;
		}
		int speed = GardenInfo.speed();
		String sp = speed < 0 ? "?" : (speed >= r.speed ? "§a" : "§c") + speed;
		float yaw = Math.round(mc.player.getYRot() * 10f) / 10f, pitch = Math.round(mc.player.getXRot() * 10f) / 10f;
		lines = List.of(
			Component.literal("§7Speed: " + sp + " §8/ §f" + r.speed),
			Component.literal("§7Pitch: §f" + pitch + " §8/ §f" + r.pitch),
			Component.literal("§7Yaw: §f" + yaw + " §8(" + r.yaw + ")"));
	}

	/** Lowers the sensitivity option while the key is held and puts it back on release. */
	private static void sensitivity(Minecraft mc) {
		boolean held = FarmingConfig.SENS_KEY.isBound() && FarmingConfig.SENS_KEY.mapping().isDown() && mc.gui.screen() == null;
		var option = mc.options.sensitivity();
		if (held && savedSens < 0) {
			savedSens = option.get();
			option.set(Math.max(0.0, Math.min(1.0, savedSens * FarmingConfig.SENS_FACTOR.get())));
		} else if (!held && savedSens >= 0) {
			option.set(savedSens);
			savedSens = -1;
		}
	}

	private static void restoreSensitivity(Minecraft mc) {
		if (savedSens < 0) return;
		mc.options.sensitivity().set(savedSens);
		savedSens = -1;
	}

	private static void lane() {
		if (!FarmingConfig.LANE_NOTIFY.isEnabled()) return;
		long since = CropTracker.sinceLastBreak();
		if (since < 500_000_000L) {
			farming = true;
			laneNotified = false;
		} else if (farming && !laneNotified && since > FarmingConfig.LANE_SECONDS.get() * 1_000_000_000L && since < 30_000_000_000L) {
			laneNotified = true;
			farming = false;
			Notify.toast("Lane switch", "No crops broke for " + FarmingConfig.LANE_SECONDS.get() + " s.", false);
		}
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!FarmingConfig.PLOT_BORDERS.isEnabled() || !SkyBlock.isOn(Island.GARDEN)) return;
		Vec3 cam = ctx.camera();
		int argb = Colors.withAlpha(Theme.current.accent(), 0xFF);
		if (FarmingConfig.PLOT_ALL.get()) {
			for (int p = 1; p <= 24; p++) {
				AABB b = GardenPlots.bounds(p);
				if (b != null) ctx.outlineBox(b, argb, 2f, false);
			}
			return;
		}
		AABB b = GardenPlots.bounds(GardenPlots.plotAt(cam.x, cam.z));
		if (b != null) ctx.outlineBox(b, argb, 2f, false);
	}
}
