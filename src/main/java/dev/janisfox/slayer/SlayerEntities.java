package dev.janisfox.slayer;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.compat.Compat;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * Shared lookup of slayer bosses through their name armor stands, used by {@link OwnBoss} and {@link MobHighlight}.
 *
 * <p>The {@code Spawned by: <name>} stand floats above the boss; how far depends on the boss (Voidgloom and the
 * Inferno Demonlord are tall) and the stand lags the boss by a tick while it moves, so the search box is generous and
 * prefers entity types slayer bosses actually use.
 */
final class SlayerEntities {
	// "Spawned by: Steve", tolerant of decoration, case and a missing colon
	private static final Pattern SPAWNED_BY = Patterns.compile("slayer.SlayerEntities.SPAWNED_BY", "^(?i).*spawned by:?\\s*([A-Za-z0-9_]{1,16}).*$");

	private static final double XZ = 1.5, BELOW = 4.5, ABOVE = 1.0;

	private SlayerEntities() {}

	/** Text of a name stand without formatting and filler glyphs. */
	static String text(ArmorStand stand) {
		return TextUtil.clean(stand.getCustomName().getString());
	}

	/**
	 * Name tag text of any entity (armor stand or mob custom name, text display), cleaned; null when it has none.
	 */
	static String nameOf(Entity e) {
		net.minecraft.network.chat.Component c = null;
		if (e instanceof net.minecraft.world.entity.Display.TextDisplay td) c = ((dev.janisfox.mixin.slayer.TextDisplayInvoker) td).kumoe$text();
		else if (e.hasCustomName()) c = e.getCustomName();
		if (c == null) return null;
		String t = TextUtil.clean(c.getString());
		return t.isEmpty() ? null : t;
	}

	/** Glowing as sent by the server (Hypixel outlines your own boss), ignoring Kumoe's client-side glow. */
	static boolean serverGlowing(Entity e) {
		return ((dev.janisfox.mixin.slayer.EntityFlagInvoker) e).kumoe$sharedFlag(6);
	}

	/** The mob a name tag belongs to: the living entity it rides, else the best match below it. */
	static Entity mobOfTag(Minecraft mc, Entity tag) {
		for (Entity v = tag.getVehicle(); v != null; v = v.getVehicle()) {
			if (v instanceof LivingEntity && !(v instanceof ArmorStand) && v != mc.player) return v;
		}
		return bossBelow(mc, tag);
	}

	/** Entity class used by a slayer boss, from the quest name ("Revenant Horror"); null when unknown. */
	static Class<? extends Entity> typeOf(String boss) {
		if (boss == null) return null;
		String b = boss.toLowerCase(Locale.ROOT);
		if (b.contains("revenant") || b.contains("atoned")) return Zombie.class;
		if (b.contains("tarantula")) return Spider.class;
		if (b.contains("sven")) return Wolf.class;
		if (b.contains("voidgloom")) return Compat.ENDERMAN;
		if (b.contains("inferno") || b.contains("demonlord")) return Blaze.class;
		if (b.contains("riftstalker") || b.contains("bloodfiend")) return Player.class;
		return null;
	}

	/** Player name from a {@code Spawned by:} tag, or null when the text is something else. */
	static String spawnedBy(String cleanText) {
		Matcher m = SPAWNED_BY.matcher(cleanText);
		return m.matches() ? m.group(1) : null;
	}

	/** Living entity right below a name stand, preferring boss-like entity types; null when none. */
	static Entity bossBelow(Minecraft mc, Entity stand) {
		AABB box = new AABB(stand.getX() - XZ, stand.getY() - BELOW, stand.getZ() - XZ,
			stand.getX() + XZ, stand.getY() + ABOVE, stand.getZ() + XZ);
		Entity best = null;
		double bestScore = Double.MAX_VALUE;
		for (LivingEntity c : mc.level.getEntitiesOfClass(LivingEntity.class, box, x -> true)) {
			if (c instanceof ArmorStand || c == mc.player || !c.isAlive()) continue;
			if (c instanceof Player p && isRealPlayer(mc, p)) continue;
			double dx = c.getX() - stand.getX(), dz = c.getZ() - stand.getZ();
			double score = dx * dx + dz * dz;
			if (!bossType(c)) score += 4;
			if (c.isInvisible()) score += 2;
			if (score < bestScore) {
				bestScore = score;
				best = c;
			}
		}
		return best;
	}

	/** Entity types of the slayer bosses (Riftstalker is a player NPC). */
	static boolean bossType(Entity e) {
		return e instanceof Zombie || e instanceof Spider || e instanceof Wolf || Compat.ENDERMAN.isInstance(e) || e instanceof Blaze
			|| e instanceof Player;
	}

	/** Dungeon mobs and Riftstalker use player models without a tab list entry; real players have one. */
	static boolean isRealPlayer(Minecraft mc, Player p) {
		return mc.getConnection() != null && mc.getConnection().getPlayerInfo(p.getUUID()) != null;
	}

	static String describe(Entity e) {
		if (e == null) return "none";
		return String.format(Locale.ROOT, "%s #%d at %.1f %.1f %.1f%s%s", e.getType().toShortString(), e.getId(),
			e.getX(), e.getY(), e.getZ(), e.isInvisible() ? " invisible" : "", serverGlowing(e) ? " GLOWING" : "");
	}
}
