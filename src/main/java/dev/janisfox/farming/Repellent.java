package dev.janisfox.farming;

import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;

/**
 * Pest Repellent timer: starts from the chat line when you use a (MAX) Pest Repellent, shows the time left on the
 * Garden and toasts when it runs out. Saved per profile, so it survives relogs.
 */
final class Repellent {
	static final Feature FEATURE = Features.register(new Feature("farming.repellent", Category.FARMING, "Pest Repellent timer")
		.description("Time left on your Pest Repellent / Pest Repellent MAX, with a toast when it runs out."));

	/** Chat: {@code "YUM! Pests will now spawn 2x less while you break crops for the next 60m!"} (4x for MAX). */
	private static final Pattern USED = Pattern.compile("^YUM! Pests will now spawn (\\d+)x less while you break crops for the next (\\d+)m!$");

	public static final class State {
		public long endsAt;
		public int strength;
		public boolean warned = true;
	}

	private static final DataStore<State> STORE = DataStore.ofProfile("pest_repellent", State.class, State::new);
	private static int ticks;

	private Repellent() {}

	static void init() {
		ChatHooks.onChat(USED, m -> {
			if (!FEATURE.isEnabled()) return;
			int strength = Integer.parseInt(m.group(1));
			long minutes = Long.parseLong(m.group(2));
			STORE.edit(s -> {
				s.endsAt = System.currentTimeMillis() + minutes * 60_000L;
				s.strength = strength;
				s.warned = false;
			});
		});
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			State s = STORE.get();
			if (!FEATURE.isEnabled() || s.warned || s.endsAt == 0 || System.currentTimeMillis() < s.endsAt) return;
			STORE.edit(st -> st.warned = true);
			if (SkyBlock.isOn(Island.GARDEN)) Notify.toast("Pest Repellent", "ran out", true);
		});
		TextHud.of("farming.repellent", "Pest Repellent", Repellent::lines)
			.refreshTicks(20)
			.minWidth(90)
			.at(0.02f, 0.62f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.isOn(Island.GARDEN))
			.register();
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		State s = STORE.get();
		long left = s.endsAt - System.currentTimeMillis();
		if (left <= 0) return List.of(Component.literal("Repellent: none").withColor(t.danger() & 0xFFFFFF));
		return List.of(Component.literal("Repellent " + s.strength + "x: " + TextUtil.formatAge(java.time.Duration.ofMillis(left)))
			.withColor(t.success() & 0xFFFFFF));
	}
}
