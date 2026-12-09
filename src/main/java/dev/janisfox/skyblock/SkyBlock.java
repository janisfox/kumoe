package dev.janisfox.skyblock;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.chat.LineRecorder;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.TeamColor;

/**
 * Where the player is: on Hypixel, in SkyBlock, which island and which area.
 *
 * <p>Refreshed every {@value #UPDATE_INTERVAL} ticks from the sidebar scoreboard and the tab list.
 * All getters are cheap and safe to call every frame from the client thread.
 *
 * <p>When Hypixel's Mod API reports a location ({@link HypixelModApi}), it decides "on Hypixel", "in SkyBlock" and
 * the island; the scoreboard and tab list remain the fallback and still provide the area.
 *
 * <ul>
 *   <li>Hypixel: server brand or address contains "hypixel".</li>
 *   <li>SkyBlock: sidebar title contains "SKYBLOCK".</li>
 *   <li>Island: tab list line {@code Area: <name>} or {@code Dungeon: <name>}.</li>
 *   <li>Area: sidebar line starting with {@code ⏣} (or {@code ф} in the Rift).</li>
 * </ul>
 */
public final class SkyBlock {
	private static final int UPDATE_INTERVAL = 10;
	private static final Pattern TAB_ISLAND = Patterns.compile("skyblock.SkyBlock.TAB_ISLAND", "^(?:Area|Dungeon): (.+)$");
	private static final Comparator<PlayerInfo> TAB_ORDER = Comparator.<PlayerInfo>comparingInt(p -> -p.getTabListOrder())
		.thenComparing(p -> p.getTeam() == null ? "" : p.getTeam().getName())
		.thenComparing(p -> p.getProfile().name(), String::compareToIgnoreCase);

	private static final List<Consumer<Island>> ISLAND_LISTENERS = new CopyOnWriteArrayList<>();

	private static boolean onHypixel;
	private static boolean inSkyBlock;
	private static Island island = Island.NONE;
	private static String islandName = "";
	private static String area = "";
	private static String scoreboardTitle = "";
	private static List<String> scoreboardLines = List.of();
	private static List<Component> scoreboardFormatted = List.of();
	private static List<String> tabLines = List.of();
	private static int ticks;

	private SkyBlock() {}

	public static void init() {
		// A server switch: refresh on the next tick instead of waiting up to half a second.
		HypixelModApi.onLocation(loc -> ticks = UPDATE_INTERVAL);
		Safe.endTick(mc -> {
			if (++ticks >= UPDATE_INTERVAL) {
				ticks = 0;
				try {
					update(mc);
				} catch (RuntimeException e) {
					Kumoe.LOGGER.warn("SkyBlock location update failed", e);
				}
			}
		});
	}

	// ---------------------------------------------------------------- queries

	public static boolean onHypixel() { return onHypixel; }
	public static boolean inSkyBlock() { return inSkyBlock; }
	/** {@link Island#NONE} outside SkyBlock, {@link Island#UNKNOWN} for islands not in the enum. */
	public static Island island() { return island; }
	/** Raw island name from the tab list, e.g. "Hub". Empty outside SkyBlock. */
	public static String islandName() { return islandName; }
	/** Sub-area from the sidebar, e.g. "Village". Empty if unknown. */
	public static String area() { return area; }
	public static String scoreboardTitle() { return scoreboardTitle; }
	/** Sidebar lines top to bottom, formatting and emoji removed. */
	public static List<String> scoreboardLines() { return scoreboardLines; }

	/** The sidebar lines with Hypixel's formatting, same order and size as {@link #scoreboardLines()}. */
	public static List<Component> scoreboardFormatted() { return scoreboardFormatted; }
	/** Tab list entries in display order, formatting removed. Empty entries are skipped. */
	public static List<String> tabLines() { return tabLines; }

	public static boolean isOn(Island... islands) {
		for (Island i : islands) if (island == i) return true;
		return false;
	}

	/** Called on the client thread whenever the island changes (including to {@link Island#NONE}). */
	public static void onIslandChange(Consumer<Island> listener) {
		ISLAND_LISTENERS.add(listener);
	}

	// ---------------------------------------------------------------- update

