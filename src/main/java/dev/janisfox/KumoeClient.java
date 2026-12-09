package dev.janisfox;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.config.Settings;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.entity.MobDetector;
import dev.janisfox.render.Glow;
import dev.janisfox.repo.Repo;
import dev.janisfox.skyblock.ProfileState;
import dev.janisfox.skyblock.Party;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.feature.Features;
import dev.janisfox.price.PriceTooltip;
import dev.janisfox.price.Prices;
import dev.janisfox.module.Modules;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.screen.MenuScreen;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Safe;
import dev.janisfox.util.SafeFiles;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

public class KumoeClient implements ClientModInitializer {
	private static KeyMapping openMenu;
	private static Screen pendingScreen;

	@Override
	public void onInitializeClient() {
		KumoeConfig.load();
		Features.init();
		CoreSettings.init();
		SkyBlock.init();
		dev.janisfox.skyblock.HypixelModApi.init();
		ChatHooks.init();
		HudManager.init();
		Prices.init();
		dev.janisfox.repo.RemoteData.init();
		dev.janisfox.repo.PatternUpdates.init();
		Repo.init();
		ProfileState.init();
		Party.init();
		Glow.init();
		MobDetector.init();
		StorageCache.init();
		PriceTooltip.init();
		DataStore.init();
		Notify.init();
		dev.janisfox.ui.OfflineBanner.init();
		ContainerHooks.init();
		Modules.init();
		KumoeCommands.register();

		openMenu = Settings.register(new KeybindSetting("menu", "Open the Kumoe menu", InputConstants.KEY_RSHIFT)).mapping();

		Safe.endTick(mc -> {
			if (pendingScreen != null) {
				mc.gui.setScreen(pendingScreen);
				pendingScreen = null;
			}
			if (mc.player != null) {
				for (SafeFiles.Kept kept : SafeFiles.drainUnreported()) {
					Notify.chat("§cCould not read §f" + kept.name() + "§c, so its defaults are used. The old file was kept as §f"
						+ kept.keptAs() + "§c next to it in config/kumoe.");
				}
			}
			while (openMenu.consumeClick()) {
				if (mc.gui.screen() == null) mc.gui.setScreen(new MenuScreen(null));
			}
		});
	}

	/**
	 * Opens {@code screen} on the next client tick. Needed when called from a chat command,
	 * because the chat screen closes itself right after the command runs.
	 */
	public static void openScreen(Screen screen) {
		pendingScreen = screen;
	}

}
