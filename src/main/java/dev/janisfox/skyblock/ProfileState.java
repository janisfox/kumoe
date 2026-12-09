package dev.janisfox.skyblock;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.Kumoe;
import dev.janisfox.chat.ChatHooks;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;

/**
 * The SkyBlock profile the player is on: name, type, co-op members, and purse / bits / motes from the sidebar.
 * Reads the tab list ({@code Profile: Apple}) and the chat line {@code You are playing on profile: Apple}; when the
 * profile changes, per-profile {@link DataStore}s ({@link DataStore#ofProfile}) switch to the new profile's files and
 * {@link #onProfileChange} listeners run. The last known profile is kept after leaving SkyBlock.
 *
 * <p>All getters are cheap and safe to call every frame from the client thread.
 */
public final class ProfileState {
	/** Type of the profile, shown by an icon next to the name. */
	public enum Type {
		NORMAL(""), IRONMAN("♲"), STRANDED("☀"), BINGO("Ⓑ");

		/** Icon used in the tab list and next to names in chat; empty for a normal profile. */
		public final String icon;

		Type(String icon) {
			this.icon = icon;
		}

		static Type fromIcon(String s) {
			for (Type t : values()) if (!t.icon.isEmpty() && s.contains(t.icon)) return t;
			return NORMAL;
		}

		public String displayName() {
			return name().charAt(0) + name().substring(1).toLowerCase(Locale.ROOT);
		}
	}

	private static final int CHECK_TICKS = 10;
	// Example (tab list): "Profile: Apple" or "Profile: Apple ♲" (type icon after the name)
	private static final Pattern TAB_PROFILE = Patterns.compile("skyblock.ProfileState.TAB_PROFILE", "^Profile: ([A-Za-z]+)(?:\\s*(\\S+))?$");
	// Example (chat): "You are playing on profile: Apple" or "You are playing on profile: Apple (Co-op)"
	private static final Pattern CHAT_PROFILE = Patterns.compile("skyblock.ProfileState.CHAT_PROFILE", "^You are playing on profile: ([A-Za-z]+)(?: \\(Co-op\\))?$");
	// Example (chat): "Your profile was changed to: Apple"
	private static final Pattern CHAT_CHANGED = Patterns.compile("skyblock.ProfileState.CHAT_CHANGED", "^Your profile was changed to: ([A-Za-z]+)$");
	// Example (sidebar): "Purse: 1,234,567", "Purse: 1,234,567 (+10)" or "Piggy: 1,234" (purse is a piggy bank in some states)
	private static final Pattern PURSE = Patterns.compile("skyblock.ProfileState.PURSE", "^(?:Purse|Piggy): ([\\d,.]+)(?: \\(\\+?[\\d,.]+\\))?$");
	// Example (sidebar): "Bits: 12,345" or "Bits: 12,345 (+250)"
	private static final Pattern BITS = Patterns.compile("skyblock.ProfileState.BITS", "^Bits: ([\\d,.]+)(?: \\(\\+?[\\d,.]+\\))?$");
	// Example (sidebar, The Rift): "Motes: 5,000"
	private static final Pattern MOTES = Patterns.compile("skyblock.ProfileState.MOTES", "^Motes: ([\\d,.]+)(?: \\(\\+?[\\d,.]+\\))?$");

	private static final List<Consumer<String>> LISTENERS = new CopyOnWriteArrayList<>();

	private static String name = "";
	private static Type type = Type.NORMAL;
	private static volatile Set<String> coop = Set.of();
	private static double purse = -1, bits = -1, motes = -1;
	private static int ticks;

	private ProfileState() {}

	public static void init() {
		ChatHooks.onChat(CHAT_PROFILE, m -> setName(m.group(1)));
		ChatHooks.onChat(CHAT_CHANGED, m -> setName(m.group(1)));
		Safe.endTick(mc -> {
			if (++ticks < CHECK_TICKS) return;
			ticks = 0;
			try {
				update();
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Profile state update failed", e);
			}
		});
	}

	// ---------------------------------------------------------------- queries

	/** Profile name (a fruit, e.g. {@code Apple}), empty while unknown. */
	public static String name() { return name; }
	public static boolean known() { return !name.isEmpty(); }
	public static Type type() { return type; }
	public static boolean isIronman() { return type == Type.IRONMAN; }
	public static boolean isStranded() { return type == Type.STRANDED; }
	public static boolean isBingo() { return type == Type.BINGO; }
	/** Co-op members (player names), empty if unknown or not a co-op. See {@link #setCoopMembers}. */
	public static Set<String> coopMembers() { return coop; }
	/** Purse (or piggy bank) coins from the sidebar, or -1 when it is not shown. */
	public static double purse() { return purse; }
	/** Bits from the sidebar, or -1 when not shown. */
	public static double bits() { return bits; }
	/** Motes from the sidebar (The Rift), or -1 when not shown. */
	public static double motes() { return motes; }

	/** Called on the client thread when the profile name changes; the argument is the new name. */
	public static void onProfileChange(Consumer<String> listener) {
		LISTENERS.add(listener);
	}

	/** Lets other features (e.g. the profile viewer, from API data) set the co-op members of the current profile. */
	public static void setCoopMembers(Collection<String> members) {
		coop = Set.copyOf(members);
	}

	// ---------------------------------------------------------------- update

	private static void update() {
		if (!SkyBlock.inSkyBlock()) {
			purse = bits = motes = -1;
			return;
		}
		for (String line : SkyBlock.tabLines()) {
			Matcher m = TAB_PROFILE.matcher(line);
			if (!m.matches()) continue;
			setName(m.group(1));
			type = m.group(2) == null ? Type.NORMAL : Type.fromIcon(m.group(2));
			break;
		}
		double p = -1, b = -1, mo = -1;
		for (String line : SkyBlock.scoreboardLines()) {
			String s = TextUtil.clean(line);
			Matcher m;
			if ((m = PURSE.matcher(s)).matches()) p = TextUtil.parseNumber(m.group(1));
			else if ((m = BITS.matcher(s)).matches()) b = TextUtil.parseNumber(m.group(1));
			else if ((m = MOTES.matcher(s)).matches()) mo = TextUtil.parseNumber(m.group(1));
		}
		purse = Double.isNaN(p) ? -1 : p;
		bits = Double.isNaN(b) ? -1 : b;
		motes = Double.isNaN(mo) ? -1 : mo;
	}

	private static void setName(String newName) {
		if (newName.equals(name)) return;
		name = newName;
		type = Type.NORMAL;
		coop = Set.of();
		Minecraft mc = Minecraft.getInstance();
		String uuid = mc.player == null ? null : mc.player.getUUID().toString();
		DataStore.setProfile(uuid == null ? null : uuid + "/" + newName.toLowerCase(Locale.ROOT));
		CoopLookup.refresh(newName);
		for (Consumer<String> l : LISTENERS) {
			try {
				l.accept(newName);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Profile change listener failed", e);
			}
		}
	}
}
