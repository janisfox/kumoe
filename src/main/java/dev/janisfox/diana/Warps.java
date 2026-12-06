package dev.janisfox.diana;

import dev.janisfox.util.CommandSender;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/**
 * Suggests the hub warp closest to the burrow the player is heading for. The target is the burrow or guess nearest to
 * the player. A warp is suggested only when it saves a minimum distance. The key sends one {@code /warp <name>} per
 * press; it never warps by itself.
 */
final class Warps {
	/** A hub warp point: name for {@code /warp}, approximate landing position. */
	private record Spot(String name, double x, double z) {}

	// Approximate landing points of the hub warps (x, z), enough to compare distances.
	private static final Spot[] SPOTS = {
		new Spot("hub", -2, -69),
		new Spot("castle", -250, 45),
		new Spot("da", 91, 173),
		new Spot("museum", -75, 80),
		new Spot("crypt", -190, -88),
		new Spot("wizard", 42, 69),
	};

	private static String suggestion;
	private static int saving;

	private Warps() {}

	static void init() {
		DianaModule.WARP_KEY.onPress(Warps::press);
	}

	private static void press() {
		if (DianaModule.WARP.isEnabled() && Diana.inHub() && suggestion != null) CommandSender.send("/warp " + suggestion);
	}

	/** Recomputes the suggestion; called a few times a second by the HUD. */
	static void update() {
		suggestion = null;
		Minecraft mc = Minecraft.getInstance();
		Player player = mc.player;
		if (player == null || !DianaModule.WARP.isEnabled() || !Diana.inHub()) return;
		double bestTarget = Double.MAX_VALUE;
		int tx = 0, tz = 0;
		for (var w : Burrows.GROUP.list()) {
			double d = flat(player.getX(), player.getZ(), w.x + 0.5, w.z + 0.5);
			if (d < bestTarget) { bestTarget = d; tx = w.x; tz = w.z; }
		}
		for (var w : Guesses.GROUP.list()) {
			double d = flat(player.getX(), player.getZ(), w.x + 0.5, w.z + 0.5);
			if (d < bestTarget) { bestTarget = d; tx = w.x; tz = w.z; }
		}
		if (bestTarget == Double.MAX_VALUE) return;
		var unlocked = DianaModule.UNLOCKED_WARPS.get();
		double bestWarp = Double.MAX_VALUE;
		for (Spot s : SPOTS) {
			if (unlocked.stream().noneMatch(u -> u.equalsIgnoreCase(s.name))) continue;
			double d = flat(s.x, s.z, tx + 0.5, tz + 0.5);
			if (d < bestWarp) {
				bestWarp = d;
				suggestion = s.name;
			}
		}
		saving = (int) (bestTarget - bestWarp);
		if (saving < DianaModule.WARP_MIN_SAVING.value()) suggestion = null;
	}

	private static double flat(double ax, double az, double bx, double bz) {
		return Math.hypot(ax - bx, az - bz);
	}

	/** HUD line, or null when no warp helps. */
	static String line() {
		if (suggestion == null) return null;
		boolean bound = DianaModule.WARP_KEY.isBound();
		return "§7Warp §f" + suggestion + " §8(saves " + saving + " blocks" + (bound ? ", press " + DianaModule.WARP_KEY.keyName().getString() : "") + ")";
	}
}
