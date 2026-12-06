package dev.janisfox.polish;

import java.util.Map;

import dev.janisfox.config.KumoeConfig;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Notify;

/**
 * Global kill switch: turns every feature off at once and remembers which ones were on, so turning it back restores
 * exactly that state. Settings values are never touched. The snapshot is saved, so the state survives a restart.
 */
final class KillSwitch {
	private KillSwitch() {}

	static boolean active() {
		return PolishState.get().killed;
	}

	static void toggle() {
		if (active()) resume();
		else pause();
	}

	static void pause() {
		PolishState st = PolishState.get();
		if (st.killed) return;
		st.killSnapshot.clear();
		int off = 0;
		for (Feature f : Features.all()) {
			boolean on = f.isEnabled();
			st.killSnapshot.put(f.id(), on);
			if (on) {
				f.setEnabled(false);
				off++;
			}
		}
		st.killed = true;
		PolishState.save();
		KumoeConfig.save();
		Notify.chat("§7All features paused (" + off + "). Run §f/kumoe toggleall§7 to restore them.");
	}

	static void resume() {
		PolishState st = PolishState.get();
		if (!st.killed) return;
		int on = 0;
		for (Map.Entry<String, Boolean> e : st.killSnapshot.entrySet()) {
			Feature f = Features.get(e.getKey());
			if (f != null && e.getValue() && !f.isEnabled()) {
				f.setEnabled(true);
				on++;
			}
		}
		st.killSnapshot.clear();
		st.killed = false;
		PolishState.save();
		KumoeConfig.save();
		Notify.chat("§7Features restored (" + on + ").");
	}
}
