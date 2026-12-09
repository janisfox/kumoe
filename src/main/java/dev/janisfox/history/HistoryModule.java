package dev.janisfox.history;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.time.LocalDate;

import com.mojang.brigadier.Command;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.economy.Networth;
import dev.janisfox.economy.PurseTracker;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.progression.Progression;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Safe;

/**
 * {@code /kumoe history}: your profile over time. Once a minute while in SkyBlock, today's entry of the current
 * profile is updated with networth, purse, bank and the levels Kumoe knows (from the Hypixel API if a key is set, and
 * from what was seen in game). Stored per profile in {@code config/kumoe/data/<uuid>/<profile>/history.json}, never
 * sent anywhere.
 */
public final class HistoryModule implements Module {
	public static final Feature HISTORY = Features.register(new Feature("profile.history", Category.PROFILE, "Profile history")
		.description("Keeps one snapshot per day of your networth, purse, bank and levels on this computer, "
			+ "and shows them as graphs with weekly and monthly changes (/kumoe history)."));

	private static final int INTERVAL_TICKS = 20 * 60;
	static final DataStore<HistoryData.History> STORE = DataStore.ofProfile("history", HistoryData.History.class, HistoryData.History::new);
	private static int ticks = INTERVAL_TICKS - 20 * 15; // first snapshot 15 s after joining

	@Override
	public void init() {
		Safe.endTick(mc -> {
			if (++ticks < INTERVAL_TICKS) return;
			ticks = 0;
			if (HISTORY.isEnabled() && mc.player != null && SkyBlock.inSkyBlock() && ProfileState.known()) snapshot();
		});
		KumoeCommands.sub(() -> literal("history").executes(ctx -> {
			if (!HISTORY.isEnabled()) {
				Notify.chat("§cProfile history is disabled in settings.");
				return 0;
			}
			KumoeClient.openScreen(new HistoryScreen(null));
			return Command.SINGLE_SUCCESS;
		}));
	}

	/** Updates today's entry with what is known right now. */
	static void snapshot() {
		HistoryData.Day d = new HistoryData.Day();
		d.date = LocalDate.now().toString();
		double nw = Networth.refresh();
		if (nw > 0) d.networth = nw;
		double purse = PurseTracker.purse();
		if (!Double.isNaN(purse)) d.purse = purse;
		double bank = PurseTracker.bank();
		if (!Double.isNaN(bank)) d.bank = bank;
		Progression.state().stats.forEach((k, v) -> {
			if (v != null && !v.isNaN() && (k.startsWith("skill.") || k.startsWith("slayer.") || k.equals("catacombs")
				|| k.equals("sb_level") || k.equals("magical_power") || k.equals("hotm"))) {
				d.stats.put(k, v);
			}
		});
		STORE.edit(h -> HistoryData.record(h, d));
	}
}
