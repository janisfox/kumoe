package dev.janisfox.chatplus;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.Party;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;

/**
 * Party chat commands for party leaders: a member writes {@code !warp}, {@code !ptme} or {@code !allinvite} in party
 * chat and, if you lead the party, Kumoe runs the matching {@code /p} command for you. Nothing here is triggered by a
 * key press, so it is opt-in twice: the feature is off by default and "Run the commands" must be switched on too. All
 * sends go through {@link CommandSender#sendOptIn}, at most one per second.
 */
public final class PartyCommands {
	// Example: "Party > [MVP+] Steve: !warp"  /  "Party > Steve: !ptme"
	private static final Pattern PARTY_CHAT = Patterns.compile("chatplus.PartyCommands.PARTY_CHAT", "^Party > (?:\\[[^\\]]+\\] )?(\\w{1,16}): !(\\w+)(?: (\\w{1,16}))?$");

	public static final Feature FEATURE = Features.register(new Feature("chat.party_commands", Category.CHAT, "Party chat commands")
		.description("Lets party members use !warp, !ptme and !allinvite in party chat while you lead the party. Off by default; the commands only run while \"Run the commands\" is on as well.")
		.defaultEnabled(false));
	public static final BoolSetting RUN = Settings.register(new BoolSetting("chat.party_commands.run", Category.CHAT, "Run the commands", false)
		.description("Allow Kumoe to send the matching /p command without you pressing a key. Off by default.")
		.parent(FEATURE));
	public static final BoolSetting WARP = Settings.register(new BoolSetting("chat.party_commands.warp", Category.CHAT, "!warp", true)
		.description("!warp runs /p warp.").parent(FEATURE));
	public static final BoolSetting PTME = Settings.register(new BoolSetting("chat.party_commands.ptme", Category.CHAT, "!ptme", true)
		.description("!ptme transfers the party to the sender.").parent(FEATURE));
	public static final BoolSetting ALLINVITE = Settings.register(new BoolSetting("chat.party_commands.allinvite", Category.CHAT, "!allinvite", true)
		.description("!allinvite runs /p settings allinvite.").parent(FEATURE));

	private PartyCommands() {}

	static void init() {
		ChatHooks.onChat(PARTY_CHAT, PartyCommands::onMessage);
	}

	private static void onMessage(Matcher m) {
		if (!FEATURE.isEnabled() || !Party.isLeader()) return;
		String sender = m.group(1);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && sender.equalsIgnoreCase(mc.player.getName().getString())) return;
		if (!Party.contains(sender)) return;
		switch (m.group(2).toLowerCase(Locale.ROOT)) {
			case "warp" -> {
				if (WARP.get()) CommandSender.sendOptIn("/p warp", RUN);
			}
			case "ptme", "transfer" -> {
				if (PTME.get()) CommandSender.sendOptIn("/p transfer " + sender, RUN);
			}
			case "allinvite", "allinv" -> {
				if (ALLINVITE.get()) CommandSender.sendOptIn("/p settings allinvite", RUN);
			}
			default -> {}
		}
	}
}
