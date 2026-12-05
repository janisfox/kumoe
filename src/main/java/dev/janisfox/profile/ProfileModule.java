package dev.janisfox.profile;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.time.Duration;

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
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * Profile viewer (W10): {@code /kumoe pv [player]} opens {@link ProfileScreen}, which shows skills, slayers, catacombs,
 * inventories, pets and networth of a SkyBlock profile fetched from the Hypixel API with the player's own API key.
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

	private static String status() {
		String k = API_KEY.get();
		return k == null || k.isBlank()
			? "§cNo Hypixel API key set. §7Get one at developer.hypixel.net."
			: "§aAPI key set §7(" + k.length() + " characters). It is validated when you open a profile.";
	}

	@Override
	public void init() {
		Http.limit(ProfileApi.HYPIXEL_HOST, 60, Duration.ofMinutes(1));
		KumoeCommands.sub(() -> literal("pv")
			.executes(ctx -> open(null))
			.then(argument("player", StringArgumentType.word())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), b))
				.executes(ctx -> open(StringArgumentType.getString(ctx, "player")))));
	}

	private static int open(String player) {
		if (!VIEWER.isEnabled()) {
			Notify.chat("§cThe profile viewer is disabled in settings.");
			return 0;
		}
		KumoeClient.openScreen(new ProfileScreen(player));
		return Command.SINGLE_SUCCESS;
	}
}
