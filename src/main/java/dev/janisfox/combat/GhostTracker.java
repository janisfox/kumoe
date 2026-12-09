package dev.janisfox.combat;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.entity.SkyBlockMob;
import dev.janisfox.feature.Category;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tracker.ProfitTracker;
import dev.janisfox.tracker.TrackerHud;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;

/**
 * Ghost kills and drops in the Dwarven Mines. A ghost counts as killed when its name tag disappears while it is close
 * to the player (the game sends no kill message), so a ghost that despawns right next to you is also counted.
 * Drops come from the rare drop chat line.
 */
public final class GhostTracker {
	// "RARE DROP! (Sorrow)", "VERY RARE DROP! (Volta) (+120% ✯ Magic Find)"
	private static final Pattern DROP = Patterns.compile("combat.GhostTracker.DROP", 
		"^\\s*(?:RARE|VERY RARE|CRAZY RARE|INSANE) DROP!\\s*\\((.+?)\\)(?: \\(\\+[\\d,.]+% ✯ Magic Find\\))?\\s*$");

	private static ProfitTracker tracker;

	private GhostTracker() {}

	public static void init() {
		tracker = new ProfitTracker("ghosts", "Ghosts", Category.SLAYER);
		TrackerHud.register(tracker, () -> CombatSettings.GHOSTS.isEnabled() && SkyBlock.isOn(Island.DWARVEN_MINES));
		MobDetector.onMobDespawn(GhostTracker::onDespawn);
		ChatHooks.onChat(DROP, GhostTracker::onDrop);
	}

	private static void onDespawn(SkyBlockMob mob) {
		if (!CombatSettings.GHOSTS.isEnabled() || !SkyBlock.isOn(Island.DWARVEN_MINES) || !mob.name().equals("Ghost")) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mob.entity() == null || mob.entity().distanceToSqr(mc.player) > 20 * 20) return;
		tracker.addCount("Ghosts killed");
	}

	private static void onDrop(Matcher m) {
		if (!CombatSettings.GHOSTS.isEnabled() || !SkyBlock.isOn(Island.DWARVEN_MINES)) return;
		tracker.addItem(MobNames.itemId(m.group(1)), 1);
	}
}
