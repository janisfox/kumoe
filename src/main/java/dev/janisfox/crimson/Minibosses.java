package dev.janisfox.crimson;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Miniboss respawn timers. A miniboss shows up as a name tag with a health part; when the tag disappears while its
 * last known position was close to the player (so it is gone, not just unloaded), a timer starts. The respawn time is
 * a setting because Hypixel does not announce it. Display only.
 */
final class Minibosses {
	/** A miniboss that was last seen this close counts as dead when its tag is gone. */
	static final double SEEN_RADIUS = 48;
	private static final String[] NAMES = {"Bladesoul", "Mage Outlaw", "Barbarian Duke X", "Magma Boss", "Ashfang"};

	private static final class State {
		boolean alive, ready = true;
		Vec3 pos = Vec3.ZERO;
		long deadAt;
		boolean seenEver;
	}

	private static final State[] STATES = new State[NAMES.length];
	private static List<Component> lines = List.of();
	private static int ticks;

	private Minibosses() {}

	static void init() {
		for (int i = 0; i < STATES.length; i++) STATES[i] = new State();
		ClientTickEvents.END_CLIENT_TICK.register(Minibosses::tick);
		TextHud.of("crimson.minibosses", "Miniboss timers", () -> lines)
			.title("Minibosses")
			.refreshTicks(10)
			.at(0.7f, 0.45f)
			.showWhen(() -> CrimsonModule.MINIBOSS.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE) && !lines.isEmpty())
			.register();
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 10) return;
		ticks = 0;
		if (mc.player == null || !CrimsonModule.MINIBOSS.isEnabled() || !SkyBlock.isOn(Island.CRIMSON_ISLE)) return;
		long now = System.currentTimeMillis();
		long respawn = CrimsonModule.MINIBOSS_RESPAWN.get() * 1000L;
		List<Component> out = new ArrayList<>();
		for (int i = 0; i < NAMES.length; i++) {
			State s = STATES[i];
			Tags.Tag tag = null;
			for (Tags.Tag t : Tags.all()) {
				if (t.text().contains(NAMES[i]) && t.text().indexOf('❤') >= 0) {
					tag = t;
					break;
				}
			}
			if (tag != null) {
				s.alive = true;
				s.seenEver = true;
				s.pos = tag.pos();
				s.deadAt = 0;
				s.ready = false;
			} else if (s.alive) {
				s.alive = false;
				if (s.pos.distanceTo(mc.player.position()) <= SEEN_RADIUS) {
					s.deadAt = now;
					s.ready = false;
				}
			}
			if (s.deadAt > 0 && now - s.deadAt >= respawn) {
				s.deadAt = 0;
				s.ready = true;
				if (CrimsonModule.MINIBOSS_READY.get()) Notify.title(NAMES[i], "should be back", true);
			}
			if (!s.seenEver) continue;
			String state;
			if (s.alive) state = "§calive";
			else if (s.deadAt > 0) state = "§e" + Math.max(0, (respawn - (now - s.deadAt) + 999) / 1000) + "s";
			else state = s.ready ? "§aready" : "§7unknown";
			out.add(Component.literal("§f" + NAMES[i] + " " + state));
		}
		lines = out;
	}
}
