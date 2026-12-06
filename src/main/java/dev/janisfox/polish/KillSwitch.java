package dev.janisfox.polish;

import dev.janisfox.feature.Feature;
import dev.janisfox.ui.Notify;

/**
 * Global kill switch: pauses every feature at once through {@link Feature#setPaused}. Feature and settings values are
 * never touched, so resuming restores exactly the previous state. The flag is saved, so it survives a restart.
 */
final class KillSwitch {
	private KillSwitch() {}

	static boolean active() {
		return PolishState.get().killed;
	}

	/** Re-applies the saved state at startup. */
	static void restore() {
		Feature.setPaused(PolishState.get().killed);
	}

	static void toggle() {
		if (active()) resume();
		else pause();
	}

	static void pause() {
		PolishState st = PolishState.get();
		if (st.killed) return;
		st.killed = true;
		Feature.setPaused(true);
		PolishState.save();
		Notify.chat("§7All features paused. Run §f/kumoe toggleall§7 to resume them.");
	}

	static void resume() {
		PolishState st = PolishState.get();
		if (!st.killed) return;
		st.killed = false;
		st.killSnapshot.clear();
		Feature.setPaused(false);
		PolishState.save();
		Notify.chat("§7Features resumed.");
	}
}
