package dev.janisfox.misc;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.repo.RepoConstants;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Fairy souls: waypoints to every soul of the current island that the player has not found yet (positions from the
 * repo constants). Souls count as found when the chat says so; the found set is stored per profile. When an update
 * moves a soul, a found soul within 10 blocks of the new position carries over.
 */
final class FairySouls {
	/** Chat: {@code "SOUL! You found a Fairy Soul!"}. */
	private static final Pattern FOUND = Patterns.compile("misc.FairySouls.FOUND", "^SOUL! You found a Fairy Soul!$");
	/** Chat: {@code "You have already found that Fairy Soul!"}. */
	private static final Pattern ALREADY = Patterns.compile("misc.FairySouls.ALREADY", "^You have already found that Fairy Soul!$");

	/** Saved per profile: keys {@code "<island>:x,y,z"}. */
	public static final class Data {
		public Set<String> found = new HashSet<>();
	}

	/** A found soul whose saved position is at most this many blocks from a moved soul counts as that soul. */
	private static final int MOVED_RADIUS = 10;
	private static final DataStore<Data> STORE = DataStore.ofProfile("fairy_souls", Data.class, Data::new);
	private static final WaypointGroup GROUP = WaypointGroup.of("misc.fairy_souls", "Fairy souls");
	private static boolean built;
	private static String builtFor = "";
	private static int ticks;
	private static int total, left;
	private static List<Component> lines = List.of();

	private FairySouls() {}

	static void init() {
		SkyBlock.onIslandChange(i -> built = false);
		Safe.endTick(FairySouls::tick);
		ChatHooks.onChat(FOUND, m -> markNearest());
		ChatHooks.onChat(ALREADY, m -> {
			if (MiscModule.FAIRY_RESET_ON_ALREADY.enabled()) markNearest();
		});
		TextHud.of("misc.fairy_souls", "Fairy souls", () -> lines)
			.title("Fairy souls")
			.refreshTicks(20)
			.minWidth(70)
			.at(0.01f, 0.6f)
			.showWhen(() -> MiscModule.FAIRY_SOULS.isEnabled() && total > 0 && SkyBlock.inSkyBlock())
			.register();
	}

	private static String norm(String s) {
		String n = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		return n.startsWith("the") ? n.substring(3) : n;
	}

	private static String key(String island, int x, int y, int z) {
		return island + ":" + x + "," + y + "," + z;
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 20) return;
		ticks = 0;
		if (!MiscModule.FAIRY_SOULS.isEnabled() || !SkyBlock.inSkyBlock()) {
			if (built) clear();
			return;
		}
		String profile = ProfileState.name();
		if (built && builtFor.equals(profile)) return;
		build(profile);
	}

	private static void clear() {
		GROUP.clear();
		built = false;
		total = 0;
		left = 0;
	}

	private static void build(String profile) {
		GROUP.clear();
		total = 0;
		String here = norm(SkyBlock.island().displayName);
		Map<String, List<RepoConstants.Pos>> all = RepoConstants.fairySouls();
		if (SkyBlock.island() == Island.UNKNOWN) here = norm(SkyBlock.islandName());
		List<RepoConstants.Pos> souls = new ArrayList<>();
		String islandKey = here;
		for (Map.Entry<String, List<RepoConstants.Pos>> e : all.entrySet()) {
			if (norm(e.getKey()).equals(here)) souls.addAll(e.getValue());
		}
		if (all.isEmpty()) return; // repo data not downloaded yet: try again next tick
		built = true;
		builtFor = profile;
		total = souls.size();
		migrateMoved(islandKey, souls);
		Set<String> found = STORE.get().found;
		left = 0;
		for (RepoConstants.Pos p : souls) {
			int x = (int) Math.floor(p.x()), y = (int) Math.floor(p.y()), z = (int) Math.floor(p.z());
			if (found.contains(key(islandKey, x, y, z))) continue;
			left++;
			GROUP.add("Fairy Soul", x, y, z, dev.janisfox.ui.Theme.current.roomFairy());
		}
		lines = List.of(Component.literal("§7Found: §f" + (total - left) + "/" + total));
	}

	/**
	 * Souls moved by an update get new coordinates in the repo, so their saved key no longer matches. A found key that
	 * matches no current soul is moved to the closest not-found soul within {@link #MOVED_RADIUS} blocks.
	 */
	private static void migrateMoved(String island, List<RepoConstants.Pos> souls) {
		Set<String> found = STORE.get().found;
		String prefix = island + ":";
		List<int[]> open = new ArrayList<>();
		Set<String> current = new HashSet<>();
		for (RepoConstants.Pos p : souls) {
			int x = (int) Math.floor(p.x()), y = (int) Math.floor(p.y()), z = (int) Math.floor(p.z());
			String k = key(island, x, y, z);
			current.add(k);
			if (!found.contains(k)) open.add(new int[] {x, y, z});
		}
		if (open.isEmpty()) return;
		// every (stale found key, open soul) pair in range, closest first, so a soul goes to the nearest old key
		record Pair(String oldKey, int[] soul, long d) {}
		List<Pair> pairs = new ArrayList<>();
		long max = (long) MOVED_RADIUS * MOVED_RADIUS;
		for (String k : found) {
			if (!k.startsWith(prefix) || current.contains(k)) continue;
			String[] c = k.substring(prefix.length()).split(",");
			if (c.length != 3) continue;
			int ox, oy, oz;
			try {
				ox = Integer.parseInt(c[0]);
				oy = Integer.parseInt(c[1]);
				oz = Integer.parseInt(c[2]);
			} catch (NumberFormatException e) {
				continue;
			}
			for (int[] s : open) {
				long dx = s[0] - ox, dy = s[1] - oy, dz = s[2] - oz;
				long d = dx * dx + dy * dy + dz * dz;
				if (d <= max) pairs.add(new Pair(k, s, d));
			}
		}
		pairs.sort(Comparator.comparingLong(Pair::d));
		Map<String, String> moves = new HashMap<>();
		Set<int[]> taken = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Pair p : pairs) {
			if (moves.containsKey(p.oldKey()) || !taken.add(p.soul())) continue; // one old soul claims one new soul
			moves.put(p.oldKey(), key(island, p.soul()[0], p.soul()[1], p.soul()[2]));
		}
		if (moves.isEmpty()) return;
		STORE.edit(d -> {
			d.found.removeAll(moves.keySet());
			d.found.addAll(moves.values());
		});
	}

	private static void markNearest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !MiscModule.FAIRY_SOULS.isEnabled() || !built) return;
		Waypoint best = null;
		double bestD = 36;
		for (Waypoint w : GROUP.list()) {
			double d = mc.player.distanceToSqr(w.x + 0.5, w.y + 0.5, w.z + 0.5);
			if (d < bestD) {
				bestD = d;
				best = w;
			}
		}
		if (best == null) return;
		String island = norm(SkyBlock.island() == Island.UNKNOWN ? SkyBlock.islandName() : SkyBlock.island().displayName);
		Waypoint hit = best;
		STORE.edit(d -> d.found.add(key(island, hit.x, hit.y, hit.z)));
		GROUP.remove(hit);
		left = Math.max(0, left - 1);
		lines = List.of(Component.literal("§7Found: §f" + (total - left) + "/" + total));
	}
}
