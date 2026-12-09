package dev.janisfox.economy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Purse and bank HUD with session gain and coins per hour.
 *
 * <p>Purse comes from the sidebar, bank from the tab list. <b>Only gains count</b> toward the session total and the
 * rate: spending (a drop in purse) just moves the baseline, so buying things never lowers your coins/hour. Coins
 * that merely moved out of the bank in the same moment (withdrawals) are not counted as earned. Time only advances
 * while coins are coming in (see {@link RateTracker}).
 */
public final class PurseTracker {
	/** {@code Purse: 1,234,567}, {@code Piggy: 1,234}, {@code Purse: 1,234,567 (+5)}, {@code Piggy: 12,345 (-300)} */
	private static final Pattern PURSE = Patterns.compile("economy.PurseTracker.PURSE", "^(?:Purse|Piggy):\\s*([\\d,]+(?:\\.\\d+)?)(?:\\s*\\([+-][\\d,.]+\\))?");
	/** Tab list: {@code Bank: 12.3M}, {@code Bank: 1,234,567}, possibly followed by {@code / 5.1M}. */
	private static final Pattern BANK = Patterns.compile("economy.PurseTracker.BANK", "^Bank:\\s*([\\d.,]+[kKmMbB]?)");

	private static final int POLL_TICKS = 10;

	public static final Feature FEATURE = Features.register(new Feature("economy.purse", Category.HUD, "Purse & bank tracker")
		.description("Shows your purse, bank, session gain and coins per hour. Only coins gained count, spending does not lower the rate."));

	public static final BoolSetting SHOW_BANK = Settings.register(
		new BoolSetting("economy.purse.bank", Category.HUD, "Show bank", true)
			.description("Show the bank balance when the tab list displays it.")
			.parent(FEATURE));

	public static final BoolSetting SHOW_RATE = Settings.register(
		new BoolSetting("economy.purse.rate", Category.HUD, "Show session and coins/hour", true)
			.description("Show coins gained this session and the hourly rate.")
			.parent(FEATURE));

	public static final ActionSetting RESET = Settings.register(
		new ActionSetting("economy.purse.reset", Category.HUD, "Reset session", "Reset", PurseTracker::reset)
			.description("Clears the session gain and coins per hour.")
			.parent(FEATURE));

	private static final RateTracker RATE = new RateTracker(Duration.ofSeconds(120));
	private static double purse = Double.NaN;
	private static double bank = Double.NaN;
	private static double lastPurse = Double.NaN;
	private static double lastBank = Double.NaN;
	private static int ticks;

	private PurseTracker() {}

	static void init() {
		Safe.endTick(mc -> {
			if (++ticks < POLL_TICKS) return;
			ticks = 0;
			poll();
		});
		TextHud.of("economy.purse", "Purse", PurseTracker::lines)
			.title("Purse")
			.refreshTicks(20)
			.at(0.02f, 0.45f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	/** Clears session gain and rate; the purse baseline is kept. */
	public static void reset() {
		RATE.reset();
		Notify.chat("Purse session reset.");
	}

	/** Coins gained this session (gains only). */
	public static double sessionGain() {
		return RATE.total();
	}

	/** Coins per hour over active time. */
	public static double perHour() {
		return RATE.perHour();
	}

	/** Current purse, or NaN if unknown. */
	public static double purse() {
		return purse;
	}

	/** Current bank, or NaN if the tab list does not show it. */
	public static double bank() {
		return bank;
	}

	private static void poll() {
		if (!SkyBlock.inSkyBlock()) {
			// baselines are meaningless across lobbies / profile switches
			lastPurse = Double.NaN;
			lastBank = Double.NaN;
			return;
		}
		double newPurse = Double.NaN, newBank = Double.NaN;
		for (String line : SkyBlock.scoreboardLines()) {
			Matcher m = PURSE.matcher(line);
			if (m.find()) {
				newPurse = TextUtil.parseNumber(m.group(1));
				break;
			}
		}
		for (String line : SkyBlock.tabLines()) {
			Matcher m = BANK.matcher(line.trim());
			if (m.find()) {
				newBank = TextUtil.parseNumber(m.group(1));
				break;
			}
		}
		if (!Double.isNaN(newBank)) bank = newBank;
		if (Double.isNaN(newPurse)) return;
		purse = newPurse;

		if (!Double.isNaN(lastPurse) && newPurse > lastPurse) {
			double gain = newPurse - lastPurse;
			// coins that left the bank in the same snapshot were moved, not earned
			if (!Double.isNaN(lastBank) && !Double.isNaN(newBank) && newBank < lastBank) {
				gain -= Math.min(gain, lastBank - newBank);
			}
			RATE.add(gain);
		}
		lastPurse = newPurse;
		if (!Double.isNaN(newBank)) lastBank = newBank;
	}

	private static List<Component> lines() {
		if (Double.isNaN(purse)) return List.of();
		List<Component> out = new ArrayList<>(4);
		out.add(Component.literal("Purse §f" + TextUtil.formatCoins(purse)));
		if (SHOW_BANK.get() && !Double.isNaN(bank)) out.add(Component.literal("Bank §f" + TextUtil.formatCoinsShort(bank)));
		if (SHOW_RATE.get()) {
			out.add(Component.literal("Session §f+" + TextUtil.formatCoinsShort(RATE.total())));
			out.add(Component.literal("Rate §f" + TextUtil.formatCoinsShort(RATE.perHour()) + "/h" + (RATE.isPaused() ? " §7(paused)" : "")));
		}
		return out;
	}
}
