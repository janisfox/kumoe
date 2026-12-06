package dev.janisfox.polish;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.KumoeConfig;
import dev.janisfox.config.Setting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Notify;

/**
 * Detects features and settings that were not there on the previous run. The ids seen so far are stored in
 * {@link PolishState#known}; anything new is queued in {@link PolishState#pending} until the player has looked at
 * the "What's new" screen. Optionally new features start switched off.
 */
public final class WhatsNew {
	private static boolean notified;

	private WhatsNew() {}

	/** Compares the registry with the stored ids. Call once, after every module has registered. */
	static void scan() {
		PolishState st = PolishState.get();
		boolean firstEver = st.known.isEmpty() && st.lastVersion.isEmpty();
		List<PolishState.NewEntry> found = new ArrayList<>();
		boolean turnOff = PolishModule.NEW_FEATURES_OFF.get() && !firstEver;
		boolean changed = false;

		for (Feature f : Features.all()) {
			if (!st.known.add("f:" + f.id())) continue;
			if (firstEver) continue;
			PolishState.NewEntry e = entry(f.id(), f.name(), f.category().displayName, f.description(), true);
			found.add(e);
			if (turnOff && f.isEnabled()) {
				f.setEnabled(false);
				changed = true;
			}
		}
		for (Setting<?> s : Settings.all()) {
			if (s.category() == dev.janisfox.feature.Category.KEYBINDS) continue;
			if (!st.known.add("s:" + s.id())) continue;
			if (firstEver) continue;
			// A new setting of a brand-new feature is part of that feature's entry.
			if (s.parent() != null && found.stream().anyMatch(n -> n.feature && n.id.equals(s.parent().id()))) continue;
			found.add(entry(s.id(), s.name(), s.category().displayName, s.description(), false));
		}
		String version = UpdateChecker.currentVersion();
		st.lastVersion = version;
		if (!found.isEmpty()) st.pending.addAll(found);
		PolishState.save();
		if (changed) KumoeConfig.save();
	}

	private static PolishState.NewEntry entry(String id, String name, String category, String description, boolean feature) {
		PolishState.NewEntry e = new PolishState.NewEntry();
		e.id = id;
		e.name = name;
		e.category = category;
		e.description = description == null ? "" : description;
		e.feature = feature;
		return e;
	}

	/** Names of the unseen new features and options, for the settings index. */
	public static List<String> pendingNames() {
		List<String> out = new ArrayList<>();
		for (PolishState.NewEntry e : PolishState.get().pending) out.add(e.name + (e.feature ? "" : " (option)"));
		return out;
	}

	static List<PolishState.NewEntry> pending() {
		return PolishState.get().pending;
	}

	public static void markSeen() {
		PolishState.get().pending.clear();
		PolishState.save();
	}

	/** Turns off every pending entry that is a feature. */
	public static int disablePending() {
		int n = 0;
		for (PolishState.NewEntry e : PolishState.get().pending) {
			if (!e.feature) continue;
			Feature f = Features.get(e.id);
			if (f != null && f.isEnabled()) {
				f.setEnabled(false);
				n++;
			}
		}
		if (n > 0) KumoeConfig.save();
		return n;
	}

	/** One toast per session when there is something unseen. */
	static void announce() {
		if (notified || pending().isEmpty()) return;
		notified = true;
		Notify.toast("What's new in Kumoe", pending().size() + " new options. Run /kumoe whatsnew.");
	}
}
