package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Boss and blood room helpers, display only: the Livid finder (F5), a Spirit Bear progress and spawn timer (F4),
 * Terracotta respawn timers (F6) and the Watcher move countdown in the blood room. Positions of the boss rooms are
 * fixed in the world; where a block read fails the helper simply shows nothing.
 */
final class BossHelpers {
	// Chat: "[BOSS] The Watcher: Oh.. hello?" (the Watcher has a different greeting per floor; the blood room starts)
	private static final Pattern BLOOD_START = Patterns.compile("dungeons.BossHelpers.BLOOD_START", "^\\[BOSS\\] The Watcher: (?:Congratulations, you made it through the Entrance\\.|Ah, you've finally arrived\\.|Ah, we meet again.*|So you made it this far.*|You've managed to scratch and claw your way here, eh\\?|I'm starting to get tired of seeing you around here.*|Oh\\.\\. hello\\?|Things feel a little more roomy now, eh\\?)$");
	// Chat: "[BOSS] The Watcher: Let's see how you can handle this." (the Watcher moves on)
	private static final Pattern BLOOD_MOVE = Patterns.compile("dungeons.BossHelpers.BLOOD_MOVE", "^\\[BOSS\\] The Watcher: Let's see how you can handle this\\.$");

	/** The Watcher moves about 20.5 s after the blood room opens. */
	private static final int MOVE_TICKS = 410;
	/** Spirit Bear spawns about 3.4 s after the last lantern lights. */
	private static final int BEAR_TICKS = 68;
	private static final int TERRACOTTA_TICKS = 300, TERRACOTTA_TICKS_MASTER = 240;

	/** Livid names by wool color; the wool block of the boss room shows which Livid is real. */
	private static final String[][] LIVIDS = {{"white_wool", "Vendetta"}, {"magenta_wool", "Crossed"}, {"yellow_wool", "Arcade"},
		{"lime_wool", "Smile"}, {"gray_wool", "Doctor"}, {"purple_wool", "Purple"}, {"blue_wool", "Scream"},
		{"green_wool", "Frog"}, {"red_wool", "Hockey"}};
	private static final int WOOL_X0 = 3, WOOL_X1 = 8, WOOL_Y0 = 106, WOOL_Y1 = 111, WOOL_Z = 43;

	// Spirit Bear room: the lanterns form a ring of radius ~29 around (5, 5) at y 77 (coal = not killed, sea lantern = killed).
	private static final int BEAR_Y = 77, BEAR_CX = 5, BEAR_CZ = 5;
	private static final double BEAR_R0 = 28, BEAR_R1 = 30.5;

	private record Pot(BlockPos pos, long spawnTick) {}
	private record Mark(Vec3 pos, String text, int argb) {}

	private static long moveAt = -1;
	private static String livid = "";
	private static AABB lividBox;
	private static Vec3 lividLabel;
	private static int bearLit = -1, bearMax;
	private static long bearSpawnAt = -1;
	private static final List<Pot> POTS = new ArrayList<>();
	private static volatile List<Mark> marks = List.of();
	private static int seenRun = -1;

	private BossHelpers() {}

	static void init() {
		ChatHooks.onChat(BLOOD_START, m -> {
			Minecraft mc = Minecraft.getInstance();
			if (DungeonState.inRun() && mc.level != null) moveAt = mc.level.getGameTime() + MOVE_TICKS;
		});
		ChatHooks.onChat(BLOOD_MOVE, m -> moveAt = -1);
		MobDetector.onMobDespawn(BossHelpers::mobGone);
		Safe.endTick(BossHelpers::tick);
		WorldRender.onRender(BossHelpers::render);
		TextHud.of("dungeons.boss_timers", "Boss timers", BossHelpers::lines)
			.title("Boss").refreshTicks(2).at(0.40f, 0.30f).minWidth(80)
			.showWhen(() -> DungeonSettings.BOSS_HELPERS.isEnabled() && DungeonState.inRun() && (moveAt >= 0 || bearLit >= 0 || !livid.isEmpty()))
			.register();
	}

	private static boolean floor(String digit) {
		return DungeonState.floorId.endsWith(digit) && DungeonState.floorId.length() == 2;
	}

