package dev.janisfox.crimson;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;

/**
 * Cheap snapshot of the named armor stands around the player, refreshed every {@value #SCAN_TICKS} ticks while on the
 * Crimson Isle or in Kuudra. Boss health, miniboss names and supply labels are all armor stand text, so the Crimson
 * features share this one scan instead of walking the entity list each.
 */
final class Tags {
	private static final int SCAN_TICKS = 5;

	/** One named armor stand; {@code text} has its formatting removed. */
	record Tag(String text, Vec3 pos) {}

	private static List<Tag> tags = List.of();
	private static int ticks;

	private Tags() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(Tags::tick);
	}

	/** Tags of the last scan (never null). */
	static List<Tag> all() {
		return tags;
	}

	/** First tag whose text contains {@code part}, or null. */
	static Tag find(String part) {
		for (Tag t : tags) if (t.text.contains(part)) return t;
		return null;
	}

	private static void tick(Minecraft mc) {
		if (++ticks < SCAN_TICKS) return;
		ticks = 0;
		if (mc.level == null || mc.player == null || !CrimsonModule.active()) {
			if (!tags.isEmpty()) tags = List.of();
			return;
		}
		List<Tag> found = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof ArmorStand s && s.hasCustomName()) {
				String text = TextUtil.strip(s.getCustomName().getString()).trim();
				if (!text.isEmpty()) found.add(new Tag(text, s.position()));
			}
		}
		tags = found;
	}
}
