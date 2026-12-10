package dev.janisfox.mining;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.repo.KumoeData;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/**
 * Fetchur's daily request (Dwarven Mines) from {@code data/mining/fetchur.json}: everyone gets the same item, by the
 * day of the month in Hypixel server time (US Eastern), resetting at midnight there. Marked done once he thanks you.
 */
final class Fetchur {
	static final Feature FEATURE = Features.register(new Feature("mining.fetchur", Category.MINING, "Fetchur's request")
		.description("Shows what Fetchur wants today and when it changes, in the Dwarven Mines. From the Kumoe data repo."));

	/** Hypixel server time. */
	private static final ZoneId SERVER = ZoneId.of("America/New_York");
	/** Chat: {@code "[NPC] Fetchur: thanks thats probably what i needed"} (delivered) / {@code "[NPC] Fetchur: come back another time, maybe tmrw"}. */
	private static final Pattern DONE = Pattern.compile("^\\[NPC\\] Fetchur: (?:thanks thats probably what i needed|come back another time, maybe tmrw)$");

	public static final class State {
		/** Server date (ISO) of the last delivery. */
		public String doneOn = "";
	}

	private static final DataStore<State> STORE = DataStore.ofProfile("fetchur", State.class, State::new);
	private static List<MiningData.FetchurItem> items = List.of();

	private Fetchur() {}

	static void init() {
		KumoeData.json("mining/fetchur.json", json -> items = MiningData.parseFetchur(json));
		ChatHooks.onChat(DONE, m -> {
			if (FEATURE.isEnabled()) STORE.edit(s -> s.doneOn = today().toString());
		});
		TextHud.of("mining.fetchur", "Fetchur's request", Fetchur::lines)
			.title("Fetchur")
			.refreshTicks(20)
			.minWidth(120)
			.at(0.75f, 0.4f)
			.showWhen(() -> FEATURE.isEnabled() && !items.isEmpty() && SkyBlock.isOn(Island.DWARVEN_MINES))
			.register();
	}

	private static LocalDate today() {
		return ZonedDateTime.now(SERVER).toLocalDate();
	}

	private static List<Component> lines() {
		Theme t = Theme.current;
		LocalDate day = today();
		MiningData.FetchurItem item = MiningData.fetchurOn(items, day);
		boolean done = day.toString().equals(STORE.get().doneOn);
		ZonedDateTime next = day.plusDays(1).atStartOfDay(SERVER);
		String left = TextUtil.formatAge(Duration.between(ZonedDateTime.now(SERVER), next));
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(item.label()).withColor((done ? t.textMuted() : t.text()) & 0xFFFFFF));
		out.add(Component.literal((done ? "Done, next " : "Changes in ") + left
			+ (done ? ": " + MiningData.fetchurOn(items, day.plusDays(1)).label() : "")).withColor(t.textMuted() & 0xFFFFFF));
		return out;
	}
}
