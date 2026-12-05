package dev.janisfox.qol;

import java.util.Locale;

import dev.janisfox.input.KeybindSetting;
import dev.janisfox.config.Settings;
import net.minecraft.client.KeyMapping;

/**
 * Key bindings of the QoL module. They are {@link KeybindSetting}s now, so they appear on the "Keybinds" settings page
 * and are rebindable there; this class keeps the old {@code register} / {@code matches} entry points.
 */
final class Keys {
	private static final String PREFIX = "key.kumoe.";

	private Keys() {}

	/** Registers {@code name} (a translation key such as {@code key.kumoe.wiki}) as a Kumoe keybind. */
	static KeyMapping register(String name, int key) {
		String id = name.startsWith(PREFIX) ? name.substring(PREFIX.length()) : name;
		String label = id.replace('_', ' ');
		label = label.substring(0, 1).toUpperCase(Locale.ROOT) + label.substring(1);
		return Settings.register(new KeybindSetting(id, label, key)).mapping();
	}

	/** True if {@code key} is bound and is the key of the event (an unbound key never matches). */
	static boolean matches(KeyMapping key, net.minecraft.client.input.KeyEvent event) {
		return !key.isUnbound() && key.matches(event);
	}
}
