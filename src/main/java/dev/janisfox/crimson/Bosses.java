package dev.janisfox.crimson;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.Glow;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import dev.janisfox.waypoint.Waypoint;
import dev.janisfox.waypoint.WaypointGroup;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Crimson Isle boss helpers: outline and health of Ashfang (and his Blazing Souls), the Matriarch, Vanquishers and the
 * minibosses, a spawn alert, and the Vanquisher alert and share. Highlights and waypoints only; the share message goes
 * out on the player's key press, or untriggered only when the opt-in setting is on.
 */
final class Bosses {
	private static final String[] BOSSES = {"Ashfang", "Matriarch", "Vanquisher", "Bladesoul", "Mage Outlaw", "Barbarian Duke X", "Magma Boss"};
	private static final String SOUL = "Blazing Soul";
	private static final long WAYPOINT_MS = 5 * 60_000L;

	// Example: "A Vanquisher is spawning nearby!"
	private static final Pattern VANQ_SPAWN = Patterns.compile("crimson.Bosses.VANQ_SPAWN", "^A Vanquisher is spawning nearby!.*");
	// Example: "Party > [MVP+] Steve: x: 123, y: 80, z: -456 | Vanquisher"
	private static final Pattern PARTY = Patterns.compile("crimson.Bosses.PARTY", "^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16}): (.*)$");
	private static final Pattern COORDS = Patterns.compile("crimson.Bosses.COORDS", "(?i)x:?\\s*(-?\\d+)\\D+?y:?\\s*(-?\\d+)\\D+?z:?\\s*(-?\\d+)");

	private static final Map<Waypoint, Long> WAYPOINTS = new HashMap<>();
	private static WaypointGroup group;
	private static List<Component> lines = List.of();
	private static int ticks;

	private Bosses() {}

	static void init() {
		group = WaypointGroup.of("crimson_vanquisher", "Vanquisher").islands(Island.CRIMSON_ISLE).tracer(true);
		Glow.register(e -> {
			if (!CrimsonModule.BOSS_GLOW.isEnabled() || !CrimsonModule.active()) return false;
			SkyBlockMob mob = MobDetector.of(e);
			return mob != null && (isBoss(mob.name()) || mob.name().contains(SOUL));
		}, e -> {
			SkyBlockMob mob = MobDetector.of(e);
			return mob != null && mob.name().contains(SOUL) ? CrimsonModule.SOUL_COLOR.get() : CrimsonModule.GLOW_COLOR.get();
		});
		MobDetector.onMobSpawn(mob -> {
			if (CrimsonModule.BOSS_HUD.isEnabled() && CrimsonModule.SPAWN_ALERT.get() && SkyBlock.isOn(Island.CRIMSON_ISLE) && isBoss(mob.name())) {
				Notify.title(clean(mob.name()), "appeared nearby", true);
			}
		});
		ChatHooks.onChat(VANQ_SPAWN, m -> onVanquisherSpawn());
		ChatHooks.onChat(PARTY, Bosses::onParty);
		CrimsonModule.SHARE_KEY.onPress(Bosses::share);
		Safe.endTick(Bosses::tick);
		TextHud.of("crimson.bosses", "Crimson bosses", () -> lines)
			.title("Bosses")
			.refreshTicks(5)
			.at(0.7f, 0.3f)
			.showWhen(() -> CrimsonModule.BOSS_HUD.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE))
			.register();
	}

	private static boolean isBoss(String name) {
		for (String b : BOSSES) if (name.contains(b)) return true;
		return false;
	}

	/** Mob name without the decoration symbols of the name tag. */
	private static String clean(String name) {
		return name.replaceAll("[^\\p{L}\\p{N} '+-]", "").strip();
	}

	// ---------------------------------------------------------------- Vanquisher

	private static void onVanquisherSpawn() {
		if (!CrimsonModule.VANQUISHER.isEnabled()) return;
		Notify.title("Vanquisher", "spawning nearby", true);
		CommandSender.sendOptIn(shareText(), CrimsonModule.AUTO_SHARE);
	}

	private static String shareText() {
		Minecraft mc = Minecraft.getInstance();
		Vec3 p = mc.player == null ? Vec3.ZERO : mc.player.position();
		Tags.Tag tag = Tags.find("Vanquisher");
		if (tag != null) p = tag.pos();
		return "/pc x: " + (int) Math.floor(p.x) + ", y: " + (int) Math.floor(p.y) + ", z: " + (int) Math.floor(p.z) + " | Vanquisher";
	}

	/** Key press handler: one press, one party message. */
	private static void share() {
		if (!CrimsonModule.VANQUISHER.isEnabled() || !SkyBlock.isOn(Island.CRIMSON_ISLE)) return;
		CommandSender.send(shareText());
	}

	private static void onParty(Matcher m) {
		if (!CrimsonModule.VANQUISHER.isEnabled()) return;
		String text = m.group(2);
		if (!text.toLowerCase(Locale.ROOT).contains("vanquisher")) return;
		Matcher c = COORDS.matcher(text);
		if (!c.find()) return;
		Waypoint w = group.add("Vanquisher (" + m.group(1) + ")", Integer.parseInt(c.group(1)), Integer.parseInt(c.group(2)),
			Integer.parseInt(c.group(3)), CrimsonModule.VANQ_COLOR.get() | 0xFF000000);
		WAYPOINTS.put(w, System.currentTimeMillis() + WAYPOINT_MS);
	}

	// ---------------------------------------------------------------- display

	private static void tick(Minecraft mc) {
		if (++ticks < 5) return;
		ticks = 0;
		if (!WAYPOINTS.isEmpty()) {
			long now = System.currentTimeMillis();
			WAYPOINTS.entrySet().removeIf(e -> {
				if (e.getValue() > now) return false;
				group.remove(e.getKey());
				return true;
			});
		}
		if (!CrimsonModule.BOSS_HUD.isEnabled() || !SkyBlock.isOn(Island.CRIMSON_ISLE)) return;
		List<Component> out = new ArrayList<>();
		for (SkyBlockMob mob : MobDetector.mobs()) {
			if (!isBoss(mob.name())) continue;
			String hp = mob.maxHp() > 0
				? TextUtil.formatCoinsShort(mob.hp()) + "/" + TextUtil.formatCoinsShort(mob.maxHp()) + " §7(" + Math.round(mob.healthFraction() * 100) + "%)"
				: TextUtil.formatCoinsShort(mob.hp());
			out.add(Component.literal("§f" + clean(mob.name()) + " §c" + hp));
		}
		lines = out;
	}
}
