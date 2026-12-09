package dev.janisfox.waypoint;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.Patterns;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

/** Turns coordinates other players share in chat into temporary waypoints. */
final class ChatWaypoints {
	// Examples: "Party > [MVP+] Steve: x: 12, y: 34, z: 56"   "Guild > Steve [Member]: 12 34 56"
	//           "[301] [MVP+] Steve: Jungle Temple 12 34 56"   "Co-op > Steve: (12, 34, 56)"   "From [VIP] Steve: x: 1 y: 2 z: 3"
	private static final Pattern MESSAGE = Patterns.compile("waypoint.ChatWaypoints.MESSAGE", "^(?:(Party|Guild|Officer|Co-op) > |From )?((?:\\[[^\\]]+\\] )*)(\\w{1,16})(?: \\[[^\\]]+\\])?: (.+)$");
	private static final long DEDUPE_MS = 3000;

	private static String lastSignature = "";
	private static long lastTime;

	private ChatWaypoints() {}

	static void init() {
		ChatHooks.onChat(MESSAGE, ChatWaypoints::onMessage);
	}

	private static void onMessage(Matcher m) {
		if (!WaypointSettings.CHAT.isEnabled() || !SkyBlock.inSkyBlock()) return;
		Minecraft mc = Minecraft.getInstance();
		String sender = m.group(3);
		if (mc.player == null || sender.equalsIgnoreCase(mc.player.getGameProfile().name())) return; // own echo
		boolean prefixed = m.group(1) != null || !m.group(2).isEmpty();

		CoordParser.Result r = CoordParser.find(m.group(4), prefixed);
		if (r == null) return;

		String key = Waypoints.currentKey();
		if (key == null) return;

		String signature = sender + ":" + r.x() + "," + r.y() + "," + r.z();
		long now = System.currentTimeMillis();
		if (signature.equals(lastSignature) && now - lastTime < DEDUPE_MS) return;
		lastSignature = signature;
		lastTime = now;

		String location = SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) && WaypointSettings.CRYSTAL_HOLLOWS.isEnabled()
			? CrystalHollows.locationIn(m.group(4)) : null;
		String name = location != null ? location : sender;

		List<Waypoint> list = Waypoints.list(key);
		// A newer share replaces the sender's previous one (and a re-shared location replaces the old marker).
		list.removeIf(w -> w.name.equalsIgnoreCase(name) && (w.expiresAt != 0 || (location != null && w.lobby && !w.pinned)));

		Waypoint w = new Waypoint(name, r.x(), r.y(), r.z(), WaypointSettings.DEFAULT_COLOR.get());
		if (location != null) w.lobby = true;
		else w.expiresAt = now + WaypointSettings.EXPIRE_MINUTES.get() * 60_000L;
		list.add(w);
		Waypoints.changed();

		if (WaypointSettings.CHAT_MESSAGE.get()) Notify.chat(announcement(w, sender));
	}

	private static Component announcement(Waypoint w, String sender) {
		Component hover = Component.literal(w.x + " " + w.y + " " + w.z + " from " + sender + "\nClick to open the manager");
		Component nameText = Component.literal(w.name).withStyle(s -> s.withColor(ChatFormatting.WHITE)
			.withClickEvent(new ClickEvent.RunCommand("kumoe wp"))
			.withHoverEvent(new HoverEvent.ShowText(hover)));
		Component remove = Component.literal(" [Remove]").withStyle(s -> s.withColor(ChatFormatting.RED)
			.withClickEvent(new ClickEvent.RunCommand("kumoe wp remove " + w.name))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Remove this waypoint"))));
		return Component.literal("Added waypoint ").withStyle(ChatFormatting.GRAY).append(nameText).append(remove);
	}
}