	private static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		if (DungeonState.runId != seenRun) {
			seenRun = DungeonState.runId;
			moveAt = -1;
			livid = "";
			lividBox = null;
			bearLit = -1;
			bearSpawnAt = -1;
			POTS.clear();
			marks = List.of();
		}
		if (!DungeonState.inRun() || !DungeonSettings.BOSS_HELPERS.isEnabled()) {
			lividBox = null;
			marks = List.of();
			return;
		}
		int t = mc.player.tickCount;
		if (t % 5 == 0 && DungeonSettings.LIVID.get() && floor("5")) scanLivid(mc);
		else if (!floor("5")) lividBox = null;
		if (t % 10 == 0 && DungeonSettings.BEAR.get() && floor("4")) scanBear(mc);
		if (t % 4 == 0) updatePots(mc);
	}

	// ---------------------------------------------------------------- Livid

	private static void scanLivid(Minecraft mc) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		String found = "";
		for (int x = WOOL_X0; x <= WOOL_X1 && found.isEmpty(); x++) {
			for (int y = WOOL_Y0; y <= WOOL_Y1 && found.isEmpty(); y++) {
				p.set(x, y, WOOL_Z);
				if (!mc.level.hasChunkAt(p)) continue;
				String id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(p).getBlock()).getPath();
				if (!id.endsWith("_wool")) continue;
				for (String[] l : LIVIDS) if (l[0].equals(id)) found = l[1];
			}
		}
		if (found.isEmpty()) return; // wool not seen yet: the boss room is not loaded or the fight did not start
		livid = found;
		String want = found + " Livid";
		lividBox = null;
		for (Player pl : mc.level.players()) {
			if (pl == mc.player || !pl.getName().getString().equals(want)) continue;
			lividBox = pl.getBoundingBox();
			lividLabel = pl.position().add(0, pl.getBbHeight() + 0.5, 0);
			return;
		}
	}

	// ---------------------------------------------------------------- Spirit Bear

	private static void scanBear(Minecraft mc) {
		int lit = 0, coal = 0;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int r = (int) Math.ceil(BEAR_R1);
		for (int x = BEAR_CX - r; x <= BEAR_CX + r; x++) {
			for (int z = BEAR_CZ - r; z <= BEAR_CZ + r; z++) {
				double d = Math.hypot(x - BEAR_CX, z - BEAR_CZ);
				if (d < BEAR_R0 || d > BEAR_R1) continue;
				p.set(x, BEAR_Y, z);
				if (!mc.level.hasChunkAt(p)) continue;
				var b = mc.level.getBlockState(p);
				if (b.is(Blocks.SEA_LANTERN)) lit++;
				else if (b.is(Blocks.COAL_BLOCK)) coal++;
			}
		}
		int total = lit + coal;
		if (total < 20) { // not the bear room (or not loaded)
			bearLit = -1;
			return;
		}
		bearMax = DungeonState.floorId.startsWith("M") ? 30 : 25;
		long now = mc.level.getGameTime();
		if (lit >= bearMax && bearSpawnAt < 0) bearSpawnAt = now + BEAR_TICKS;
		else if (lit < bearMax) bearSpawnAt = -1;
		bearLit = lit;
	}

	// ---------------------------------------------------------------- Terracotta

	private static void mobGone(SkyBlockMob mob) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null || !DungeonState.inRun() || !floor("6")) return;
		if (!DungeonSettings.BOSS_HELPERS.isEnabled() || !DungeonSettings.TERRACOTTA.get()) return;
		if (!mob.name().toLowerCase(java.util.Locale.ROOT).contains("terracotta") || mob.entity() == null) return;
		if (mob.entity().distanceTo(mc.player) > 70) return;
		int ticks = DungeonState.floorId.startsWith("M") ? TERRACOTTA_TICKS_MASTER : TERRACOTTA_TICKS;
		POTS.add(new Pot(mob.entity().blockPosition(), mc.level.getGameTime() + ticks));
	}

	private static void updatePots(Minecraft mc) {
		if (POTS.isEmpty()) {
			if (!marks.isEmpty()) marks = List.of();
			return;
		}
		long now = mc.level.getGameTime();
		POTS.removeIf(p -> p.spawnTick() <= now);
		Theme th = Theme.current;
		List<Mark> out = new ArrayList<>(POTS.size());
		for (Pot p : POTS) {
			double s = (p.spawnTick() - now) / 20.0;
			int color = s > 5 ? th.success() : s > 2 ? th.warning() : th.danger();
			out.add(new Mark(Vec3.atCenterOf(p.pos()).add(0, 0.5, 0), String.format("%.1fs", s), color));
		}
		marks = out;
	}

	// ---------------------------------------------------------------- output

	private static void render(WorldRender.Ctx ctx) {
		if (!DungeonState.inRun() || !DungeonSettings.BOSS_HELPERS.isEnabled()) return;
		AABB box = lividBox;
		if (box != null && DungeonSettings.LIVID.get()) {
			int c = Theme.current.success();
			ctx.box(box, (c & 0xFFFFFF) | 0x40000000, c | 0xFF000000, 2.5f, true);
			ctx.label(lividLabel, livid + " Livid", c, 1f, true, true);
		}
		for (Mark m : marks) ctx.label(m.pos(), m.text(), m.argb() | 0xFF000000, 1.2f, true, true);
	}

	private static Component line(String text, int argb) {
		return Component.literal(text).withColor(argb & 0xFFFFFF);
	}

	private static List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		List<Component> out = new ArrayList<>(3);
		if (mc.level == null || !DungeonState.inRun() || !DungeonSettings.BOSS_HELPERS.isEnabled()) return out;
		long now = mc.level.getGameTime();
		Theme t = Theme.current;
		if (DungeonSettings.BLOOD_TIMER.get() && moveAt > now) {
			out.add(line(String.format("Watcher moves in %.1fs", (moveAt - now) / 20.0), t.danger()));
		}
		if (DungeonSettings.BEAR.get() && floor("4") && bearLit >= 0) {
			if (bearSpawnAt > now) out.add(line(String.format("Bear spawns in %.1fs", (bearSpawnAt - now) / 20.0), t.warning()));
			else if (bearSpawnAt >= 0) out.add(line("Bear alive", t.success()));
			else out.add(line("Bear " + bearLit + "/" + bearMax, t.accent()));
		}
		if (DungeonSettings.LIVID.get() && floor("5") && !livid.isEmpty()) out.add(line("Livid: " + livid, t.accent()));
		return out;
	}
}
