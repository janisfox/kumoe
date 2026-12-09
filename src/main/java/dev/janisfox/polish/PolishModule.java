package dev.janisfox.polish;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.io.IOException;
import java.nio.file.Path;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.ColorSetting;
import dev.janisfox.config.ConfigMigration;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.module.Module;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Safe;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * Polish (W11): theme presets and accent, config migration / backup / import / export, update checker, "what's new",
 * global pause, first-run setup, localization helper and Discord Rich Presence.
 *
 * <p>Commands: {@code /kumoe whatsnew | setup | packs | toggleall | backup | export [file] | import [file <name>]}.
 */
public final class PolishModule implements Module {
	// ---------------------------------------------------------------- theme

	public static final EnumSetting<ThemeManager.Preset> THEME_PRESET = Settings.register(
        new EnumSetting<>("polish.theme_preset", Category.GENERAL, "Accent preset", ThemeManager.Preset.class, ThemeManager.Preset.FOLLOW)
            .description("Nyxyl neutrals with another single accent color. \"Follow\" uses the Theme setting above."));

	public static final BoolSetting CUSTOM_ACCENT = Settings.register(
        new BoolSetting("polish.custom_accent", Category.GENERAL, "Custom accent color", false)
            .description("Replace the accent color of the current theme with the color below."));

    	public static final ColorSetting ACCENT = Settings.register(
        new ColorSetting("polish.accent", Category.GENERAL, "Accent color", Theme.NYXYL.accent())
            .description("Used while \"Custom accent color\" is on."));

	public static final IntSetting BACKGROUND_OPACITY = Settings.register(
		new IntSetting("polish.background_opacity", Category.GENERAL, "HUD background opacity", 100, 0, 100)
			.format(v -> v + "%")
			.description("Opacity of the backgrounds of every HUD overlay: widgets, scoreboard, tab list. Menus are not affected."));

	public static final IntSetting STROKE_OPACITY = Settings.register(
		new IntSetting("polish.stroke_opacity", Category.GENERAL, "HUD border opacity", 100, 0, 100)
			.format(v -> v + "%")
			.description("Opacity of the outlines and dividers of every HUD overlay. Menus are not affected."));

	// ---------------------------------------------------------------- updates / what's new

	public static final Feature UPDATE_CHECK = Features.register(
		new Feature("polish.update_check", Category.GENERAL, "Check for updates")
			.description("Once per session, ask Modrinth whether a newer Kumoe release exists and say so in chat."));

	public static final BoolSetting NEW_FEATURES_OFF = Settings.register(
		new BoolSetting("polish.new_features_off", Category.GENERAL, "Start new features off", false)
			.description("Features added by a mod update start switched off. They are listed under /kumoe whatsnew."));

	// ---------------------------------------------------------------- discord

	public static final Feature DISCORD = Features.register(
		new Feature("polish.discord_rpc", Category.GENERAL, "Discord Rich Presence")
			.description("Show \"Playing Hypixel SkyBlock\" and your island on Discord. Talks to the Discord app on this computer only.")
			.defaultEnabled(false));

	/** Kumoe's own Discord application. */
	public static final String DEFAULT_DISCORD_CLIENT_ID = "1579500746645311588";

	public static final StringSetting DISCORD_CLIENT_ID = Settings.register(
		new StringSetting("polish.discord_client_id", Category.GENERAL, "Discord application ID", DEFAULT_DISCORD_CLIENT_ID)
			.description("Application ID of a Discord developer application (its name and images are what Discord shows). Defaults to Kumoe's own; empty turns the presence off.")
			.allowEmpty()
			.maxLength(40)
			.parent(DISCORD));

	public static final BoolSetting DISCORD_SHOW_LOCATION = Settings.register(
		new BoolSetting("polish.discord_location", Category.GENERAL, "Show island and area", true)
			.description("Include your island and area in the presence.")
			.parent(DISCORD));

	// ---------------------------------------------------------------- actions / keys

	public static final KeybindSetting TOGGLE_ALL = Settings.register(
		new KeybindSetting("toggle_all", "Pause / resume all features", InputConstants.UNKNOWN.getValue())
			.description("Switches every Kumoe feature off and back on. Your settings are not touched."));

	static {
		TOGGLE_ALL.onPress(KillSwitch::toggle);
		Settings.register(new ActionSetting("polish.toggle_all", Category.GENERAL, "Pause all features", "Pause / resume",
			KillSwitch::toggle).description("Switch every feature off and back on; settings stay as they are."));
		Settings.register(new ActionSetting("polish.backup", Category.GENERAL, "Back up config", "Back up",
			PolishModule::backup).description("Copy the config to config/kumoe/backups/."));
		Settings.register(new ActionSetting("polish.export", Category.GENERAL, "Export config", "Copy to clipboard",
			PolishModule::exportClipboard).description("Copy your settings to the clipboard. /kumoe config export file writes a file instead."));
		Settings.register(new ActionSetting("polish.import", Category.GENERAL, "Import config", "Paste from clipboard",
			PolishModule::importClipboard).description("Replace your settings with the ones on the clipboard (or /kumoe config import file <name>). A backup is made first."));
		Settings.register(new ActionSetting("polish.reset_defaults", Category.GENERAL, "Reset to default settings", "Reset all",
			PolishModule::resetDefaults).confirm()
			.description("Put every setting and feature back to its default. The config is backed up first; HUD layout and tracked data are kept."));
		Settings.register(new ActionSetting("polish.whatsnew", Category.GENERAL, "What's new", "Open",
			() -> KumoeClient.openScreen(new WhatsNewScreen(null))).description("Features and options added since you last looked."));
		Settings.register(new ActionSetting("polish.texture_packs", Category.GENERAL, "Texture packs", "Browse",
			TexturePackScreen::open).description("Download popular SkyBlock texture packs like FurfSky Reborn and switch them on."));
		Settings.register(new ActionSetting("polish.setup", Category.GENERAL, "Setup screen", "Open",
			() -> KumoeClient.openScreen(new FirstRunScreen(null))).description("Pick a theme and a feature preset."));
	}

