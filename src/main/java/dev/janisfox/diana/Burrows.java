package dev.janisfox.diana;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.compat.ParticlePackets;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.world.InteractionResult;

/**
 * Burrows seen through their particles, the chain step and the dug-out bookkeeping. Each burrow kind has its own
 * particle signature (type, count, speed and spread); a matching packet makes or refreshes a waypoint on the block
 * under it. A burrow whose particles stop while the player stands near it is removed again.
 */
final class Burrows {
	static final WaypointGroup GROUP = WaypointGroup.of("diana.burrows", "Diana burrows").islands(Island.HUB);

	// Example (stripped): "You dug out a Griffin Burrow! (1/4)", "You finished the Griffin burrow chain! (4/4)"
	private static final Pattern CHAIN = Patterns.compile("diana.Burrows.CHAIN", "^You (?:dug out a|finished the) Griffin [Bb]urrow(?: chain)?! \\((\\d+)/(\\d+)\\)$");
	// Example: "Wow! You dug out 123,456 coins!", "Uh oh! You dug out a Minos Hunter!", "RARE DROP! You dug out a Griffin Feather!"
	private static final Pattern DUG = Patterns.compile("diana.Burrows.DUG", "^(?:.*! )?You (?:dug (?:out|up)|finished the Griffin burrow chain).*$");

	private static final long CLICK_WINDOW_MS = 3000;
	/** Seconds a burrow waypoint is kept without particles when the player is not near it. */
	private static final long KEEP_MS = 60_000;
	private static final double CHECK_RANGE_SQ = 12 * 12;
	private static final long GONE_AFTER_MS = 2500;

	private enum Kind {
		START("Start"), EMPTY("Burrow"), MOB("Mob"), TREASURE("Treasure");

		final String label;

		Kind(String label) {
			this.label = label;
		}

		int color() {
			return switch (this) {
				case START -> DianaModule.COLOR_START.argb();
				case EMPTY -> DianaModule.COLOR_EMPTY.argb();
				case MOB -> DianaModule.COLOR_MOB.argb();
				case TREASURE -> DianaModule.COLOR_TREASURE.argb();
			};
		}
	}

	private static final class Seen {
		final Waypoint wp;
		long last;

		Seen(Waypoint wp, long last) {
			this.wp = wp;
			this.last = last;
		}
	}

	private static final Map<Long, Seen> SEEN = new HashMap<>();
	private static BlockPos lastClick;
	private static long lastClickAt;
	private static int chainStep, chainMax;

	private Burrows() {}

