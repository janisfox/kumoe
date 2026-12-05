package dev.janisfox.skyblock;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.chat.ChatHooks;
import net.minecraft.client.Minecraft;

/**
 * The player's party, tracked from chat: members, leader, and the {@code /p list} output. Hypixel sends no packet
 * for it, so this is only as good as the chat lines it has seen: it resets when you disband, leave, get kicked, or
 * the party is disbanded for inactivity, and it is unknown after joining the game until a party line appears (run
 * {@code /p list} to refresh it).
 *
 * <p>Names are plain player names without rank and without formatting. Everything runs on the client thread.
 */
public final class Party {
	// Rank prefix, e.g. "[MVP+] Name" or "[VIP] Name"; the capture is just the name.
	private static final String NAME = "(?:\\[[^\\]]+\\] )?(\\w{1,16})";
	// Examples: "You have joined Notch's party!", "You have joined [MVP+] Notch's party!"
	private static final Pattern JOINED_OTHER = Pattern.compile("^You have joined " + NAME + "'s? party!$");
	// Example: "Notch joined the party."
	private static final Pattern MEMBER_JOINED = Pattern.compile("^" + NAME + " joined the party\\.$");
	// Example: "Notch has left the party."
	private static final Pattern MEMBER_LEFT = Pattern.compile("^" + NAME + " has left the party\\.$");
	// Example: "Notch has been removed from the party."
	private static final Pattern MEMBER_REMOVED = Pattern.compile("^" + NAME + " has been removed from the party\\.$");
	// Example: "You left the party."
	private static final Pattern YOU_LEFT = Pattern.compile("^You left the party\\.$");
	// Examples: "Notch has disbanded the party!", "The party was disbanded because all invites expired and the party was empty."
	private static final Pattern DISBANDED = Pattern.compile("^(?:" + NAME + " has disbanded the party!|The party was disbanded because .*)$");
	// Example: "You have been kicked from the party by Notch"
	private static final Pattern KICKED = Pattern.compile("^You have been kicked from the party by .*$");
	// Example: "The party was transferred to Notch by Dinnerbone"
	private static final Pattern TRANSFERRED = Pattern.compile("^The party was transferred to " + NAME + " by " + NAME + "$");
	// Example: "Notch has promoted Dinnerbone to Party Leader"
	private static final Pattern PROMOTED = Pattern.compile("^" + NAME + " has promoted " + NAME + " to Party Leader$");
	// Example: "You are not in a party right now." / "You are not currently in a party."
	private static final Pattern NOT_IN_PARTY = Pattern.compile("^You are not (?:in a party right now|currently in a party)\\.$");
	// Example: "Party Leader: [MVP+] Notch ●"
	private static final Pattern LIST_LEADER = Pattern.compile("^Party Leader: " + NAME + " .*$");
	// Examples: "Party Moderators: [VIP] A ● [MVP] B ●", "Party Members: Dinnerbone ● Grumm ●"
	private static final Pattern LIST_MEMBERS = Pattern.compile("^Party (?:Moderators|Members): (.+)$");
	// Example: "Party Members (3)"
	private static final Pattern LIST_HEADER = Pattern.compile("^Party Members \\((\\d+)\\)$");
	// Example: "Notch invited Dinnerbone to the party! They have 60 seconds to accept."
	private static final Pattern INVITED = Pattern.compile("^" + NAME + " invited " + NAME + " to the party! They have 60 seconds to accept\\.$");
	// Example: "You'll be partying with: Notch, Dinnerbone"
	private static final Pattern PARTYING_WITH = Pattern.compile("^You'll be partying with: (.+)$");
	private static final Pattern RANK = Pattern.compile("\\[[^\\]]+\\]");

	private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
	private static final Set<String> MEMBERS = new LinkedHashSet<>();
	private static String leader = "";
	private static boolean inParty;

	private Party() {}

