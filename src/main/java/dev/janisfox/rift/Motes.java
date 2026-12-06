package dev.janisfox.rift;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Motes: stack total in tooltips, motes gained per session, and motes orbs found from their particle trail
 * (highlight only).
 */
final class Motes {
	/** Tooltip line: {@code "Motes Sell Price: 1,234 Motes"} (unverified). */
	private static final Pattern SELL = Pattern.compile("^Motes Sell Price: ([\\d,.]+) Motes?$");
	/** Chat: {@code "ORB! Picked up +120 Motes (x2)"} (from the reference's colored form, unverified). */
	private static final Pattern PICKED_UP = Pattern.compile("^ORB! Picked up \\+.* Motes.*");

	private static final RateTracker RATE = new RateTracker();
	private static final List<Orb> ORBS = new ArrayList<>();

	/** Particle cluster that behaves like an orb: 60 to 90 particles per second. */
	private static final class Orb {
		Vec3 pos;
		int count;
		final long start = System.currentTimeMillis();
		long last = start;
		boolean picked;

		Orb(Vec3 pos) {
			this.pos = pos;
		}

		boolean isOrb() {
			double age = (last - start) / 1000.0;
			if (age < 0.5) return false;
			double rate = count / age;
			return rate >= 60 && rate <= 90;
		}
	}

	private Motes() {}

	static void init() {
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!RiftModule.MOTES_PRICE.isEnabled() || stack.getCount() <= 1) return;
			for (Component line : lines) {
				Matcher m = SELL.matcher(TextUtil.strip(line.getString()).trim());
				if (!m.matches()) continue;
				double each = TextUtil.parseNumber(m.group(1));
				if (Double.isNaN(each)) return;
				lines.add(Component.literal("§7Stack of " + stack.getCount() + ": §d" + TextUtil.formatCoins(each * stack.getCount()) + " Motes"));
				return;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (!SkyBlock.isOn(Island.THE_RIFT)) return;
			double motes = ProfileState.motes();
			if (motes >= 0 && RiftModule.MOTES_SESSION.isEnabled()) RATE.update(motes);
			long now = System.currentTimeMillis();
			ORBS.removeIf(o -> now > o.last + 2000);
		});
		SkyBlock.onIslandChange(i -> ORBS.clear());
		TextHud.of("rift.motes", "Motes", Motes::lines)
			.title("Motes")
			.refreshTicks(20)
			.minWidth(80)
			.at(0.45f, 0.1f)
			.showWhen(() -> RiftModule.MOTES_SESSION.isEnabled() && SkyBlock.isOn(Island.THE_RIFT) && RATE.isStarted())
			.register();
		ChatHooks.onChat(PICKED_UP, m -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			Orb nearest = null;
			double best = Double.MAX_VALUE;
			for (Orb o : ORBS) {
				double d = o.pos.distanceToSqr(mc.player.position());
				if (d < best) {
					best = d;
					nearest = o;
				}
			}
			if (nearest != null) nearest.picked = true;
		});
		WorldRender.onRender(Motes::render);
	}

	/** Called from the particle mixin on the client thread. */
	static void onParticle(ParticleType<?> type, double x, double y, double z) {
		if (type != ParticleTypes.ENTITY_EFFECT || !RiftModule.MOTES_ORBS.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT)) return;
		Vec3 p = new Vec3(x - 0.5, y, z - 0.5);
		Orb orb = null;
		for (Orb o : ORBS) {
			if (o.pos.distanceToSqr(p) < 9) {
				orb = o;
				break;
			}
		}
		if (orb == null) {
			orb = new Orb(p);
			ORBS.add(orb);
		}
		orb.pos = p;
		orb.last = System.currentTimeMillis();
		orb.count++;
		orb.picked = false;
	}

	private static void render(WorldRender.Ctx ctx) {
		if (!RiftModule.MOTES_ORBS.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT)) return;
		long now = System.currentTimeMillis();
		int color = RiftModule.ORB_COLOR.argb();
		for (Orb o : ORBS) {
			if (!o.isOrb()) continue;
			if (now > o.last + 300) o.picked = true;
			if (o.picked) continue;
			Vec3 c = o.pos.add(0.5, 0.7, 0.5);
			ctx.box(new AABB(c.x - 0.3, c.y - 0.3, c.z - 0.3, c.x + 0.3, c.y + 0.3, c.z + 0.3), (color & 0xFFFFFF) | 0x50000000, color, 2f, true);
			ctx.label(c.add(0, 0.7, 0), "Motes Orb", color, 1f, true, true);
		}
	}

	private static List<Component> lines() {
		if (!RATE.isStarted()) return List.of();
		return List.of(
			Component.literal("§d+" + TextUtil.formatCoinsShort(RATE.total()) + " §7motes"),
			Component.literal("§7" + TextUtil.formatCoinsShort(RATE.perHour()) + "/h"));
	}
}
