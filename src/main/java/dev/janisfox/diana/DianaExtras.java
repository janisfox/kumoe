package dev.janisfox.diana;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

/** The Diana info HUD (chain, warp, loot share, Sphinx), the Griffin pet warning and the clear command. */
final class DianaExtras {
	// Examples (stripped): "You summoned your Griffin!", "Autopet equipped your [Lvl 100] Griffin! VIEW RULE",
	// "You despawned your Griffin!"
	private static final Pattern SUMMONED = Patterns.compile("diana.DianaExtras.SUMMONED", "^You summoned your (.+?)!$");
	private static final Pattern AUTOPET = Patterns.compile("diana.DianaExtras.AUTOPET", "^Autopet equipped your (?:\\[Lvl \\d+\\] )?(.+?)! VIEW RULE$");
	private static final Pattern DESPAWNED = Patterns.compile("diana.DianaExtras.DESPAWNED", "^You despawned your .+!$");
	// Tab list pet widget: a "Pet:" header followed by "[Lvl 100] Griffin" (assumed layout).
	private static final Pattern TAB_PET = Patterns.compile("diana.DianaExtras.TAB_PET", "^\\s*\\[Lvl \\d+\\] (.+?)\\s*$");

	private static final long WARN_GAP_MS = 20_000;

	private static String pet = "";
	private static boolean petKnown;
	private static long lastWarn;
	private static int ticks;

	private DianaExtras() {}

	static void init() {
		TextHud.of("diana.info", "Diana info", DianaExtras::lines)
			.title("Diana")
			.refreshTicks(5)
			.at(0.02f, 0.15f)
			.showWhen(() -> Diana.eventActive() && (Burrows.chainLine() != null || Warps.line() != null
				|| RareMobs.lootshareLine() != null || Sphinx.line() != null))
			.register();

		ChatHooks.onChat(SUMMONED, m -> setPet(m.group(1)));
		ChatHooks.onChat(AUTOPET, m -> setPet(m.group(1)));
		ChatHooks.onChat(DESPAWNED, m -> setPet(""));
		Safe.endTick(mc -> {
			if (mc.player == null || !Diana.inHub()) return;
			if (++ticks % 20 == 0) scanTabPet();
			Warps.update();
			if (ticks % 10 == 0) griffinCheck();
		});
		KumoeCommands.sub(() -> ClientCommands.literal("diana")
			.then(ClientCommands.literal("clear").executes(ctx -> {
				Burrows.clear();
				RareMobs.SHARED_GROUP.clear();
				Notify.chat("Diana waypoints cleared.");
				return Command.SINGLE_SUCCESS;
			})));
	}

	private static void setPet(String name) {
		pet = name.strip();
		petKnown = true;
	}

	private static void scanTabPet() {
		List<String> tab = SkyBlock.tabLines();
		for (int i = 0; i + 1 < tab.size(); i++) {
			if (!TextUtil.strip(tab.get(i)).strip().startsWith("Pet")) continue;
			var m = TAB_PET.matcher(TextUtil.strip(tab.get(i + 1)));
			if (m.matches()) setPet(m.group(1));
			return;
		}
	}

	private static void griffinCheck() {
		if (!DianaModule.GRIFFIN.isEnabled() || !petKnown || !Diana.holdingSpade()) return;
		if (pet.toLowerCase(Locale.ROOT).contains("griffin")) return;
		long now = System.currentTimeMillis();
		if (now - lastWarn < WARN_GAP_MS) return;
		lastWarn = now;
		Notify.title("§cNo Griffin pet", pet.isEmpty() ? "§7No pet is out" : "§7Active pet: " + pet);
	}

	private static List<Component> lines() {
		List<Component> out = new ArrayList<>(4);
		add(out, Burrows.chainLine());
		add(out, Warps.line());
		add(out, RareMobs.lootshareLine());
		add(out, Sphinx.line());
		return out;
	}

	private static void add(List<Component> out, String line) {
		if (line != null) out.add(Component.literal(line));
	}
}
