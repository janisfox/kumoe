package dev.janisfox.polish;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.Named;
import dev.janisfox.ui.Theme;

/**
 * Combines the base theme (General, Theme), the optional preset from Polish, the optional custom accent and the
 * HUD background / border opacity into
 * {@link Theme#current} (menus) and {@link Theme#hud} (HUD overlays).
 */
final class ThemeManager {
	enum Preset implements Named {
		FOLLOW("Follow General theme", null),
		MIDNIGHT("Midnight", Theme.MIDNIGHT),
		EMBER("Ember", Theme.EMBER),
		MOSS("Moss", Theme.MOSS),
		ORCHID("Orchid", Theme.ORCHID);

		final String label;
		final Theme theme;

		Preset(String label, Theme theme) {
			this.label = label;
			this.theme = theme;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	private static Theme lastBase;

	private ThemeManager() {}

	/** Recomputes {@link Theme#current}. Cheap, safe to call from a tick. */
	static void apply() {
		Preset preset = PolishModule.THEME_PRESET.get();
		Theme base = preset.theme != null ? preset.theme : CoreSettings.THEME.get().theme;
		lastBase = CoreSettings.THEME.get().theme;
		if (PolishModule.CUSTOM_ACCENT.get()) base = base.withAccent(PolishModule.ACCENT.get());
		Theme.base = base;
		Theme hud = base.withOpacity(PolishModule.BACKGROUND_OPACITY.get() / 100f, PolishModule.STROKE_OPACITY.get() / 100f);
		if (!Theme.hud.equals(hud)) Theme.hud = hud;
		if (Theme.current != base && !Theme.current.equals(base)) Theme.current = base;
	}

	/** Re-applies when the General theme setting changed behind our back (its own hook overwrites the theme). */
	static void tick() {
	    apply();
	}
}
