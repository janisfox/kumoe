package dev.janisfox.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Smaller fishing helpers: golden fish timer, Totem of Corruption display and thunder spark highlight.
 * Display and highlight only.
 */
final class FishingExtras {
	/** Chat: {@code "You spot a Golden Fish surface from beneath the lava!"} (wording from memory). */
	private static final Pattern GOLDEN_SPOT = Patterns.compile("fishing.FishingExtras.GOLDEN_SPOT", "^You spot a Golden Fish surface from beneath the lava!$");
	/** Chat: {@code "The Golden Fish swims back beneath the lava..."}. */
	private static final Pattern GOLDEN_GONE = Patterns.compile("fishing.FishingExtras.GOLDEN_GONE", "^The Golden Fish swims back beneath the lava\\.*$");
	/** Chat: {@code "TROPHY FISH! You caught a Golden Fish GOLD."}. */
	private static final Pattern GOLDEN_CAUGHT = Patterns.compile("fishing.FishingExtras.GOLDEN_CAUGHT", "^TROPHY FISH! You caught an? Golden Fish.*$");

	/** The golden fish can show up after this long of uninterrupted lava fishing. */
	private static final long GOLDEN_AFTER = 180_000;
	/** A pause this long resets the golden fish streak. */
	private static final long GOLDEN_RESET = 120_000;
	/** Armor stand text: {@code "Totem of Corruption"} with {@code "Remaining: 1m 12s"} / {@code "Owner: Name"} around it. */
	private static final String TOTEM = "Totem of Corruption";

	private static long streakStart, lastHook;
	private static boolean goldenSpotted;
	private static List<Component> totemLines = List.of();
	private static List<Vec3> sparks = List.of();
	private static int ticks;

	private FishingExtras() {}

	static void init() {
		ChatHooks.onChat(GOLDEN_SPOT, m -> {
			if (FishingModule.GOLDEN.isEnabled() && FishingActivity.active()) {
				goldenSpotted = true;
				Notify.title("Golden Fish", "It surfaced!", FishingModule.ALERT_SOUND.get());
			}
		});
		ChatHooks.onChat(GOLDEN_GONE, m -> reset());
		ChatHooks.onChat(GOLDEN_CAUGHT, m -> reset());
		Safe.endTick(FishingExtras::tick);
		TextHud.of("fishing.golden", "Golden fish timer", FishingExtras::goldenLines)
			.refreshTicks(10)
			.minWidth(90)
			.at(0.5f, 0.72f)
			.showWhen(() -> FishingModule.GOLDEN.isEnabled() && streakStart > 0)
			.register();
		TextHud.of("fishing.totem", "Totem of Corruption", () -> totemLines)
			.title("Totem")
			.refreshTicks(10)
			.minWidth(100)
			.at(0.01f, 0.3f)
			.showWhen(() -> FishingModule.TOTEM.isEnabled() && !totemLines.isEmpty())
			.register();
		WorldRender.onRender(ctx -> {
			if (!FishingModule.SPARKS.isEnabled()) return;
			int argb = FishingModule.SPARK_COLOR.argb() | 0xFF000000;
			for (Vec3 p : sparks) {
				ctx.box(new AABB(p.x - 0.4, p.y, p.z - 0.4, p.x + 0.4, p.y + 1.2, p.z + 0.4), argb & 0x50FFFFFF, argb, 2f, true);
			}
		});
	}

	private static void reset() {
		streakStart = 0;
		goldenSpotted = false;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		long now = System.currentTimeMillis();
		if (mc.player.fishing != null && mc.player.fishing.isInLava()) {
			if (streakStart == 0 || now - lastHook > GOLDEN_RESET) streakStart = now;
			lastHook = now;
		} else if (streakStart > 0 && now - lastHook > GOLDEN_RESET) reset();

		if (++ticks < 10) return;
		ticks = 0;
		boolean totem = FishingModule.TOTEM.isEnabled(), spark = FishingModule.SPARKS.isEnabled();
		if (!totem && !spark) {
			totemLines = List.of();
			sparks = List.of();
			return;
		}
		List<ArmorStand> stands = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) if (e instanceof ArmorStand s) stands.add(s);
		if (totem) scanTotem(stands);
		if (spark) scanSparks(stands);
	}

	private static void scanTotem(List<ArmorStand> stands) {
		ArmorStand base = null;
		for (ArmorStand s : stands) {
			if (s.hasCustomName() && TextUtil.strip(s.getCustomName().getString()).contains(TOTEM)) {
				base = s;
				break;
			}
		}
		if (base == null) {
			totemLines = List.of();
			return;
		}
		List<Component> out = new ArrayList<>(3);
		Theme t = Theme.current;
		for (ArmorStand s : stands) {
			if (!s.hasCustomName() || Math.abs(s.getY() - base.getY()) > 2.5) continue;
			double dx = s.getX() - base.getX(), dz = s.getZ() - base.getZ();
			if (dx * dx + dz * dz > 1) continue;
			out.add(Component.literal(TextUtil.strip(s.getCustomName().getString()).trim()).withColor(t.text()));
		}
		totemLines = out;
	}

	private static void scanSparks(List<ArmorStand> stands) {
		boolean thunder = false;
		for (SkyBlockMob m : MobDetector.mobs()) if (m.name().equals("Thunder")) thunder = true;
		List<Vec3> found = new ArrayList<>(4);
		for (ArmorStand s : stands) {
			boolean named = s.hasCustomName() && TextUtil.strip(s.getCustomName().getString()).contains("Thunder Spark");
			// The sparks are small armor stands wearing a skull; only trusted while a Thunder is around.
			boolean skull = thunder && !s.hasCustomName() && s.getItemBySlot(EquipmentSlot.HEAD).is(Items.PLAYER_HEAD);
			if (named || skull) found.add(s.position());
		}
		sparks = found;
	}

	private static List<Component> goldenLines() {
		Theme t = Theme.current;
		long ms = System.currentTimeMillis() - streakStart;
		if (goldenSpotted) return List.of(Component.literal("Golden Fish is here!").withColor(t.accent()));
		long left = (GOLDEN_AFTER - ms) / 1000;
		if (left <= 0) return List.of(Component.literal("Golden Fish possible").withColor(t.accent()));
		return List.of(Component.literal("Golden Fish in " + left / 60 + "m " + left % 60 + "s").withColor(t.textMuted()));
	}
}
