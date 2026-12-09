package dev.janisfox.compat;

import java.net.URI;

import org.lwjgl.sdl.SDLMouse;

import com.mojang.blaze3d.platform.Window;

import dev.janisfox.Kumoe;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.monster.Enderman;

/**
 * Small Minecraft API differences between the supported versions. Every version folder under {@code versions/} has
 * its own copy of this class with the same members.
 */
public final class Compat {
	private Compat() {}

	/** Entity class of Endermen (and so of Voidgloom Seraphs). */
	public static final Class<Enderman> ENDERMAN = Enderman.class;

	/** Opens the "open this link?" screen for {@code url}, returning to {@code parent} afterwards. */
	public static void confirmLink(Screen parent, String url, boolean trusted) {
		URI uri;
		try {
			uri = URI.create(url);
		} catch (IllegalArgumentException e) {
			Kumoe.LOGGER.warn("Not a valid link: {}", url);
			return;
		}
		ConfirmLinkScreen.confirmLinkNow(parent, uri, trusted);
	}

	/** Moves the mouse cursor to {@code x, y} in window coordinates (same space as {@code MouseHandler.xpos()}). */
	public static void setCursorPos(Window window, double x, double y) {
		SDLMouse.SDL_WarpMouseInWindow(window.handle(), (float) x, (float) y);
	}
}
