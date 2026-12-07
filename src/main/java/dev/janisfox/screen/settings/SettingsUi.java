package dev.janisfox.screen.settings;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.config.Setting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Gate;
import dev.janisfox.ui.widget.Group;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.Toggle;

/** Shared builders of the settings screens: category lists, counts and the feature/setting rows. */
final class SettingsUi {
	private static final int INDENT = 10;

	private SettingsUi() {}

	/** Categories that have at least one feature or setting, in declaration order. */
	static List<Category> visibleCategories() {
		List<Category> out = new ArrayList<>();
		for (Category c : Category.values()) {
			if (!Features.in(c).isEmpty() || !shownIn(c).isEmpty()) out.add(c);
		}
		return out;
	}

	/** "2 of 5 on" for categories with features, else "3 settings". */
	static String meta(Category c) {
		List<Feature> features = Features.in(c);
		if (features.isEmpty()) {
			int n = shownIn(c).size();
			return n + (n == 1 ? " setting" : " settings");
		}
		long on = features.stream().filter(Feature::isEnabled).count();
		return on + " of " + features.size() + " on";
	}

	static Label muted(String text) {
		return new Label(text).color(() -> Theme.current.textMuted());
	}

	static Label heading(String text) {
		return new Label(text.toUpperCase(Locale.ROOT)).color(() -> Theme.current.accent());
	}

	static Toggle toggle(Feature f) {
		Toggle t = new Toggle(f.name(), f.isEnabled(), f::setEnabled);
		if (!f.description().isEmpty()) t.tooltip(f.description());
		return t;
	}

	/** Setting widget, dimmed while its parent feature is off. */
	static UIComponent<?> settingRow(Setting<?> s) {
		return s.createWidget();
	}

	/**
	 * Feature toggle, its description, and below it (indented, disabled while it is off) its child features and
	 * settings. Child features recurse.
	 */
	static Box featureBlock(Feature f, boolean top) {
		Box block = Box.column().gap(3);
		block.add(toggle(f).fill());
		if (top && !f.description().isEmpty()) block.add(muted(f.description()).fill());

		List<Feature> childFeatures = Features.childrenOf(f);
		List<Setting<?>> childSettings = Settings.childrenOf(f).stream().filter(Setting::isVisible).toList();
		if (!childFeatures.isEmpty() || !childSettings.isEmpty()) {
			Gate gate = new Gate(f::isEnabled);
			for (Setting<?> s : childSettings) gate.add(settingRow(s).fill());
			for (Feature child : childFeatures) gate.add(featureBlock(child, false).fill());
			block.add(Box.row().gap(0).add(new Spacer(INDENT, 0), gate.fill()).fill());
		}
		return block;
	}

	static Group featureGroup(Feature f) {
		return new Group(f::isEnabled).add(featureBlock(f, true).fill());
	}

	/** Settings of a category that do not belong to a feature. */
	static List<Setting<?>> standaloneSettings(Category c) {
		return shownIn(c).stream().filter(s -> s.parent() == null).toList();
	}

	/** Settings of a category that are listed right now (debug-only ones need Debug mode). */
	static List<Setting<?>> shownIn(Category c) {
		return Settings.in(c).stream().filter(Setting::isVisible).toList();
	}

	static List<Feature> topFeatures(Category c) {
		return Features.in(c).stream().filter(f -> f.parent() == null).toList();
	}

	static Button tag(Category c, Runnable open) {
		Button b = new Button(c.displayName, btn -> open.run());
		b.height(16);
		return b;
	}
}
