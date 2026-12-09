package dev.janisfox.compat;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.monster.EnderMan;

/**
 * Small Minecraft API differences between the supported versions. Every version folder under {@code versions/} has
 * its own copy of this class with the same members.
 */
public final class Compat {
	private Compat() {}

	/** Entity class of Endermen (and so of Voidgloom Seraphs). */
	public static final Class<EnderMan> ENDERMAN = EnderMan.class;

	/** Opens the "open this link?" screen for {@code url}, returning to {@code parent} afterwards. */
	public static void confirmLink(Screen parent, String url, boolean trusted) {
		ConfirmLinkScreen.confirmLinkNow(parent, url, trusted);
	}

	/** Moves the mouse cursor to {@code x, y} in window coordinates (same space as {@code MouseHandler.xpos()}). */
	public static void setCursorPos(Window window, double x, double y) {
		GLFW.glfwSetCursorPos(window.handle(), x, y);
	}
}
