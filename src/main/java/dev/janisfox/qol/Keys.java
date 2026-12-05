package dev.janisfox.qol;

import dev.janisfox.Kumoe;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/** Key bindings of the QoL module, in their own "Kumoe QoL" controls category. */
final class Keys {
	static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Kumoe.id("qol"));

	private Keys() {}

	static KeyMapping register(String name, int key) {
		return KeyMappingHelper.registerKeyMapping(new KeyMapping(name, key, CATEGORY));
	}

	/** True if {@code key} is bound and is the key of the event (an unbound key never matches). */
	static boolean matches(KeyMapping key, net.minecraft.client.input.KeyEvent event) {
		return !key.isUnbound() && key.matches(event);
	}
}
