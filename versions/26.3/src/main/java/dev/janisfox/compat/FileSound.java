package dev.janisfox.compat;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * A sound from a file, played on the UI channel: its {@link Sound} is made up instead of looked up in the sounds
 * registry. {@code id} is the sound's path as registered with the sound buffer library.
 */
public final class FileSound extends AbstractSoundInstance {
	public FileSound(Identifier id, float volume, float pitch) {
		super(id, SoundSource.MASTER, SoundInstance.createUnseededRandom());
		this.volume = volume;
		this.pitch = pitch;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
	}

	@Override
	public WeighedSoundEvents getOrResolve(SoundManager manager) {
		this.sound = new Sound(identifier, ConstantFloat.of(1f), ConstantFloat.of(1f), 1, Sound.Type.FILE, false, false, 16);
		this.soundEvent = new WeighedSoundEvents(identifier, null);
		return soundEvent;
	}
}
