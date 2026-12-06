package dev.janisfox.polish;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;

/**
 * Translation helper: looks a key up in the active language and falls back to a literal text, so features that have
 * no translation keep their English name. Keys of the core screens live in {@code assets/kumoe/lang/*.json}:
 * {@code kumoe.menu.*}, {@code kumoe.settings.*}, {@code kumoe.category.<name>.name / .description}.
 */
public final class Lang {
	private Lang() {}

	/** Translated text for {@code key}, or {@code fallback} when the key is unknown. */
	public static String tr(String key, String fallback) {
		return Language.getInstance().has(key) ? I18n.get(key) : fallback;
	}

	/** Translated category name, falling back to the English one. */
	public static String categoryName(dev.janisfox.feature.Category c) {
		return tr("kumoe.category." + c.name().toLowerCase(java.util.Locale.ROOT) + ".name", c.displayName);
	}

	/** Translated category description, falling back to the English one. */
	public static String categoryDescription(dev.janisfox.feature.Category c) {
		return tr("kumoe.category." + c.name().toLowerCase(java.util.Locale.ROOT) + ".description", c.description);
	}
}
