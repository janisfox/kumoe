package dev.janisfox.patterns;

import java.util.List;

/** Lets tests in other packages see the regexes {@link PatternSources} finds. */
public final class PatternSourcesAccess {
	private PatternSourcesAccess() {}

	public static List<String> regexes() {
		return PatternSources.all().stream().map(PatternSources.Source::regex).toList();
	}
}
