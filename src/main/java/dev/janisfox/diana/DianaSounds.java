package dev.janisfox.diana;

import net.minecraft.client.resources.sounds.SoundInstance;

/** Entry point of the sound mixin: decides whether a sound is one of the stray spade sounds. */
public final class DianaSounds {
	private DianaSounds() {}

	/**
	 * Real background music is played with no position (0, 0, 0). The bugged sounds are music events the server
	 * plays at a position, so only those are dropped, and only while a spade is held in the Hub.
	 */
	public static boolean shouldMute(SoundInstance sound) {
		if (!DianaModule.MUTE.isEnabled()) return false;
		String path = sound.getIdentifier().getPath();
		if (!path.startsWith("music")) return false;
		if (sound.getX() == 0 && sound.getY() == 0 && sound.getZ() == 0) return false;
		return Diana.inHub() && Diana.holdingSpade();
	}
}
