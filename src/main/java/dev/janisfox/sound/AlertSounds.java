package dev.janisfox.sound;

import java.util.Locale;

import dev.janisfox.Kumoe;
import dev.janisfox.compat.FileSound;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Plays an alert sound given as text: a vanilla sound id ({@code minecraft:block.note_block.pling}, the namespace may
 * be left out) or the name of an {@code .ogg} file in {@code config/kumoe/sounds/}. The sound plays on the UI channel,
 * not at a position in the world. Normally used through {@code SoundSetting}.
 */
public final class AlertSounds {
	private AlertSounds() {}

	/** @return false if the sound could not be found (the reason is logged at debug level). */
	public static boolean play(String spec, float volume, float pitch) {
		if (spec == null || spec.isBlank()) return false;
		Minecraft mc = Minecraft.getInstance();
		String s = spec.strip();
		if (s.toLowerCase(Locale.ROOT).endsWith(".ogg")) {
			Identifier id = CustomSounds.idFor(s);
			if (id == null) {
				Kumoe.LOGGER.debug("Sound file not found: {}", s);
				return false;
			}
			mc.getSoundManager().play(new FileSound(id, volume, pitch));
			return true;
		}
		Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
		if (id == null) return false;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(id), pitch, volume));
		return true;
	}
}
