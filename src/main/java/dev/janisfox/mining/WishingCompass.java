package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.Command;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Wishing compass solver (Dwarven Mines / Crystal Hollows). Each use of the compass leaves a trail of particles
 * pointing at the target. The trail of two uses from different spots gives two lines; the point where they come
 * closest is highlighted. Display only. The particle kind (happy villager) is a guess and needs an in-game check.
 */
final class WishingCompass {
	private record Throw(Vec3 origin, Vec3 dir) {}

	private static final long TRAIL_GAP_MS = 700;
	private static final long EXPIRE_MS = 15 * 60_000L;

	private static final List<Vec3> TRAIL = new ArrayList<>();
	private static final List<Throw> THROWS = new ArrayList<>();
	private static volatile Vec3 target;
	private static long lastParticle;
	private static long lastThrow;

	private WishingCompass() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			long now = System.currentTimeMillis();
			synchronized (TRAIL) {
				if (!TRAIL.isEmpty() && now - lastParticle > TRAIL_GAP_MS) finishTrail();
			}
			if (!THROWS.isEmpty() && now - lastThrow > EXPIRE_MS) reset();
		});
		KumoeCommands.sub(() -> ClientCommands.literal("compass")
			.then(ClientCommands.literal("reset").executes(ctx -> {
				reset();
				Notify.chat("Wishing compass throws cleared.");
				return Command.SINGLE_SUCCESS;
			})));
		WorldRender.onRender(ctx -> {
			Vec3 t = target;
			if (t == null || !MiningModule.COMPASS.isEnabled()) return;
			ctx.box(new AABB(t.x - 1, t.y - 1, t.z - 1, t.x + 1, t.y + 1, t.z + 1), 0x40A78BFA, 0xFFA78BFA, 2f, true);
			ctx.label(t.add(0, 1.8, 0), "Compass target", 0xFFFFFFFF, 1f, true, true);
		});
	}

	static void onParticle(double x, double y, double z) {
		if (!MiningModule.COMPASS.isEnabled() || !SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS)) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !SkyBlockItem.idOf(mc.player.getMainHandItem()).equals("WISHING_COMPASS")) return;
		if (mc.player.distanceToSqr(x, y, z) > 40 * 40) return;
		synchronized (TRAIL) {
			TRAIL.add(new Vec3(x, y, z));
			lastParticle = System.currentTimeMillis();
		}
	}

	private static void reset() {
		THROWS.clear();
		target = null;
		synchronized (TRAIL) {
			TRAIL.clear();
		}
	}

	/** Called with the TRAIL lock held. */
	private static void finishTrail() {
		Vec3 first = TRAIL.get(0), far = first;
		for (Vec3 p : TRAIL) if (p.distanceToSqr(first) > far.distanceToSqr(first)) far = p;
		TRAIL.clear();
		Vec3 dir = far.subtract(first);
		if (dir.length() < 3) return;
		dir = dir.normalize();
		lastThrow = System.currentTimeMillis();
		if (!THROWS.isEmpty() && THROWS.get(THROWS.size() - 1).origin().distanceTo(first) < 8) THROWS.remove(THROWS.size() - 1);
		THROWS.add(new Throw(first, dir));
		if (THROWS.size() > 2) THROWS.remove(0);
		if (THROWS.size() == 2) target = closest(THROWS.get(0), THROWS.get(1));
	}

	/** Midpoint of the closest points of two lines; null if they are (nearly) parallel. */
	private static Vec3 closest(Throw a, Throw b) {
		Vec3 w = a.origin().subtract(b.origin());
		double aa = a.dir().dot(a.dir()), bb = a.dir().dot(b.dir()), cc = b.dir().dot(b.dir());
		double d = a.dir().dot(w), e = b.dir().dot(w);
		double den = aa * cc - bb * bb;
		if (Math.abs(den) < 1e-3) return null;
		double s = (bb * e - cc * d) / den, t = (aa * e - bb * d) / den;
		Vec3 p = a.origin().add(a.dir().scale(s)), q = b.origin().add(b.dir().scale(t));
		return p.add(q).scale(0.5);
	}
}
