package dev.janisfox.entity;

import net.minecraft.world.entity.Entity;

/**
 * A SkyBlock mob read from its name tag, e.g. {@code [Lv25] ✯ Zombie 1,234/2,000❤}.
 *
 * @param name      mob name without level, star and health, e.g. {@code Zombie}
 * @param level     level from {@code [Lv25]}, 0 if the tag has none (dungeon mobs)
 * @param hp        current health as shown (may be rounded for large values)
 * @param maxHp     maximum health as shown, 0 when the tag only shows the current value ({@code 5.4M❤})
 * @param starred   the tag has the {@code ✯} star (dungeon starred mobs, Kuudra and others)
 * @param corrupted the tag marks the mob as corrupted
 * @param entity    the entity the tag belongs to (the nearest living entity below the name tag)
 */
public record SkyBlockMob(String name, int level, long hp, long maxHp, boolean starred, boolean corrupted, Entity entity) {
	/** Health as a fraction of the maximum, or 1 when the maximum is not shown. */
	public double healthFraction() {
		return maxHp <= 0 ? 1 : Math.clamp((double) hp / maxHp, 0, 1);
	}
}
