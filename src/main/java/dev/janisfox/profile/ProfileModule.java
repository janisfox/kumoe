package dev.janisfox.profile;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * Profile viewer (W10): {@code /kumoe pv [player]} (and {@code /kumoe pets [player]} for the pets tab) opens {@link ProfileScreen}, which shows skills, slayers, catacombs,
 * inventories, pets and networth of a SkyBlock profile fetched from the Hypixel API with the player's own API key.
 * {@code /kumoe export [player] [profile]} writes the same data, and everything else the API has, to a JSON file.
 */
public final class ProfileModule implements Module {
	public static final Feature VIEWER = Features.register(new Feature("profile.viewer", Category.PROFILE, "Profile viewer")
		.description("Enables /kumoe pv [player]. Needs your own Hypixel API key."));

	public static final StringSetting API_KEY = Settings.register(
		new StringSetting("profile.api_key", Category.PROFILE, "Hypixel API key", "")
			.allowEmpty().masked().maxLength(100)
			.placeholder("Paste the key from developer.hypixel.net")
			.description("Create a key at developer.hypixel.net. It is stored in your Kumoe config and only sent to api.hypixel.net."));

	public static final ActionSetting KEY_STATUS = Settings.register(
		new ActionSetting("profile.key_status", Category.PROFILE, "API key status", "Check",
			() -> Notify.chat(status())));

	public static final Feature CHAT_CLICK = Features.register(new Feature("profile.chat_click", Category.PROFILE, "Clickable names")
		.description("Adds a [PV] button after party join and Party Finder join messages that opens that player's profile.")
		.defaultEnabled(false).parent(VIEWER));

	// Examples: "Party Finder > Notch joined the dungeon group! (Archer Level 50)", "[MVP+] Notch joined the party."
	private static final Pattern JOIN_LINE = Patterns.compile("profile.ProfileModule.JOIN_LINE", "^(?:Party Finder > )?(?:\\[[^\\]]+\\] )?(\\w{1,16}) joined (?:the party\\.|the dungeon group!.*)$");

	private static String status() {
		String k = API_KEY.get();
		return k == null || k.isBlank()
			? "§cNo Hypixel API key set. §7Get one at developer.hypixel.net."
			: "§aAPI key set §7(" + k.length() + " characters). It is validated when you open a profile.";
	}

	@Override
	public void init() {
		Http.limit(ProfileApi.HYPIXEL_HOST, 60, Duration.ofMinutes(1));
		ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> overlay ? message : addButton(message));
		KumoeCommands.sub(() -> literal("pets")
			.executes(ctx -> open(null, ProfileScreen.Tab.PETS))
			.then(argument("player", StringArgumentType.word())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
				.executes(ctx -> open(StringArgumentType.getString(ctx, "player"), ProfileScreen.Tab.PETS))));
		KumoeCommands.sub(() -> literal("export")
			.executes(ctx -> export(null, null))
			.then(argument("player", StringArgumentType.word())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
				.executes(ctx -> export(StringArgumentType.getString(ctx, "player"), null))
				.then(argument("profile", StringArgumentType.word())
					.executes(ctx -> export(StringArgumentType.getString(ctx, "player"), StringArgumentType.getString(ctx, "profile"))))));
		KumoeCommands.sub(() -> literal("pv")
			.executes(ctx -> open(null))
			.then(literal("party").executes(ctx -> {
				if (!VIEWER.isEnabled()) {
					Notify.chat("§cThe profile viewer is disabled in settings.");
					return 0;
				}
				KumoeClient.openScreen(new PartyScreen());
				return Command.SINGLE_SUCCESS;
			}))
			.then(argument("player", StringArgumentType.word())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
				.executes(ctx -> open(StringArgumentType.getString(ctx, "player")))));
	}

	/** Appends a clickable [PV] to join lines. The click runs the local {@code /kumoe pv} command, nothing is sent to the server. */
	private static Component addButton(Component message) {
		if (!CHAT_CLICK.isEnabled() || !VIEWER.isEnabled()) return message;
		Matcher m = JOIN_LINE.matcher(TextUtil.strip(message.getString()));
		if (!m.matches()) return message;
		Style style = Style.EMPTY.withColor(Theme.current.accent())
			.withClickEvent(new ClickEvent.RunCommand("kumoe pv " + m.group(1)))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Open " + m.group(1) + "'s profile")));
		return Component.empty().append(message).append(Component.literal(" [PV]").withStyle(style));
	}

	/** {@code /kumoe export [player] [profile]}: writes the profile to a JSON file, see {@link ProfileExport}. */
	private static int export(String player, String profile) {
		ProfileExport.run(player, profile);
		return Command.SINGLE_SUCCESS;
	}

	private static int open(String player) {
		return open(player, ProfileScreen.Tab.OVERVIEW);
	}

	/** Opens the viewer on a tab; used by the commands and the main menu. */
	public static int open(String player, ProfileScreen.Tab tab) {
		if (!VIEWER.isEnabled()) {
			Notify.chat("§cThe profile viewer is disabled in settings.");
			return 0;
		}
		KumoeClient.openScreen(new ProfileScreen(player, tab));
		return Command.SINGLE_SUCCESS;
	}
}
