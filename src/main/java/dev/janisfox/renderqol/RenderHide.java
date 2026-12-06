package dev.janisfox.renderqol;

import java.util.List;

import dev.janisfox.render.Glow;
import dev.janisfox.skyblock.SkyBlock;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;

/**
 * Decisions behind the hide options. The toggles, the island filter and the squared distances are refreshed once per
 * tick, so the per-entity checks the mixins ask for every frame are plain field reads.
 */
public final class RenderHide {
	private static boolean active;
	private static boolean far, particles, armor, orbs, players;
	private static double farSq, particleSq;

	private RenderHide() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> refresh());
	}

	private static void refresh() {
		active = SkyBlock.inSkyBlock() && islandMatches();
		far = active && RenderModule.HIDE_FAR.isEnabled();
		particles = active && RenderModule.HIDE_PARTICLES.isEnabled();
		armor = active && RenderModule.HIDE_ARMOR.isEnabled();
		orbs = active && RenderModule.HIDE_ORBS.isEnabled();
		players = active && RenderModule.HIDE_PLAYERS.isEnabled();
		double d = RenderModule.HIDE_FAR_DISTANCE.value();
		farSq = d * d;
		d = RenderModule.HIDE_PARTICLES_DISTANCE.value();
		particleSq = d * d;
	}

	private static boolean islandMatches() {
		List<String> islands = RenderModule.ISLANDS.get();
		if (islands.isEmpty()) return true;
		String current = SkyBlock.islandName();
		for (String s : islands) if (s.equalsIgnoreCase(current)) return true;
		return false;
	}

	/** True if {@code e} should not be drawn this frame (camera position given by the renderer). */
	public static boolean hideEntity(Entity e, double camX, double camY, double camZ) {
		if (!(far || orbs || players)) return false;
		Minecraft mc = Minecraft.getInstance();
		if (e == mc.player) return false;
		if (orbs && e instanceof ExperienceOrb) return true;
		if (players && e instanceof Player && isRealPlayer(mc, e)) return true;
		if (far && e.distanceToSqr(camX, camY, camZ) > farSq && !(Glow.any() && Glow.glows(e))) return true;
		return false;
	}

	/** True if a particle at the given position should be dropped. */
	public static boolean hideParticle(double x, double y, double z) {
		if (!particles) return false;
		if (particleSq <= 0) return true;
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.player.distanceToSqr(x, y, z) > particleSq;
	}

	/** True if every particle is dropped regardless of position. */
	public static boolean hideAllParticles() {
		return particles && particleSq <= 0;
	}

	/** True if the armor of {@code e} should be left out of its render state. */
	public static boolean hideArmorOf(Entity e) {
		if (!armor || !(e instanceof Player)) return false;
		Minecraft mc = Minecraft.getInstance();
		return e != mc.player && isRealPlayer(mc, e);
	}

	/** Players with player models and no tab list entry are NPCs; real players have one. */
	static boolean isRealPlayer(Minecraft mc, Entity e) {
		return mc.getConnection() != null && mc.getConnection().getPlayerInfo(e.getUUID()) != null;
	}
}
