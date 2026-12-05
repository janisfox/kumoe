package dev.janisfox;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig;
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
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.Screen;

public class KumoeClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Kumoe.id("main"));
	private static KeyMapping openMenu;
	private static Screen pendingScreen;

	@Override
	public void onInitializeClient() {
		KumoeConfig.load();
		Features.init();
		CoreSettings.init();
		SkyBlock.init();
		ChatHooks.init();
		HudManager.init();
		Prices.init();
		PriceTooltip.init();
		DataStore.init();
		Notify.init();
		ContainerHooks.init();
		Modules.init();
		KumoeCommands.register();

		openMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.kumoe.menu", GLFW.GLFW_KEY_RIGHT_SHIFT, CATEGORY));

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (pendingScreen != null) {
				mc.gui.setScreen(pendingScreen);
				pendingScreen = null;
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
