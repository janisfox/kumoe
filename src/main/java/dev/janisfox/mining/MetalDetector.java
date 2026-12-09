package dev.janisfox.mining;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Metal detector solver for the Mines of Divan. The detector shows the distance to the chest; from a few readings at
 * different spots the chest is estimated as the point whose distances fit best, and highlighted. Highlight only.
 */
final class MetalDetector {
	/** Action bar: {@code "TREASURE: 12.3m"} (also {@code "Treasure: 12.3m"}). */
	private static final Pattern READING = Patterns.compile("mining.MetalDetector.READING", "(?i)TREASURE:\\s*([\\d.]+)m");
	/** Chat after opening the chest: {@code "You found ..."}; resets the samples. */
	private static final Pattern FOUND = Patterns.compile("mining.MetalDetector.FOUND", "^(?:You found|You've found|You dug up) .*(?:Chest|Treasure).*$");

	private record Sample(Vec3 pos, double dist) {}

	private static final List<Sample> SAMPLES = new ArrayList<>();
	private static volatile Vec3 estimate;
	private static long lastSample;

	private MetalDetector() {}

	static void init() {
		ChatHooks.onActionBar(READING, MetalDetector::onReading);
		ChatHooks.onChat(FOUND, m -> reset());
		KumoeCommands.sub(() -> ClientCommands.literal("metaldetector")
			.then(ClientCommands.literal("reset").executes(ctx -> {
				reset();
				Notify.chat("Metal detector samples cleared.");
				return Command.SINGLE_SUCCESS;
			})));
		WorldRender.onRender(ctx -> {
			Vec3 e = estimate;
			if (e == null || !MiningModule.METAL_DETECTOR.isEnabled()) return;
			ctx.box(new AABB(e.x - 0.5, e.y - 0.5, e.z - 0.5, e.x + 0.5, e.y + 0.5, e.z + 0.5), 0x40A78BFA, 0xFFA78BFA, 2f, true);
			ctx.label(e.add(0, 1.2, 0), "Treasure?", 0xFFFFFFFF, 1f, true, true);
		});
	}

	private static void reset() {
		SAMPLES.clear();
		estimate = null;
	}

	private static void onReading(Matcher m) {
		if (!MiningModule.METAL_DETECTOR.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		long now = System.currentTimeMillis();
		if (now - lastSample > 90_000) reset();
		double d;
		try {
			d = Double.parseDouble(m.group(1));
		} catch (NumberFormatException e) {
			return;
		}
		Vec3 pos = mc.player.position();
		if (!SAMPLES.isEmpty() && SAMPLES.get(SAMPLES.size() - 1).pos().distanceTo(pos) < 2) return;
		lastSample = now;
		SAMPLES.add(new Sample(pos, d));
		if (SAMPLES.size() > 12) SAMPLES.remove(0);
		if (SAMPLES.size() >= 3) solve(d);
	}

	/** Grid search around the last sample within its distance, then refine; picks the best fitting point. */
	private static void solve(double radius) {
		Sample ref = SAMPLES.get(SAMPLES.size() - 1);
		int r = (int) Math.ceil(Math.min(radius, 40) + 2);
		Vec3 best = null;
		double bestErr = Double.MAX_VALUE;
		for (int dx = -r; dx <= r; dx++) {
			for (int dy = -r; dy <= r; dy++) {
				for (int dz = -r; dz <= r; dz++) {
					double err = error(ref.pos().x + dx, ref.pos().y + dy, ref.pos().z + dz);
					if (err < bestErr) {
						bestErr = err;
						best = new Vec3(ref.pos().x + dx, ref.pos().y + dy, ref.pos().z + dz);
					}
				}
			}
		}
		if (best == null) return;
		for (double step = 0.5; step >= 0.125; step /= 2) {
			for (int i = 0; i < 20; i++) {
				Vec3 cur = best;
				double curErr = bestErr;
				for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) for (int c = -1; c <= 1; c++) {
					double x = cur.x + a * step, y = cur.y + b * step, z = cur.z + c * step;
					double err = error(x, y, z);
					if (err < curErr) {
						curErr = err;
						best = new Vec3(x, y, z);
					}
				}
				if (curErr >= bestErr) break;
				bestErr = curErr;
			}
		}
		estimate = best;
	}

	private static double error(double x, double y, double z) {
		double sum = 0;
		for (Sample s : SAMPLES) {
			double dx = s.pos().x - x, dy = s.pos().y - y, dz = s.pos().z - z;
			double e = Math.sqrt(dx * dx + dy * dy + dz * dz) - s.dist();
			sum += e * e;
		}
		return sum;
	}
}
