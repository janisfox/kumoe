package dev.janisfox.diana;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.Glow;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.Party;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import dev.janisfox.waypoint.WaypointGroup;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * Rare Diana mobs (Minos Inquisitor, King Minos, Manticore, Sphinx): outline, low health alert, sharing and receiving
 * their coordinates through party chat, and the loot share range indicator. Sharing is a player trigger (the share
 * key); the automatic announcement is an opt-in setting that is off by default.
 */
final class RareMobs {
	/** Distance inside which damage dealt counts for the loot share. */
	private static final double LOOTSHARE_RANGE = 30;
	private static final long SHARED_LIFETIME_MS = 120_000;

	// Example (stripped): "Party > [MVP+] Name: x: -45, y: 70, z: 120 | Minos Inquisitor"
	private static final Pattern SHARED = Pattern.compile(
		"^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16}): x: (-?\\d+), y: (-?\\d+), z: (-?\\d+) \\| (.+)$");

	static final WaypointGroup SHARED_GROUP = WaypointGroup.of("diana.shared", "Shared Diana mobs").islands(Island.HUB);

	private static final Map<Integer, Long> MAX_HP = new HashMap<>();
	private static final Set<Integer> ALERTED = new HashSet<>();
	private static SkyBlockMob lastRare;
	private static String lootshareLine;

	private RareMobs() {}

	static boolean isRare(SkyBlockMob mob) {
		if (mob == null) return false;
		String n = mob.name().toLowerCase(Locale.ROOT);
		return n.contains("inquisitor") || n.contains("king minos") || n.contains("manticore") || n.contains("sphinx");
	}

	static void init() {
		Glow.register(e -> DianaModule.RARE_MOBS.isEnabled() && Diana.inHub() && isRare(MobDetector.of(e)),
			() -> DianaModule.COLOR_RARE.argb());
		MobDetector.onMobSpawn(mob -> {
			if (!isRare(mob) || !Diana.inHub()) return;
			lastRare = mob;
			if (DianaModule.RARE_MOBS.isEnabled() && Party.inParty()) CommandSender.sendOptIn("/pc " + coords(mob), DianaModule.ANNOUNCE);
		});
		MobDetector.onMobDespawn(mob -> {
			MAX_HP.remove(mob.entity().getId());
			ALERTED.remove(mob.entity().getId());
			if (lastRare != null && lastRare.entity() == mob.entity()) lastRare = null;
		});
		ClientTickEvents.END_CLIENT_TICK.register(RareMobs::tick);
		DianaModule.SHARE_KEY.onPress(RareMobs::share);
		ChatHooks.onChat(SHARED, m -> {
			if (!DianaModule.RECEIVE.isEnabled() || !Diana.inHub()) return;
			String name = m.group(5).strip();
			if (!name.toLowerCase(Locale.ROOT).matches(".*(inquisitor|king minos|manticore|sphinx).*")) return;
			var wp = SHARED_GROUP.add(name + " (" + m.group(1) + ")", Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)),
				Integer.parseInt(m.group(4)), DianaModule.COLOR_RARE.argb());
			wp.expiresAt = System.currentTimeMillis() + SHARED_LIFETIME_MS;
		});
	}

	private static String coords(SkyBlockMob mob) {
		Entity e = mob.entity();
		return "x: " + (int) Math.floor(e.getX()) + ", y: " + (int) Math.floor(e.getY()) + ", z: " + (int) Math.floor(e.getZ()) + " | " + mob.name();
	}

	/** Share key: sends the nearest rare mob's coordinates to the party, one message per press. */
	private static void share() {
		if (!DianaModule.RARE_MOBS.isEnabled() || !Diana.inHub()) return;
		SkyBlockMob mob = nearest();
		if (mob == null) mob = lastRare;
		if (mob == null || mob.entity().isRemoved()) return;
		CommandSender.send("/pc " + coords(mob));
	}

	private static SkyBlockMob nearest() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return null;
		SkyBlockMob best = null;
		double bestD = Double.MAX_VALUE;
		for (SkyBlockMob mob : MobDetector.mobs()) {
			if (!isRare(mob)) continue;
			double d = mob.entity().distanceToSqr(mc.player);
			if (d < bestD) {
				bestD = d;
				best = mob;
			}
		}
		return best;
	}

	private static void tick(Minecraft mc) {
		lootshareLine = null;
		if (mc.player == null || !Diana.inHub() || !DianaModule.RARE_MOBS.isEnabled()) return;
		SkyBlockMob near = nearest();
		if (near != null) {
			lastRare = near;
			double d = Math.sqrt(near.entity().distanceToSqr(mc.player));
			if (DianaModule.LOOTSHARE.isEnabled()) {
				lootshareLine = d <= LOOTSHARE_RANGE
					? "§a" + near.name() + " in loot share range §8(" + (int) d + ")"
					: "§c" + near.name() + " out of range §8(" + (int) d + " blocks)";
			}
		}
		if (!DianaModule.HP_ALERT.isEnabled()) return;
		for (SkyBlockMob mob : MobDetector.mobs()) {
			if (!isRare(mob)) continue;
			int id = mob.entity().getId();
			long max = Math.max(MAX_HP.getOrDefault(id, 0L), Math.max(mob.maxHp(), mob.hp()));
			MAX_HP.put(id, max);
			if (max <= 0 || ALERTED.contains(id)) continue;
			int pct = (int) (mob.hp() * 100 / max);
			if (pct <= DianaModule.HP_PERCENT.value()) {
				ALERTED.add(id);
				Notify.title("§c" + mob.name(), "§7" + pct + "% health");
			}
		}
	}

	static String lootshareLine() {
		return lootshareLine;
	}
}
