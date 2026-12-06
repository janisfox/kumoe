package dev.janisfox.chatplus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.storage.StorageCache;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/**
 * Tab completion for commands the Hypixel server does not describe to the client: {@code /warp}, {@code /gfs},
 * {@code /viewrecipe}, {@code /joininstance} and player names after party / message commands. Called from
 * {@code CommandSuggestionsMixin}; returns null to leave the vanilla suggestions alone.
 */
public final class ChatCompletions {
	public static final Feature FEATURE = Features.register(new Feature("chat.completions", Category.CHAT, "Command tab completion")
		.description("Suggests warps, sack items, recipes, dungeon floors and player names for /warp, /gfs, /viewrecipe, /joininstance, /p and /msg."));

	// Common warp names from memory; the server accepts more.
	private static final List<String> WARPS = List.of("hub", "da", "dh", "castle", "crypt", "museum", "barn", "desert", "park", "spider",
		"end", "nether", "isle", "gold", "deep", "mines", "forge", "trapper", "stonks", "wizard", "garden", "jungle", "kuudra", "howl", "carnival", "elizabeth");
	private static final List<String> INSTANCES = List.of(
		"catacombs_floor_one", "catacombs_floor_two", "catacombs_floor_three", "catacombs_floor_four", "catacombs_floor_five",
		"catacombs_floor_six", "catacombs_floor_seven",
		"master_catacombs_floor_one", "master_catacombs_floor_two", "master_catacombs_floor_three", "master_catacombs_floor_four",
		"master_catacombs_floor_five", "master_catacombs_floor_six", "master_catacombs_floor_seven",
		"kuudra_normal", "kuudra_hot", "kuudra_burning", "kuudra_fiery", "kuudra_infernal");
	private static final Set<String> PLAYER_FIRST = Set.of("msg", "w", "tell", "message", "whisper", "invite", "visit", "trade");
	private static final Set<String> PARTY_PLAYER_SUB = Set.of("invite", "kick", "transfer", "promote", "demote", "kickoffline");
	private static final Set<String> FRIEND_PLAYER_SUB = Set.of("add", "remove", "accept", "deny");
	private static final int LIMIT = 60;

	private ChatCompletions() {}

	/** Loads the class so its features and settings register at startup. */
	static void init() {}

	/** Suggestions for the text before the cursor, or null when this input is not handled. */
	public static Suggestions suggest(String value, int cursor) {
		if (!FEATURE.isEnabled() || !SkyBlock.onHypixel() || cursor > value.length() || !value.startsWith("/")) return null;
		String before = value.substring(0, cursor);
		String[] tokens = before.substring(1).split(" ", -1);
		if (tokens.length < 2) return null;
		String cmd = tokens[0].toLowerCase(Locale.ROOT);
		int arg = tokens.length - 1;
		String partial = tokens[arg].toLowerCase(Locale.ROOT);

		List<String> options = null;
		if (arg == 1) {
			switch (cmd) {
				case "warp" -> options = WARPS;
				case "gfs", "getfromsacks" -> options = sackIds();
				case "viewrecipe" -> options = recipeIds(partial);
				case "joininstance" -> options = INSTANCES;
				case "p", "party" -> options = List.of("invite", "kick", "transfer", "promote", "demote", "disband", "leave", "list", "warp", "settings", "mute", "unmute");
				case "friend", "f" -> options = List.of("add", "remove", "accept", "deny", "list", "best", "notifications");
				default -> {
					if (PLAYER_FIRST.contains(cmd)) options = players();
				}
			}
		} else if (arg == 2) {
			String sub = tokens[1].toLowerCase(Locale.ROOT);
			if ((cmd.equals("p") || cmd.equals("party")) && PARTY_PLAYER_SUB.contains(sub)) options = players();
			else if ((cmd.equals("friend") || cmd.equals("f")) && FRIEND_PLAYER_SUB.contains(sub)) options = players();
		}
		if (options == null) return null;

		SuggestionsBuilder builder = new SuggestionsBuilder(before, before.length() - tokens[arg].length());
		int count = 0;
		for (String o : options) {
			if (!o.toLowerCase(Locale.ROOT).startsWith(partial)) continue;
			builder.suggest(o);
			if (++count >= LIMIT) break;
		}
		return builder.build();
	}

	private static List<String> players() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.getConnection() == null) return List.of();
		Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
			String n = info.getProfile().name();
			// Hypixel pads the tab list with NPCs and fake entries; real names are 3-16 word characters.
			if (n.matches("\\w{3,16}")) names.add(n);
		}
		return new ArrayList<>(names);
	}

	private static List<String> sackIds() {
		Set<String> ids = new TreeSet<>();
		for (var menu : StorageCache.menus().entrySet()) {
			if (!menu.getKey().startsWith("sack:")) continue;
			for (StorageCache.Entry e : menu.getValue().items) if (!e.id.isEmpty()) ids.add(e.id);
		}
		return new ArrayList<>(ids);
	}

	private static List<String> recipeIds(String partial) {
		List<String> out = new ArrayList<>();
		String p = partial.toUpperCase(Locale.ROOT);
		for (RepoItems.Item item : RepoItems.all()) {
			if (item.id().startsWith(p)) out.add(item.id());
		}
		java.util.Collections.sort(out);
		return out;
	}
}
