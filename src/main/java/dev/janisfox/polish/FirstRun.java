package dev.janisfox.polish;

import java.util.EnumSet;
import java.util.Set;

import dev.janisfox.config.ConfigMigration;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import net.minecraft.client.Minecraft;

/** First launch handling: decides when to show the setup screen and applies its presets. */
final class FirstRun {
	/** Which features the setup keeps on. */
	enum Preset {
		DEFAULT("Default", "Every feature as the mod author set it."),
		INFO("Info only", "Prices, HUD, events, scoreboard and profile. Everything else off."),
		MINIMAL("Minimal", "Only prices and quality of life. Everything else off.");

		final String label;
		final String blurb;

		Preset(String label, String blurb) {
			this.label = label;
			this.blurb = blurb;
		}
	}

	private static final Set<Category> INFO_KEEP = EnumSet.of(Category.GENERAL, Category.PRICES, Category.HUD,
		Category.EVENTS, Category.SCOREBOARD, Category.PROFILE, Category.KEYBINDS);
	private static final Set<Category> MINIMAL_KEEP = EnumSet.of(Category.GENERAL, Category.PRICES, Category.QOL,
		Category.KEYBINDS);

	private static boolean checked;

	private FirstRun() {}

	/** True once, on the first tick in a world of a fresh install that hasn't done the setup yet. */
	static boolean shouldOpen(Minecraft mc) {
		if (mc.player == null || mc.gui.screen() != null) return false;
		PolishState st = PolishState.get();
		if (st.setupDone) return false;
		if (!checked) {
			checked = true;
			if (!ConfigMigration.wasFresh()) {
				// An existing install that just got the Polish module: nothing to set up.
				st.setupDone = true;
				PolishState.save();
				return false;
			}
		}
		return true;
	}

	static void finish() {
		PolishState.get().setupDone = true;
		PolishState.save();
	}

	static void apply(Preset preset) {
		for (Feature f : Features.all()) {
			boolean keep = switch (preset) {
				case DEFAULT -> true;
				case INFO -> INFO_KEEP.contains(f.category());
				case MINIMAL -> MINIMAL_KEEP.contains(f.category());
			};
			if (preset == Preset.DEFAULT) f.setEnabled(f.defaultEnabled());
			else if (!keep) f.setEnabled(false);
			else f.setEnabled(f.defaultEnabled());
		}
		KumoeConfig.save();
	}

	static void applyTheme(dev.janisfox.config.KumoeConfig.ThemeChoice choice) {
		CoreSettings.THEME.set(choice);
		ThemeManager.apply();
	}
}