	private static void update(Minecraft mc) {
		ClientPacketListener conn = mc.getConnection();
		if (mc.level == null || mc.player == null || conn == null) {
			reset();
			return;
		}

		onHypixel = detectHypixel(mc, conn);
		readScoreboard(mc);
		readTabList(conn);
		LineRecorder.recordAll(LineRecorder.Kind.SCOREBOARD, scoreboardLines);
		LineRecorder.recordAll(LineRecorder.Kind.TAB, tabLines);

		inSkyBlock = onHypixel && isSkyBlockTitle(scoreboardTitle);
		ModApiWire.Location loc = HypixelModApi.location();
		if (loc != null) {
			onHypixel = true;
			inSkyBlock = loc.isSkyBlock();
		}

		String newIslandName = "";
		String newArea = "";
		if (inSkyBlock) {
			for (String line : tabLines) {
				Matcher m = TAB_ISLAND.matcher(line);
				if (m.matches()) {
					newIslandName = m.group(1).trim();
					break;
				}
			}
			for (String line : scoreboardLines) {
				if (line.startsWith("⏣") || line.startsWith("ф")) {
					newArea = line.substring(1).trim();
					break;
				}
			}
		}
		area = newArea;
		Island fromTab = Island.fromName(newIslandName);
		Island fromApi = loc != null && inSkyBlock ? Island.fromMode(loc.mode()) : Island.UNKNOWN;
		Island newIsland = !inSkyBlock ? Island.NONE : fromApi != Island.UNKNOWN ? fromApi : fromTab;
		if (inSkyBlock && newIslandName.isEmpty() && newIsland != Island.UNKNOWN) newIslandName = newIsland.displayName;
		setIsland(newIsland, newIslandName);
	}

	private static void reset() {
		onHypixel = false;
		inSkyBlock = false;
		area = "";
		scoreboardTitle = "";
		scoreboardLines = List.of();
		scoreboardFormatted = List.of();
		tabLines = List.of();
		setIsland(Island.NONE, "");
	}

	private static void setIsland(Island newIsland, String name) {
		boolean changed = newIsland != island || !name.equals(islandName);
		island = newIsland;
		islandName = name;
		if (!changed) return;
		for (Consumer<Island> l : ISLAND_LISTENERS) {
			try {
				l.accept(newIsland);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Island change listener failed", e);
			}
		}
	}

	private static boolean detectHypixel(Minecraft mc, ClientPacketListener conn) {
		String brand = conn.serverBrand();
		if (brand != null && brand.toLowerCase(Locale.ROOT).contains("hypixel")) return true;
		ServerData server = mc.getCurrentServer();
		return server != null && server.ip != null && server.ip.toLowerCase(Locale.ROOT).contains("hypixel");
	}

	private static boolean isSkyBlockTitle(String title) {
		String t = title.toUpperCase(Locale.ROOT);
		return t.contains("SKYBLOCK") || t.contains("SKIBLOCK"); // the latter on April Fools
	}

	/** Mirrors the vanilla sidebar: team-color slot first, then the regular sidebar slot. */
	private static void readScoreboard(Minecraft mc) {
		Scoreboard scoreboard = mc.level.getScoreboard();
		Objective objective = null;
		PlayerTeam ownTeam = scoreboard.getPlayersTeam(mc.player.getScoreboardName());
		if (ownTeam != null) {
			Optional<TeamColor> color = ownTeam.getColor();
			if (color.isPresent()) objective = scoreboard.getDisplayObjective(color.get().displaySlot());
		}
		if (objective == null) objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) {
			scoreboardTitle = "";
			scoreboardLines = List.of();
			scoreboardFormatted = List.of();
			return;
		}

		scoreboardTitle = TextUtil.clean(objective.getDisplayName().getString());
		List<String> lines = new ArrayList<>();
		List<Component> formatted = new ArrayList<>();
		scoreboard.listPlayerScores(objective).stream()
			.filter(e -> !e.isHidden())
			.sorted(Comparator.comparing(PlayerScoreEntry::value).reversed()
				.thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER))
			.limit(15)
			.forEach(e -> {
				Component name = PlayerTeam.formatNameForTeam(scoreboard.getPlayersTeam(e.owner()), e.ownerName());
				lines.add(TextUtil.clean(name.getString()));
				formatted.add(name);
			});
		scoreboardLines = List.copyOf(lines);
		scoreboardFormatted = List.copyOf(formatted);
	}

	private static void readTabList(ClientPacketListener conn) {
		List<String> lines = new ArrayList<>();
		conn.getListedOnlinePlayers().stream().sorted(TAB_ORDER).forEach(p -> {
			Component display = p.getTabListDisplayName();
			if (display == null) return;
			String s = TextUtil.clean(display.getString());
			if (!s.isEmpty()) lines.add(s);
		});
		tabLines = List.copyOf(lines);
	}
}
