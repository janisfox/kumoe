package dev.janisfox.slayer;

import net.minecraft.world.entity.Entity;

/** Query for {@code EntityRenderDispatcherMixin}: entities that are not drawn (visual only, nothing is sent). */
public final class BossHide {
	private BossHide() {}

	public static boolean hidden(Entity entity) {
		return OwnBoss.anyHidden() && OwnBoss.hides(entity.getId());
	}
}
