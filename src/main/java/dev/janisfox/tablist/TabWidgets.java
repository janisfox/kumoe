package dev.janisfox.tablist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/**
 * The SkyBlock tab list grouped into widgets. A line whose first visible text is bold starts a new widget
 * ({@code §e§lAccount Info}, {@code §e§lPlayers §r§a(20)}); text after the bold part of that line becomes its first
 * body line. Re-read every {@value #INTERVAL} ticks while in SkyBlock; {@link #version()} changes with every re-read
 * that produced different content.
 */
public final class TabWidgets {
	private static final int INTERVAL = 10;
	/** {@code "Players (20)"}. */
	private static final Pattern PLAYERS = Pattern.compile("^Players\\b.*");
	private static final Comparator<PlayerInfo> ORDER = Comparator.<PlayerInfo>comparingInt(p -> -p.getTabListOrder())
		.thenComparing(p -> p.getTeam() == null ? "" : p.getTeam().getName())
		.thenComparing(p -> p.getProfile().name(), String::compareToIgnoreCase);

	private static List<TabWidget> widgets = List.of();
	private static int version;
	private static int ticks;

	private TabWidgets() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < INTERVAL) return;
			ticks = 0;
			if (!SkyBlock.inSkyBlock()) {
				if (!widgets.isEmpty()) {
					widgets = List.of();
					version++;
				}
				return;
			}
			try {
				refresh(mc);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Tab widget parsing failed", e);
			}
		});
	}

	public static List<TabWidget> all() { return widgets; }

	/** Increases whenever {@link #all()} changed. */
	public static int version() { return version; }

	/** First widget whose title starts with {@code prefix} (ignoring case), or null. */
	public static TabWidget find(String prefix) {
		if (prefix == null || prefix.isBlank()) return null;
		for (TabWidget w : widgets) if (w.titled(prefix.strip())) return w;
		return null;
	}

	// ---------------------------------------------------------------- parsing

	private static final class Builder {
		String title;
		boolean players;
		final List<Component> lines = new ArrayList<>();
		final List<String> plain = new ArrayList<>();

		TabWidget build() {
			return new TabWidget(title, List.copyOf(lines), List.copyOf(plain), players);
		}
	}

	private static void refresh(Minecraft mc) {
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) return;
		List<TabWidget> out = new ArrayList<>();
		Builder current = new Builder();
		current.title = "";
		for (PlayerInfo info : conn.getListedOnlinePlayers().stream().sorted(ORDER).toList()) {
			Component display = info.getTabListDisplayName();
			if (display == null) continue;
			String plain = TextUtil.clean(display.getString());
			if (plain.isEmpty()) continue;

			StringBuilder head = new StringBuilder();
			StringBuilder rest = new StringBuilder();
			Style[] restStyle = new Style[1];
			display.visit((style, text) -> {
				if (text.isBlank() && head.isEmpty()) return java.util.Optional.empty();
				if (rest.isEmpty() && style.isBold()) head.append(text);
				else {
					if (restStyle[0] == null) restStyle[0] = style;
					rest.append(text);
				}
				return java.util.Optional.empty();
			}, Style.EMPTY);

			String headText = TextUtil.clean(head.toString());
			if (!headText.isEmpty()) {
				if (!current.lines.isEmpty() || !current.title.isEmpty()) out.add(current.build());
				current = new Builder();
				current.title = headText.endsWith(":") ? headText.substring(0, headText.length() - 1).strip() : headText;
				current.players = PLAYERS.matcher(current.title).matches();
				String remainder = TextUtil.clean(rest.toString());
				if (current.players) {
					// "Players (20)": the server's player count belongs in the title, not in the list (and the
					// repeated header of every further column would add it again)
					if (!remainder.isEmpty() && !current.title.contains("(")) current.title = current.title + " " + remainder;
				} else if (!remainder.isEmpty()) {
					current.lines.add(Component.literal(remainder).withStyle(restStyle[0] == null ? Style.EMPTY : restStyle[0]));
					current.plain.add(remainder);
				}
			} else {
				current.lines.add(display);
				current.plain.add(plain);
			}
		}
		if (!current.lines.isEmpty() || !current.title.isEmpty()) out.add(current.build());
		out = mergePlayers(out);

		if (!sameContent(out, widgets)) {
			widgets = List.copyOf(out);
			version++;
		}
	}

	/**
	 * Hypixel repeats the {@code Players (N)} header at the top of every tab column the player list spills into, which
	 * would split it into several widgets. Folds every later player widget into the first one.
	 */
	private static List<TabWidget> mergePlayers(List<TabWidget> in) {
		int first = -1;
		for (int i = 0; i < in.size(); i++) {
			if (in.get(i).players()) {
				first = i;
				break;
			}
		}
		if (first < 0) return in;
		List<Component> lines = new ArrayList<>(in.get(first).lines());
		List<String> plain = new ArrayList<>(in.get(first).plain());
		List<TabWidget> out = new ArrayList<>(in.size());
		boolean merged = false;
		for (int i = 0; i < in.size(); i++) {
			TabWidget w = in.get(i);
			if (i == first) out.add(null); // placeholder, filled below
			else if (w.players()) {
				lines.addAll(w.lines());
				plain.addAll(w.plain());
				merged = true;
			} else out.add(w);
		}
		if (!merged) return in;
		out.set(first, new TabWidget(in.get(first).title(), List.copyOf(lines), List.copyOf(plain), true));
		return out;
	}

	private static boolean sameContent(List<TabWidget> a, List<TabWidget> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) {
			if (!a.get(i).title().equals(b.get(i).title()) || !a.get(i).plain().equals(b.get(i).plain())) return false;
		}
		return true;
	}

	/** Lower-cased key for settings lists. */
	static String key(String title) {
		return title.toLowerCase(Locale.ROOT).strip();
	}
}
