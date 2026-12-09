package dev.janisfox.farming;

import dev.janisfox.util.LabelCache;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.render.WorldRender;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Garden pests: alive count and infested plots from the tab list (preferred) and spawn chat messages, a HUD, a spawn
 * alert and world highlighting of infested plots (and optionally pest entities).
 */
public final class PestTracker {
	/** Tab list: {@code Alive: 3} under the Pests widget. */
	private static final Pattern TAB_ALIVE = Patterns.compile("farming.PestTracker.TAB_ALIVE", "^\\s*Alive: (\\d+)");
	/** Tab list: {@code Plots: 2, 5, 12} (some versions say {@code Infested Plots:}). */
	private static final Pattern TAB_PLOTS = Patterns.compile("farming.PestTracker.TAB_PLOTS", "^\\s*(?:Infested )?Plots?: ([\\d, ]+)$");
	/** Chat: {@code ൠ Pest has appeared in Plot - 4!} / {@code ൠ 3 Pests have spawned in Plot - 4!}. */
	private static final Pattern CHAT_SPAWN = Patterns.compile("farming.PestTracker.CHAT_SPAWN", "(?:(\\d+) )?Pests? (?:has|have) (?:appeared|spawned) in Plot - (\\d+)!?");
	/** Armor stand / mob names of pests, e.g. {@code ൠ Fly}. Unverified, so intentionally strict. */
	private static final Pattern PEST_NAME = Patterns.compile("farming.PestTracker.PEST_NAME", "ൠ|(?i:\\bpest\\b)");

	private static int alive;
	private static boolean tabSeen;
	private static final TreeSet<Integer> TAB_PLOT_SET = new TreeSet<>();
	private static final Map<Integer, Integer> CHAT_PLOTS = new ConcurrentHashMap<>();
	private static volatile List<Integer> infested = List.of();
	private static volatile List<AABB> pestBoxes = List.of();
	private static List<Component> lines = List.of();
	private static int ticks;

	private PestTracker() {}

	static void init() {
		ChatHooks.onChat(CHAT_SPAWN, PestTracker::onSpawn);
		Safe.endTick(PestTracker::tick);
		SkyBlock.onIslandChange(i -> {
			CHAT_PLOTS.clear();
			TAB_PLOT_SET.clear();
			infested = List.of();
			pestBoxes = List.of();
			tabSeen = false;
			alive = 0;
		});
		TextHud.of("farming.pests", "Pests", () -> lines)
			.title("Pests")
			.refreshTicks(10)
			.at(0.02f, 0.65f)
			.showWhen(() -> FarmingConfig.PESTS.isEnabled() && SkyBlock.isOn(Island.GARDEN))
			.register();
		WorldRender.onRender(PestTracker::render);
	}

	private static void onSpawn(Matcher m) {
		if (!SkyBlock.isOn(Island.GARDEN)) return;
		int count = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
		int plot = Integer.parseInt(m.group(2));
		CHAT_PLOTS.merge(plot, count, Integer::sum);
		if (!tabSeen) alive += count;
		if (FarmingConfig.PESTS.isEnabled() && FarmingConfig.PEST_ALERT.isEnabled()) {
			Notify.title("Pest spawned", PLOT_LABEL.get(plot), true);
		}
	}

	private static void tick(Minecraft mc) {
		if (mc.level == null || !SkyBlock.isOn(Island.GARDEN) || !FarmingConfig.PESTS.isEnabled()) return;
		if (++ticks % 10 != 0) return;
		readTab();
		List<Integer> plots = tabSeen ? new ArrayList<>(TAB_PLOT_SET) : new ArrayList<>(new TreeSet<>(CHAT_PLOTS.keySet()));
		infested = List.copyOf(plots);
		if (tabSeen && alive == 0) CHAT_PLOTS.clear();
		if (FarmingConfig.PEST_ENTITIES.isEnabled()) scanEntities(mc); else pestBoxes = List.of();
		buildLines(plots);
		PestExtras.update(infested, alive);
	}

	private static void readTab() {
		boolean seen = false;
		TAB_PLOT_SET.clear();
		for (String raw : SkyBlock.tabLines()) {
			String line = TextUtil.clean(raw);
			Matcher a = TAB_ALIVE.matcher(line);
			if (a.find()) {
				alive = Integer.parseInt(a.group(1));
				seen = true;
				continue;
			}
			Matcher p = TAB_PLOTS.matcher(line);
			if (p.find()) {
				for (String part : p.group(1).split("[, ]+")) {
					if (!part.isEmpty()) TAB_PLOT_SET.add(Integer.parseInt(part));
				}
			}
		}
		tabSeen = seen;
	}

	private static void scanEntities(Minecraft mc) {
		List<AABB> boxes = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e == mc.player || !e.hasCustomName() || e.distanceToSqr(mc.player) > 64 * 64) continue;
			if (PEST_NAME.matcher(e.getCustomName().getString()).find()) boxes.add(e.getBoundingBox().inflate(0.3));
		}
		pestBoxes = boxes;
	}

	private static void buildLines(List<Integer> plots) {
		List<Component> out = new ArrayList<>(3);
		out.add(Component.literal("§7Alive: " + (alive > 0 ? "§c" : "§a") + alive));
		if (!plots.isEmpty()) {
			StringBuilder sb = new StringBuilder("§7Plots: §f");
			for (int i = 0; i < plots.size(); i++) sb.append(i == 0 ? "" : ", ").append(plots.get(i));
			out.add(Component.literal(sb.toString()));
		}
		lines = out;
	}

	private static final LabelCache PLOT_LABEL = new LabelCache("Plot ", "", 64);

	private static void render(WorldRender.Ctx ctx) {
		if (!SkyBlock.isOn(Island.GARDEN) || !FarmingConfig.PESTS.isEnabled()) return;
		Theme theme = Theme.current;
		if (FarmingConfig.PEST_PLOTS.isEnabled()) {
			boolean walls = FarmingConfig.PEST_WALLS.get();
			Vec3 cam = ctx.camera();
			Vec3 nearest = null;
			double best = Double.MAX_VALUE;
			for (int plot : infested) {
				AABB b = GardenPlots.bounds(plot);
				if (b == null) continue;
				ctx.box(b, Colors.withAlpha(theme.danger(), 0x18), Colors.withAlpha(theme.danger(), 0xFF), 2f, walls);
				Vec3 c = GardenPlots.center(b, cam.y);
				ctx.label(c.add(0, 4, 0), PLOT_LABEL.get(plot), theme.text(), 2f, true, walls);
				double d = c.distanceToSqr(cam.x, cam.y, cam.z);
				if (d < best) {
					best = d;
					nearest = c;
				}
			}
			if (nearest != null && FarmingConfig.PEST_LINE.get()) {
				ctx.lineFromCrosshair(nearest, Colors.withAlpha(theme.accent(), 0xFF), 2f, walls);
			}
		}
		if (FarmingConfig.PEST_ENTITIES.isEnabled()) {
			for (AABB b : pestBoxes) ctx.box(b, Colors.withAlpha(theme.accent(), 0x30), Colors.withAlpha(theme.accent(), 0xFF), 2f, true);
		}
	}
}
