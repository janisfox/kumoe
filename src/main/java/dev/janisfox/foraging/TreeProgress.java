package dev.janisfox.foraging;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Growth of the nearest tree on Galatea. Trees you chop show a floating armor stand name such as
 * {@code "FIG TREE 88%"}; the closest one within range is mirrored in a HUD while an axe is held. Display only.
 */
final class TreeProgress {
	private static final Pattern TREE = Pattern.compile("^(\\w+) TREE (\\d+)%$");
	private static final double RANGE_SQ = 24 * 24;

	private static volatile List<Component> lines = List.of();
	private static int ticks;

	private TreeProgress() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(TreeProgress::tick);
		TextHud.of("foraging.tree_progress", "Tree growth", () -> lines)
			.title("Tree")
			.refreshTicks(5)
			.minWidth(90)
			.at(0.45f, 0.62f)
			.showWhen(() -> ForagingModule.TREE_PROGRESS.isEnabled() && !lines.isEmpty())
			.register();
	}

	private static void tick(Minecraft mc) {
		if (++ticks < 5) return;
		ticks = 0;
		if (mc.player == null || mc.level == null || !ForagingModule.TREE_PROGRESS.isEnabled() || !SkyBlock.isOn(Island.GALATEA)
			|| !mc.player.getMainHandItem().is(ItemTags.AXES)) {
			if (!lines.isEmpty()) lines = List.of();
			return;
		}
		double best = RANGE_SQ;
		String name = null;
		int percent = 0;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand) || e.getCustomName() == null) continue;
			double d = e.distanceToSqr(mc.player);
			if (d >= best) continue;
			Matcher m = TREE.matcher(TextUtil.strip(e.getCustomName().getString()).trim());
			if (!m.matches()) continue;
			best = d;
			name = m.group(1);
			percent = Integer.parseInt(m.group(2));
		}
		if (name == null) {
			lines = List.of();
			return;
		}
		Theme t = Theme.current;
		String pretty = name.charAt(0) + name.substring(1).toLowerCase(java.util.Locale.ROOT) + " tree";
		lines = List.of(Component.literal(pretty + " " + percent + "%").withColor(percent >= 100 ? t.success() : t.text()));
	}
}
