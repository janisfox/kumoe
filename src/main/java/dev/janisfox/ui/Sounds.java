package dev.janisfox.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** UI sound effects. Set {@link #enabled} to false to mute all widgets. */
public final class Sounds {
	public static boolean enabled = true;

	private Sounds() {}

	public static void click() {
		play(1.0f);
	}

	public static void play(float pitch) {
		if (enabled) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
	}
}