	public static void init() {
		ChatHooks.onChat(JOINED_OTHER, m -> {
			reset();
			inParty = true;
			leader = m.group(1);
			MEMBERS.add(leader);
			addSelf();
			changed();
		});
		ChatHooks.onChat(PARTYING_WITH, m -> {
			inParty = true;
			for (String n : m.group(1).split(",\\s*")) add(n.replaceAll("\\[[^\\]]+\\] ", "").strip());
			changed();
		});
		ChatHooks.onChat(MEMBER_JOINED, m -> {
			if (!inParty) {
				inParty = true;
				leader = selfName(); // we invited them, so we lead
				addSelf();
			}
			MEMBERS.add(m.group(1));
			changed();
		});
		ChatHooks.onChat(INVITED, m -> {
			if (!inParty) {
				inParty = true;
				leader = m.group(1);
				MEMBERS.add(leader);
				addSelf();
				changed();
			}
		});
		ChatHooks.onChat(MEMBER_LEFT, m -> remove(m.group(1)));
		ChatHooks.onChat(MEMBER_REMOVED, m -> remove(m.group(1)));
		ChatHooks.onChat(YOU_LEFT, m -> clear());
		ChatHooks.onChat(KICKED, m -> clear());
		ChatHooks.onChat(DISBANDED, m -> clear());
		ChatHooks.onChat(NOT_IN_PARTY, m -> clear());
		ChatHooks.onChat(TRANSFERRED, m -> setLeader(m.group(1)));
		ChatHooks.onChat(PROMOTED, m -> setLeader(m.group(2)));
		ChatHooks.onChat(LIST_HEADER, m -> {
			// A fresh "/p list" output follows: start over, the lines below fill it again.
			MEMBERS.clear();
			leader = "";
			inParty = true;
		});
		ChatHooks.onChat(LIST_LEADER, m -> {
			leader = m.group(1);
			inParty = true;
			MEMBERS.add(leader);
			changed();
		});
		ChatHooks.onChat(LIST_MEMBERS, m -> {
			inParty = true;
			// Drop "[MVP+]" style ranks, then names are what is left between the dots and spaces.
			for (String n : RANK.matcher(m.group(1)).replaceAll(" ").split("[●\\s]+")) add(n);
			changed();
		});
	}

	// ---------------------------------------------------------------- queries

	public static boolean inParty() { return inParty; }
	/** Leader name, empty if unknown or not in a party. */
	public static String leader() { return leader; }
	/** Everyone in the party seen so far (including you), in join order. */
	public static List<String> members() { return new ArrayList<>(MEMBERS); }
	public static boolean isLeader() { return inParty && leader.equalsIgnoreCase(selfName()); }
	public static boolean contains(String player) {
		for (String m : MEMBERS) if (m.equalsIgnoreCase(player)) return true;
		return false;
	}
	public static int size() { return MEMBERS.size(); }

	/** Called on the client thread whenever the party composition or leader changes (including when it ends). */
	public static void onChange(Runnable listener) {
		LISTENERS.add(listener);
	}

	// ---------------------------------------------------------------- internals

	private static String selfName() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? "" : mc.player.getGameProfile().name();
	}

	private static void addSelf() {
		String self = selfName();
		if (!self.isEmpty()) MEMBERS.add(self);
	}

	private static void add(String name) {
		String n = name.strip();
		if (n.matches("\\w{1,16}") && !n.toLowerCase(Locale.ROOT).startsWith("party")) MEMBERS.add(n);
	}

	private static void remove(String name) {
		MEMBERS.removeIf(m -> m.equalsIgnoreCase(name));
		if (name.equalsIgnoreCase(selfName()) || MEMBERS.size() <= 1) clear();
		else changed();
	}

	private static void setLeader(String name) {
		leader = name;
		inParty = true;
		MEMBERS.add(name);
		changed();
	}

	private static void reset() {
		MEMBERS.clear();
		leader = "";
	}

	private static void clear() {
		boolean was = inParty || !MEMBERS.isEmpty();
		reset();
		inParty = false;
		if (was) changed();
	}

	private static void changed() {
		for (Runnable l : LISTENERS) {
			try {
				l.run();
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Party listener failed", e);
			}
		}
	}
}
