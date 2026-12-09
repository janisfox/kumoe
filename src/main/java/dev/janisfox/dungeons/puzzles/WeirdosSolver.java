package dev.janisfox.dungeons.puzzles;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.dungeons.map.RoomInfo;
import dev.janisfox.render.WorldRender;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;

/**
 * Three Weirdos: every NPC makes a statement; statements known to be true (or known to be false) tell which chest
 * has the reward. The chest stands next to the NPC, one block along the room's x axis.
 */
final class WeirdosSolver implements Solver {
	/** Statements only the NPC next to the reward chest can make, or statements that are true when it is not them. */
	private static final List<Pattern> GOOD = patterns(
		"The reward is not in my chest!",
		"At least one of them is lying, and the reward is not in .+'s chest\\.?",
		"My chest doesn't have the reward\\. We are all telling the truth\\.?",
		"My chest has the reward and I'm telling the truth!",
		"The reward isn't in any of our chests\\.?",
		"Both of them are telling the truth\\. Also, .+ has the reward in their chest\\.?");
	/** Statements that rule the NPC's chest out. */
	private static final List<Pattern> BAD = patterns(
		"One of us is telling the truth!",
		"They are both telling the truth\\. The reward isn't in .+'s chest\\.",
		"We are all telling the truth!",
		".+ is telling the truth and the reward is in his chest\\.",
		"My chest doesn't have the reward\\. At least one of the others is telling the truth!",
		"One of the others is lying\\.",
		"They are both telling the truth, the reward is in .+'s chest\\.",
		"They are both lying, the reward is in my chest!",
		"The reward is in my chest\\.",
		"The reward is not in my chest\\. They are both lying\\.",
		".+ is telling the truth\\.",
		"My chest has the reward\\.");

	private static final Pattern NPC = Patterns.compile("dungeons.puzzles.WeirdosSolver.NPC", "\\[NPC] (.+?): (.+)");

	private final List<AABB> wrong = new ArrayList<>();
	private AABB right;
	private RoomInfo.Located room;

	WeirdosSolver() {
		ChatHooks.onChat("\\[NPC] .+", this::onChat);
	}

	private static List<Pattern> patterns(String... regex) {
		List<Pattern> l = new ArrayList<>();
		for (String r : regex) l.add(Pattern.compile(r));
		return l;
	}

	private static boolean any(List<Pattern> l, String s) {
		for (Pattern p : l) if (p.matcher(s).matches()) return true;
		return false;
	}

	private void onChat(Matcher m) {
		if (room == null) return;
		Matcher n = NPC.matcher(m.group());
		if (!n.matches()) return;
		boolean good = any(GOOD, n.group(2).trim()), bad = !good && any(BAD, n.group(2).trim());
		if (!good && !bad) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof ArmorStand) || !e.getName().getString().equals(n.group(1))) continue;
			BlockPos rel = room.toRelative(BlockPos.containing(e.getX(), 69, e.getZ()));
			AABB chest = new AABB(room.toWorld(rel.getX() + 1, 69, rel.getZ()));
			if (good) right = chest;
			else if (!wrong.contains(chest)) wrong.add(chest);
			return;
		}
	}

	@Override
	public String room() {
		return "Three Weirdos";
	}

	@Override
	public boolean enabled() {
		return PuzzleSettings.WEIRDOS.get();
	}

	@Override
	public void enter(RoomInfo.Located loc, net.minecraft.client.multiplayer.ClientLevel level) {
		room = loc;
	}

	@Override
	public void render(WorldRender.Ctx ctx, RoomInfo.Located loc) {
		int ok = Theme.current.success(), no = Theme.current.danger();
		if (right != null) ctx.box(right, Puzzles.fill(ok), Puzzles.solid(ok), 2f, true);
		for (AABB b : wrong) ctx.box(b, Puzzles.fill(no), Puzzles.solid(no), 2f, true);
	}

	@Override
	public void reset() {
		room = null;
		right = null;
		wrong.clear();
	}
}
