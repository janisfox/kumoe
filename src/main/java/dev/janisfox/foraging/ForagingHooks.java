package dev.janisfox.foraging;

/** Flags read by the foraging sound mixin. Plain volatile field because sounds start on other threads. */
public final class ForagingHooks {
	private static volatile boolean mutePhantoms;

	private ForagingHooks() {}

	public static boolean mutePhantoms() {
		return mutePhantoms;
	}

	static void setMutePhantoms(boolean mute) {
		mutePhantoms = mute;
	}
}