	private static int firstRunDelay;
	private static boolean updateStarted;

	@Override
	public void init() {
		ThemeManager.apply();
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			KillSwitch.restore();
			WhatsNew.scan();
		});
		Safe.endTick(PolishModule::tick);
		KumoeCommands.sub(() -> literal("whatsnew").executes(open(() -> new WhatsNewScreen(null))));
		KumoeCommands.sub(() -> literal("setup").executes(open(() -> new FirstRunScreen(null))));
		KumoeCommands.sub(() -> literal("packs").executes(open(() -> new TexturePackScreen(null))));
		KumoeCommands.sub(() -> literal("toggleall").executes(ctx -> {
			KillSwitch.toggle();
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> literal("backup").executes(ctx -> {
			backup();
			return Command.SINGLE_SUCCESS;
		}));
		// Settings export / import live under /kumoe config; bare /kumoe export is the profile export (ProfileModule).
		// "/kumoe export file" and "/kumoe import ..." keep working for people who learned them before.
		KumoeCommands.sub(() -> literal("config")
			.then(literal("export")
				.executes(ctx -> {
					exportClipboard();
					return Command.SINGLE_SUCCESS;
				})
				.then(literal("file").executes(ctx -> {
					exportFile();
					return Command.SINGLE_SUCCESS;
				})))
			.then(importCommand()));
		KumoeCommands.sub(() -> literal("export").then(literal("file").executes(ctx -> {
			exportFile();
			return Command.SINGLE_SUCCESS;
		})));
		KumoeCommands.sub(PolishModule::importCommand);
	}

	/** {@code import} (from the clipboard) and {@code import file <name>}. */
	private static LiteralArgumentBuilder<FabricClientCommandSource> importCommand() {
		return literal("import")
			.executes(ctx -> {
				importClipboard();
				return Command.SINGLE_SUCCESS;
			})
			.then(literal("file").then(argument("name", StringArgumentType.string())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(ConfigIo.exportFiles(), b))
				.executes(ctx -> {
					importFile(StringArgumentType.getString(ctx, "name"));
					return Command.SINGLE_SUCCESS;
				})));
	}

	private static com.mojang.brigadier.Command<net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource> open(
		java.util.function.Supplier<net.minecraft.client.gui.screens.Screen> screen) {
		return ctx -> {
			KumoeClient.openScreen(screen.get());
			return Command.SINGLE_SUCCESS;
		};
	}

	private static void tick(Minecraft mc) {
		ThemeManager.tick();
		DiscordRpc.tick(mc);
		if (mc.player == null) {
			firstRunDelay = 0;
			return;
		}
		if (UPDATE_CHECK.isEnabled()) {
			if (!updateStarted) {
				updateStarted = true;
				UpdateChecker.start();
			}
			UpdateChecker.tick(mc);
		}
		WhatsNew.announce();
		if (FirstRun.shouldOpen(mc) && ++firstRunDelay > 100) {
			firstRunDelay = 0;
			mc.gui.setScreen(new FirstRunScreen(null));
		}
	}

	// ---------------------------------------------------------------- config actions

	private static void backup() {
		Path file = ConfigIo.backupNow();
		Notify.chat(file == null ? "§cCould not back up the config." : "§7Config backed up to §f" + file.getFileName());
	}

	private static void resetDefaults() {
		Path file = ConfigIo.resetToDefaults();
		Notify.chat("§7Settings reset to defaults." + (file == null ? "" : " Backup: §f" + file.getFileName()));
		// reopen the current screen next tick so its widgets show the default values
		if (Minecraft.getInstance().gui.screen() instanceof dev.janisfox.ui.UIScreen screen) KumoeClient.openScreen(screen);
	}

	private static void exportClipboard() {
		ConfigIo.exportToClipboard();
		Notify.chat("§7Config copied to the clipboard.");
	}

	private static void exportFile() {
		try {
			Path file = ConfigIo.exportToFile();
			Notify.chat("§7Config exported to §fconfig/kumoe/exports/" + file.getFileName());
		} catch (IOException e) {
			Notify.chat("§cExport failed: " + e.getMessage());
		}
	}

	private static void importClipboard() {
		try {
			int n = ConfigIo.importFromClipboard();
			Notify.chat("§7Imported " + n + " values. The old config was backed up first.");
		} catch (RuntimeException e) {
			Notify.chat("§c" + e.getMessage());
		}
	}

	private static void importFile(String name) {
		try {
			int n = ConfigIo.importFromFile(name);
			Notify.chat("§7Imported " + n + " values from " + name + ". The old config was backed up first.");
		} catch (IOException | RuntimeException e) {
			Notify.chat("§cImport failed: " + (e instanceof IOException ? "cannot read " + name : e.getMessage()));
		}
	}
}
