package dev.janisfox.mining;

import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import net.minecraft.network.chat.Component;

/** Scatha: worm spawn cooldown HUD (counted from the spawn message) and a title for the pet drop. */
final class Scatha {
	/** Chat: {@code "You hear the sound of something approaching..."} (worm spawn; wording unverified). */
	private static final Pattern SPAWN = Patterns.compile("mining.Scatha.SPAWN", "^You hear the sound of something approaching.*$");
	/** Chat: {@code "PET DROP! Scatha (+1 Magic Find)"}, possibly with a rarity word before the name. */
	private static final Pattern DROP = Patterns.compile("mining.Scatha.DROP", "^PET DROP! (?:\\w+ )?Scatha.*$");

	private static long spawnedAt;

	private Scatha() {}

	static void init() {
		ChatHooks.onChat(SPAWN, m -> {
			if (MiningModule.SCATHA.isEnabled()) spawnedAt = System.currentTimeMillis();
		});
		ChatHooks.onChat(DROP, m -> {
			if (MiningModule.SCATHA.isEnabled()) Notify.title("Scatha", "Pet drop!", true);
		});
		TextHud.of("mining.scatha", "Worm cooldown", Scatha::lines)
			.refreshTicks(5)
			.minWidth(90)
			.at(0.01f, 0.15f)
			.showWhen(() -> MiningModule.SCATHA.isEnabled() && spawnedAt > 0 && MiningModule.inMiningArea())
			.register();
	}

	private static List<Component> lines() {
		long left = spawnedAt + MiningModule.SCATHA_COOLDOWN.get() * 1000L - System.currentTimeMillis();
		Theme t = Theme.current;
		if (left <= 0) return List.of(Component.literal("Worm spawn ready").withColor(t.accent()));
		return List.of(Component.literal("Worm cooldown " + (left / 1000 + 1) + "s").withColor(t.textMuted()));
	}
}