	static void init() {
		ChatHooks.onChat(CHAIN, m -> {
			chainStep = Integer.parseInt(m.group(1));
			chainMax = Integer.parseInt(m.group(2));
			if (chainStep >= chainMax) chainStep = 0;
		});
		ChatHooks.onChat(DUG, m -> onDug());
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide()) click(hit.getBlockPos());
			return InteractionResult.PASS;
		});
		AttackBlockCallback.EVENT.register((player, level, hand, pos, dir) -> {
			if (level.isClientSide()) click(pos);
			return InteractionResult.PASS;
		});
		Safe.endTick(Burrows::tick);
		SkyBlock.onIslandChange(island -> clear());
	}

	private static void click(BlockPos pos) {
		if (!Diana.inHub()) return;
		lastClick = pos.immutable();
		lastClickAt = System.currentTimeMillis();
	}

	// ---------------------------------------------------------------- particles

	static void onParticle(ClientboundLevelParticlesPacket p) {
		if (!DianaModule.BURROWS.isEnabled()) return;
		Kind kind = kindOf(p);
		if (kind == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		BlockPos pos = groundUnder(mc, ParticlePackets.x(p), ParticlePackets.y(p), ParticlePackets.z(p));
		long key = pos.asLong();
		long now = System.currentTimeMillis();
		Seen seen = SEEN.get(key);
		if (seen == null) {
			Waypoint wp = GROUP.add(kind.label, pos.getX(), pos.getY(), pos.getZ(), kind.color());
			SEEN.put(key, new Seen(wp, now));
			SpadeGuess.burrowFound(pos);
			ArrowGuess.burrowFound(pos);
		} else {
			seen.last = now;
			// A start burrow turns into a mob or treasure burrow: keep the most specific name.
			if (kind != Kind.EMPTY && !seen.wp.name.equals(kind.label)) {
				seen.wp.name = kind.label;
				seen.wp.color = kind.color() | 0xFF000000;
			}
		}
	}

	private static boolean near(float v, float target) {
		return Math.abs(v - target) < 0.006f;
	}

	private static Kind kindOf(ClientboundLevelParticlesPacket p) {
		var type = ParticlePackets.particle(p).getType();
		int count = ParticlePackets.count(p);
		float speed = ParticlePackets.maxSpeed(p);
		float dx = ParticlePackets.xDist(p), dy = ParticlePackets.yDist(p), dz = ParticlePackets.zDist(p);
		if (type == ParticleTypes.ENCHANT && count == 5 && near(speed, 0.05f) && near(dx, 0.5f) && near(dy, 0.4f) && near(dz, 0.5f)) return Kind.START;
		if (type == ParticleTypes.ENCHANTED_HIT && count == 4 && near(speed, 0.01f) && near(dx, 0.5f) && near(dy, 0.1f) && near(dz, 0.5f)) return Kind.EMPTY;
		if (type == ParticleTypes.CRIT && count == 3 && near(speed, 0.01f) && near(dx, 0.5f) && near(dy, 0.1f) && near(dz, 0.5f)) return Kind.MOB;
		if (type == ParticleTypes.DRIPPING_LAVA && count == 2 && near(speed, 0.01f) && near(dx, 0.35f) && near(dy, 0.1f) && near(dz, 0.35f)) return Kind.TREASURE;
		return null;
	}

	/** The block a burrow with particles at (x, y, z) sits on: the first solid block at or below the particle. */
	private static BlockPos groundUnder(Minecraft mc, double x, double y, double z) {
		BlockPos p = BlockPos.containing(x, y, z);
		for (int i = 0; i < 3; i++) {
			if (mc.level.isLoaded(p) && !mc.level.getBlockState(p).isAir()) return p;
			p = p.below();
		}
		return BlockPos.containing(x, y - 1, z);
	}

	// ---------------------------------------------------------------- dug out, cleanup

	private static void onDug() {
		if (lastClick == null || System.currentTimeMillis() - lastClickAt > CLICK_WINDOW_MS) return;
		BlockPos dug = lastClick;
		lastClick = null;
		removeNear(dug);
		SpadeGuess.dug(dug);
		ArrowGuess.dug(dug);
		DianaTrackers.onBurrowDug();
	}

	private static void removeNear(BlockPos dug) {
		for (Iterator<Seen> it = SEEN.values().iterator(); it.hasNext();) {
			Seen s = it.next();
			if (Math.abs(s.wp.x - dug.getX()) <= 1 && Math.abs(s.wp.y - dug.getY()) <= 1 && Math.abs(s.wp.z - dug.getZ()) <= 1) {
				GROUP.remove(s.wp);
				it.remove();
			}
		}
		Guesses.removeNear(dug);
	}

	private static void tick(Minecraft mc) {
		if (SEEN.isEmpty() || mc.player == null) return;
		if (!Diana.inHub()) {
			clear();
			return;
		}
		long now = System.currentTimeMillis();
		for (Iterator<Seen> it = SEEN.values().iterator(); it.hasNext();) {
			Seen s = it.next();
			boolean close = Diana.distSq(new BlockPos(s.wp.x, s.wp.y, s.wp.z), mc.player.getX(), mc.player.getY(), mc.player.getZ()) < CHECK_RANGE_SQ;
			long age = now - s.last;
			if ((close && age > GONE_AFTER_MS) || age > KEEP_MS) {
				GROUP.remove(s.wp);
				it.remove();
			}
		}
	}

	/** Forgets everything (world change, command). */
	static void clear() {
		GROUP.clear();
		SEEN.clear();
		Guesses.GROUP.clear();
		chainStep = 0;
		chainMax = 0;
	}

	// ---------------------------------------------------------------- queries

	/** HUD line for the chain, or null when no chain is running. */
	static String chainLine() {
		return chainStep > 0 ? "§7Chain §f" + chainStep + "/" + chainMax : null;
	}
}
