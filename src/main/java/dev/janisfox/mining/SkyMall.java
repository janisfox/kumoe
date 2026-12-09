package dev.janisfox.mining;

import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.skyblock.SkyBlockCalendar;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Sky Mall (HOTM perk): remembers today's buff from the chat message at each new SkyBlock day and shows it with the
 * time until it changes, while you are in the mines. The buff lasts one SkyBlock day (20 real minutes).
 */
final class SkyMall {
	static final Feature FEATURE = Features.register(new Feature("mining.skymall", Category.MINING, "Sky Mall buff")
		.description("Shows today's Sky Mall buff and the time until it changes, in the Dwarven Mines, Crystal Hollows and Mineshafts."));
	static final BoolSetting TOAST = Settings.register(
		new BoolSetting("mining.skymall.toast", Category.MINING, "Toast when it changes", false).parent(FEATURE));

	/** Chat (after "New day! Your Sky Mall buff changed!"): {@code "New buff: Gain +100 ⸕ Mining Speed."}. */
	private static final Pattern BUFF = Patterns.compile("mining.SkyMall.BUFF", "^New buff: (.+?)\\.?$");

	/** Saved buff and the SkyBlock day it was announced. */
	public static final class State {
		public String buff = "";
		public long dayStart;
	}

	private static final DataStore<State> STORE = DataStore.ofProfile("sky_mall", State.class, State::new);

	private SkyMall() {}

	static void init() {
		ChatHooks.onChat(BUFF, m -> {
			if (!FEATURE.isEnabled()) return;
			String buff = m.group(1).strip();
			STORE.edit(s -> {
				s.buff = buff;
				// The message comes at the start of a day; allow for a local clock that is a little behind.
				s.dayStart = dayStart(System.currentTimeMillis() + 120_000L);
			});
			if (TOAST.get()) Notify.toast("Sky Mall", buff);
		});
		TextHud.of("mining.skymall", "Sky Mall buff", SkyMall::lines)
			.title("Sky Mall")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.75f, 0.3f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.isOn(Island.DWARVEN_MINES, Island.CRYSTAL_HOLLOWS, Island.MINESHAFT))
			.register();
	}

	private static long dayStart(long now) {
		long since = now - SkyBlockCalendar.EPOCH_MS;
		return SkyBlockCalendar.EPOCH_MS + since / SkyBlockCalendar.DAY_MS * SkyBlockCalendar.DAY_MS;
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		State s = STORE.get();
		long now = System.currentTimeMillis();
		long nextDay = dayStart(now) + SkyBlockCalendar.DAY_MS;
		String left = "changes in " + TextUtil.formatAge(java.time.Duration.ofMillis(nextDay - now));
		if (s.buff.isEmpty() || s.dayStart != dayStart(now)) {
			return List.of(
				Component.literal("Unknown, wait for the next day").withColor(t.textMuted() & 0xFFFFFF),
				Component.literal(left).withColor(t.textMuted() & 0xFFFFFF));
		}
		return List.of(
			Component.literal(s.buff).withColor(t.accent() & 0xFFFFFF),
			Component.literal(left).withColor(t.textMuted() & 0xFFFFFF));
	}
}
