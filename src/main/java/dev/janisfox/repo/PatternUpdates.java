package dev.janisfox.repo;

import java.util.Map;

import dev.janisfox.Kumoe;
import dev.janisfox.util.Patterns;

/**
 * Keeps {@code patterns.json} from Kumoe's data repo up to date (see {@link Patterns} for the format). The download is
 * cached by {@link RemoteData}; the next start compiles every pattern with it, and chat hooks pick it up right away.
 */
public final class PatternUpdates {
	public static final String PATH = "patterns.json";

	private PatternUpdates() {}

	public static void init() {
		RemoteData.json(RemoteData.Source.KUMOE, PATH, json -> {
			Map<String, String> fresh = Patterns.parse(json);
			int changed = Patterns.applyLive(fresh);
			if (changed > 0) Kumoe.LOGGER.info("Applied {} pattern updates to chat hooks (the rest apply after a restart)", changed);
		});
	}
}
