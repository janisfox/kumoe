package dev.janisfox.renderqol;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Client-side display names for players, plus optional hiding of other players' nametags. */
public final class Nametags {
	/** Lower-case player name to shown name, rebuilt when the setting's list changes. */
	private static final Map<String, String> ALIASES = new HashMap<>();
	/** Original nametag text to the replaced component; cleared when it grows. */
	private static final Map<String, Component> CACHE = new HashMap<>();
	private static List<String> source;
	private static boolean enabled, hideOthers;

	private Nametags() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			enabled = RenderModule.NAMETAGS.isEnabled();
			hideOthers = enabled && RenderModule.HIDE_NAMETAGS.enabled();
			if (!enabled) return;
			List<String> list = RenderModule.ALIASES.get();
			if (list == source) return;
			source = list;
			ALIASES.clear();
			CACHE.clear();
			for (String entry : list) {
				int eq = entry.indexOf('=');
				if (eq <= 0 || eq == entry.length() - 1) continue;
				ALIASES.put(entry.substring(0, eq).trim().toLowerCase(Locale.ROOT), entry.substring(eq + 1).trim().replace('&', '§'));
			}
		});
	}

	/** Result for the nametag of {@code e}: {@code original} unchanged, a replaced component, or null to hide it. */
	public static Component apply(Entity e, Component original) {
		if (!enabled || original == null || !(e instanceof Player p)) return original;
		Minecraft mc = Minecraft.getInstance();
		if (p == mc.player) return original;
		if (hideOthers && RenderHide.isRealPlayer(mc, p)) return null;
		if (ALIASES.isEmpty()) return original;
		String alias = ALIASES.get(p.getGameProfile().name().toLowerCase(Locale.ROOT));
		if (alias == null) return original;
		String text = original.getString();
		Component cached = CACHE.get(text);
		if (cached != null) return cached;
		if (CACHE.size() > 256) CACHE.clear();
		String name = p.getGameProfile().name();
		int i = text.indexOf(name);
		Component result = i < 0 ? original
			: Component.literal(text.substring(0, i) + alias + text.substring(i + name.length())).withStyle(original.getStyle());
		CACHE.put(text, result);
		return result;
	}
}
