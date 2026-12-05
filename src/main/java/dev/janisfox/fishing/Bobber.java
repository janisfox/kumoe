package dev.janisfox.fishing;

import java.util.List;

import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.AABB;

/**
 * Bobber timer and "fish on" alert. Shows seconds since the cast near the crosshair and alerts when the "!!!" armor
 * stand Hypixel spawns above the bobber appears. Display only: never reels in for the player.
 */
final class Bobber {
	private static FishingHook current;
	private static long castMillis;
	private static boolean bite;
	private static long biteMillis;

	private Bobber() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Bobber::tick);
		TextHud.of("fishing.bobber", "Bobber timer", Bobber::lines)
			.refreshTicks(2)
			.at(0.5f, 0.58f)
			.showWhen(FishingModule.BOBBER::isEnabled)
			.register();
	}

	private static void tick(Minecraft mc) {
		FishingHook hook = mc.player == null ? null : mc.player.fishing;
		if (hook == null || hook.isRemoved()) {
			current = null;
			bite = false;
			return;
		}
		if (hook != current) {
			current = hook;
			castMillis = System.currentTimeMillis();
			bite = false;
		}
		if (bite || !FishingModule.BOBBER.isEnabled() || mc.level == null) return;
		AABB box = hook.getBoundingBox().inflate(1.5, 3.0, 1.5);
		// Hypixel: an invisible armor stand named "!!!" appears above the bobber at the bite.
		List<ArmorStand> stands = mc.level.getEntitiesOfClass(ArmorStand.class, box,
			s -> s.hasCustomName() && s.getCustomName().getString().contains("!!!"));
		if (stands.isEmpty()) return;
		bite = true;
		biteMillis = System.currentTimeMillis();
		if (FishingModule.ALERT.get()) Notify.title(FishingModule.ALERT_TEXT.get(), "", FishingModule.ALERT_SOUND.get());
	}

	private static List<Component> lines() {
		if (current == null) return List.of();
		Theme t = Theme.current;
		if (bite) {
			double s = (biteMillis - castMillis) / 1000.0;
			return List.of(Component.literal("!!! " + String.format(java.util.Locale.ROOT, "%.1fs", s)).withColor(t.accent()));
		}
		double s = (System.currentTimeMillis() - castMillis) / 1000.0;
		return List.of(Component.literal(String.format(java.util.Locale.ROOT, "%.1fs", s)).withColor(t.text()));
	}
}
