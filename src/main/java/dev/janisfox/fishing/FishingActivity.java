package dev.janisfox.fishing;

import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.Items;

/**
 * Whether the player is fishing right now: a rod in the hand or a cast bobber, or Fishing XP gained in the last few
 * seconds. Fishing warnings (hotspot gone, ...) are only useful then.
 */
public final class FishingActivity {
	/** Action bar: {@code "+12.5 Fishing (1,234/5,000)"}. */
	private static final Pattern FISHING_XP = Patterns.compile("fishing.FishingActivity.FISHING_XP", ".*\\+[\\d,.]+ Fishing \\(.*");
	private static final long GRACE_MS = 8_000;

	private static long lastActive;

	private FishingActivity() {}

	static void init() {
		ChatHooks.onActionBar(FISHING_XP, m -> lastActive = System.currentTimeMillis());
		Safe.endTick(mc -> {
			if (mc.player == null) return;
			if (mc.player.fishing != null || mc.player.getMainHandItem().is(Items.FISHING_ROD)) lastActive = System.currentTimeMillis();
		});
	}

	/** True while fishing or within a few seconds of it (rod in hand, bobber out or Fishing XP gained). */
	public static boolean active() {
		return Minecraft.getInstance().player != null && System.currentTimeMillis() - lastActive < GRACE_MS;
	}
}
