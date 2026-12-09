package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import dev.janisfox.Kumoe;
import dev.janisfox.feature.Feature;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;

/**
 * Registry of Kumoe's custom menu screens. When Hypixel opens a chest menu whose title a registered skin matches (and
 * its feature is on), {@link #tryOpen} creates the chest menu as vanilla would and shows the skin's
 * {@link CustomMenuScreen} instead of the chest screen. The menu itself, and every slot update from the server, works
 * exactly as with the vanilla screen.
 *
 * <p>"Vanilla view" in a custom screen switches to the normal chest screen until the menu is closed, so a menu change
 * Hypixel makes on the way (next page, search results) stays vanilla too.
 */
public final class CustomMenus {
	/** Creates the custom screen for an opened menu. */
	@FunctionalInterface
	public interface Factory {
		CustomMenuScreen create(ChestMenu menu, Component title);
	}

	private record Skin(Feature feature, Predicate<String> title, Factory factory) {}

	private static final List<Skin> SKINS = new ArrayList<>();
	/** The player picked the vanilla view; cleared when a menu opens with no menu open before it. */
	private static boolean vanilla;

	private CustomMenus() {}

	/** Registers a custom screen for menus whose title (formatting removed) {@code title} accepts. */
	public static void register(Feature feature, Predicate<String> title, Factory factory) {
		SKINS.add(new Skin(feature, title, factory));
	}

	/** Called by the menu mixin when the server opens a menu. Client thread. @return true if a custom screen opened */
	public static boolean tryOpen(MenuType<?> type, int containerId, Component title) {
		Minecraft mc = Minecraft.getInstance();
		Screen current = mc.gui.screen();
		boolean fromMenu = current instanceof AbstractContainerScreen<?> || current instanceof CustomMenuScreen
			|| current instanceof AbstractSignEditScreen;
		if (!fromMenu) vanilla = false;
		if (vanilla || mc.player == null || !SkyBlock.inSkyBlock() || rows(type) == 0) return false;
		Skin skin = find(TextUtil.strip(title.getString()));
		if (skin == null) return false;
		try {
			@SuppressWarnings("unchecked")
			ChestMenu menu = ((MenuType<ChestMenu>) type).create(containerId, mc.player.getInventory());
			CustomMenuScreen screen = skin.factory.create(menu, title);
			mc.player.containerMenu = menu;
			mc.gui.setScreen(screen);
			return true;
		} catch (RuntimeException e) {
			Kumoe.LOGGER.error("Custom menu for '{}' failed, using the vanilla screen", title.getString(), e);
			return false;
		}
	}

	/** Whether a custom screen exists (and is on) for a menu with this title. */
	public static boolean hasSkin(String plainTitle) {
		return find(plainTitle) != null;
	}

	/** Whether the player switched to the vanilla view of the current menu. */
	public static boolean vanillaChosen() {
		return vanilla;
	}

	static void chooseVanilla() {
		vanilla = true;
	}

	/** Switches an open vanilla chest screen back to its custom screen. @return true if it did */
	public static boolean reopenCustom(AbstractContainerScreen<?> screen) {
		if (!(screen.getMenu() instanceof ChestMenu chest)) return false;
		Skin skin = find(TextUtil.strip(screen.getTitle().getString()));
		if (skin == null) return false;
		vanilla = false;
		Minecraft.getInstance().gui.setScreen(skin.factory.create(chest, screen.getTitle()));
		return true;
	}

	private static Skin find(String plainTitle) {
		for (Skin skin : SKINS) {
			if (skin.feature.isEnabled() && skin.title.test(plainTitle)) return skin;
		}
		return null;
	}

	private static int rows(MenuType<?> type) {
		if (type == MenuType.GENERIC_9x1) return 1;
		if (type == MenuType.GENERIC_9x2) return 2;
		if (type == MenuType.GENERIC_9x3) return 3;
		if (type == MenuType.GENERIC_9x4) return 4;
		if (type == MenuType.GENERIC_9x5) return 5;
		if (type == MenuType.GENERIC_9x6) return 6;
		return 0;
	}
}
