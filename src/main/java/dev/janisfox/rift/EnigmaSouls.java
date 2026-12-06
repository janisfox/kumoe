package dev.janisfox.rift;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.util.DataStore;
import dev.janisfox.repo.RepoConstants;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

/**
 * Enigma soul waypoints from the repo constants. A soul counts as found when the unlock message arrives while you
 * stand next to it; found souls are remembered per profile.
 */
final class EnigmaSouls {
	/** Chat: {@code "SOUL! You unlocked an Enigma Soul!"} or {@code "You have already found that Enigma Soul!"}. */
	private static final Pattern FOUND = Pattern.compile("^(?:SOUL! You unlocked an Enigma Soul!|You have already found that Enigma Soul!)$");
	private static final double FOUND_RADIUS = 8;

	public static final class Data {
		public List<String> found = new ArrayList<>();
	}

	private static final WaypointGroup GROUP = WaypointGroup.of("rift.enigma", "Enigma souls").islands(Island.THE_RIFT);
	private static DataStore<Data> store;
	private static int ticks, built = -1;

	private EnigmaSouls() {}

	static void init() {
		store = DataStore.ofProfile("rift_enigma", Data.class, Data::new);
		ChatHooks.onChat(FOUND, m -> markNearest());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 40) return;
			ticks = 0;
			if (!RiftModule.ENIGMA.isEnabled() || !SkyBlock.isOn(Island.THE_RIFT)) {
				if (!GROUP.list().isEmpty()) GROUP.clear();
				built = -1;
				return;
			}
			rebuild(false);
		});
	}

	private static String key(RepoConstants.Pos p) {
		return (int) Math.floor(p.x()) + "," + (int) Math.floor(p.y()) + "," + (int) Math.floor(p.z());
	}

	private static void rebuild(boolean force) {
		Set<String> found = new HashSet<>(store.get().found);
		Map<String, List<RepoConstants.Pos>> all = RepoConstants.enigmaSouls();
		int total = 0;
		for (List<RepoConstants.Pos> l : all.values()) total += l.size();
		int stamp = total * 100000 + found.size();
		if (!force && stamp == built) return;
		built = stamp;
		GROUP.clear();
		int color = RiftModule.ENIGMA_COLOR.argb();
		for (Map.Entry<String, List<RepoConstants.Pos>> e : all.entrySet()) {
			int i = 1;
			for (RepoConstants.Pos p : e.getValue()) {
				if (!found.contains(key(p))) {
					GROUP.add(new Waypoint(e.getKey() + " #" + i, (int) Math.floor(p.x()), (int) Math.floor(p.y()), (int) Math.floor(p.z()), color));
				}
				i++;
			}
		}
	}

	private static void markNearest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !SkyBlock.isOn(Island.THE_RIFT)) return;
		RepoConstants.Pos best = null;
		double bestD = FOUND_RADIUS * FOUND_RADIUS;
		for (List<RepoConstants.Pos> l : RepoConstants.enigmaSouls().values()) {
			for (RepoConstants.Pos p : l) {
				double d = mc.player.distanceToSqr(p.x() + 0.5, p.y() + 0.5, p.z() + 0.5);
				if (d < bestD) {
					bestD = d;
					best = p;
				}
			}
		}
		if (best == null) return;
		String k = key(best);
		if (!store.get().found.contains(k)) {
			store.get().found.add(k);
			store.markDirty();
		}
		rebuild(true);
	}
}
