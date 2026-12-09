package dev.janisfox.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Trophy fish tracker: counts per fish and tier from the catch chat line, session and persistent. */
final class TrophyFish {
	/** Chat: {@code "TROPHY FISH! You caught a Sulphur Skitter BRONZE."} (also "an Obfuscated Fish 1 SILVER."). */
	private static final Pattern CATCH = Patterns.compile("fishing.TrophyFish.CATCH", "^TROPHY FISH! You caught an? (.+?) (BRONZE|SILVER|GOLD|DIAMOND)\\.?$");

	/** Odger's menu title (unverified). */
	private static final String ODGER_TITLE = "Trophy Fishing";

	static final String[] TIERS = {"BRONZE", "SILVER", "GOLD", "DIAMOND"};
	/** Minecraft colors used for the tier names (item style colors). */
	static final String[] TIER_COLORS = {"§6", "§7", "§e", "§b"};
	/** All known trophy fish (Crimson Isle), in tab/menu order. Unknown names are appended when caught. */
	static final List<String> KNOWN = List.of(
		"Sulphur Skitter", "Obfuscated Fish 1", "Steaminghot Flounder", "Gusher", "Blobfish", "Obfuscated Fish 2",
		"Slugfish", "Flyfish", "Obfuscated Fish 3", "Lavahorse", "Mana Ray", "Volcanic Stonefish", "Vanille",
		"Skeleton Fish", "Moldfin", "Soul Fish", "Karate Fish", "Golden Fish");

	static final class Data {
		/** Fish name to counts per tier (bronze, silver, gold, diamond). */
		Map<String, int[]> counts = new TreeMap<>();
	}

	private static DataStore<Data> store;
	private static final Map<String, int[]> SESSION = new TreeMap<>();

	private TrophyFish() {}

	static void init() {
		store = DataStore.of("fishing_trophy", Data.class, Data::new);
		ChatHooks.onChat(CATCH, m -> {
			if (!FishingModule.TROPHY.isEnabled()) return;
			int tier = tier(m.group(2));
			if (tier < 0) return;
			String fish = m.group(1);
			store.get().counts.computeIfAbsent(fish, k -> new int[4])[tier]++;
			store.markDirty();
			SESSION.computeIfAbsent(fish, k -> new int[4])[tier]++;
			if (FishingModule.TROPHY_NUMBERS.isEnabled()) {
				int[] c = store.get().counts.get(fish);
				Notify.chat(fish + " " + TIER_COLORS[tier] + TIERS[tier] + "§r: #" + c[tier] + " of this tier, " + sum(c) + " of this fish.");
			}
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!FishingModule.ODGER.isEnabled() || !ContainerHooks.title(screen).equals(ODGER_TITLE)) return;
			int[] tiers = new int[4];
			for (int[] c : store.get().counts.values()) for (int i = 0; i < 4; i++) tiers[i] += c[i];
			String text = "Kumoe total caught: " + (tiers[0] + tiers[1] + tiers[2] + tiers[3]) + "  (" + TIER_COLORS[0] + tiers[0]
				+ " §7/ " + TIER_COLORS[1] + tiers[1] + " §7/ " + TIER_COLORS[2] + tiers[2] + " §7/ " + TIER_COLORS[3] + tiers[3] + "§7)";
			g.text(Minecraft.getInstance().font, text, ContainerHooks.left(screen), ContainerHooks.top(screen) - 11, Theme.current.textMuted(), true);
		});
		TextHud.of("fishing.trophy", "Trophy fish", TrophyFish::lines)
			.title("Trophy fish")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.01f, 0.6f)
			.showWhen(() -> FishingModule.TROPHY.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE))
			.register();
	}

	static void resetSession() {
		SESSION.clear();
	}

	/** Persistent counts (live map, do not modify). */
	static Map<String, int[]> counts() {
		return store.get().counts;
	}

	private static int sum(int[] c) {
		return c[0] + c[1] + c[2] + c[3];
	}

	private static int tier(String name) {
		for (int i = 0; i < TIERS.length; i++) if (TIERS[i].equals(name.toUpperCase(Locale.ROOT))) return i;
		return -1;
	}

	private static List<Component> lines() {
		if (SESSION.isEmpty()) return List.of();
		Theme t = Theme.current;
		List<Component> out = new ArrayList<>();
		int total = 0;
		for (Map.Entry<String, int[]> e : SESSION.entrySet()) {
			StringBuilder sb = new StringBuilder();
			int[] c = e.getValue();
			for (int i = 0; i < 4; i++) {
				total += c[i];
				if (c[i] > 0) sb.append(TIER_COLORS[i]).append(TIERS[i].charAt(0)).append(c[i]).append(' ');
			}
			if (out.size() < 8) {
				out.add(Component.literal(e.getKey() + " ").withColor(t.text()).append(Component.literal(sb.toString().trim())));
			}
		}
		out.add(Component.literal("Session total: " + total).withColor(t.textMuted()));
		return out;
	}
}
