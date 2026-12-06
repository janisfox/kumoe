package dev.janisfox.misc;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/** Trevor the Trapper: remembers the animal and area from his chat line and shows the time spent hunting it. */
final class Trevor {
	/** Chat: {@code "[NPC] Trevor: You can find your TRACKABLE animal near the Desert Settlement."} (unverified). */
	private static final Pattern START = Pattern.compile("^\\[NPC] Trevor(?: The Trapper)?: You can find your (.+?) animal near the (.+?)\\.$");
	/** Chat: {@code "Return to the Trapper soon to get a new animal to hunt!"}. */
	private static final Pattern DONE = Pattern.compile("^Return to the Trapper soon to get a new animal to hunt!$");
	/** Chat: {@code "Your mob died randomly, you are rewarded..."} style failure lines end the hunt too (unverified). */
	private static final Pattern FAILED = Pattern.compile("^Your mob died .*|^You failed to .*Trapper.*");

	private static String rarity = "", area = "";
	private static long startedAt;
	private static boolean done;
	private static long doneAt;

	private Trevor() {}

	static void init() {
		ChatHooks.onChat(START, Trevor::start);
		ChatHooks.onChat(DONE, m -> finish());
		ChatHooks.onChat(FAILED, m -> finish());
		TextHud.of("misc.trevor", "Trevor", Trevor::lines)
			.title("Trevor")
			.refreshTicks(10)
			.minWidth(110)
			.at(0.01f, 0.7f)
			.showWhen(() -> MiscModule.TREVOR.isEnabled() && SkyBlock.inSkyBlock() && startedAt > 0)
			.register();
	}

	private static void start(Matcher m) {
		rarity = m.group(1);
		area = m.group(2);
		startedAt = System.currentTimeMillis();
		done = false;
	}

	private static void finish() {
		if (startedAt == 0 || done) return;
		done = true;
		doneAt = System.currentTimeMillis();
	}

	private static String time(long ms) {
		long s = ms / 1000;
		return (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60);
	}

	private static List<Component> lines() {
		if (startedAt == 0) return List.of();
		long now = System.currentTimeMillis();
		if (done && now - doneAt > 60_000) {
			startedAt = 0;
			return List.of();
		}
		long end = done ? doneAt : now;
		return List.of(
			Component.literal("§7" + rarity + " §fanimal"),
			Component.literal("§7Near: §f" + area),
			Component.literal(done ? "§aDone §7in §f" + time(end - startedAt) : "§7Hunting: §f" + time(end - startedAt)));
	}
}
