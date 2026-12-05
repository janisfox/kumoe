package dev.janisfox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.resources.Identifier;

/** Shared mod constants. The entrypoint is {@link KumoeClient}. */
public final class Kumoe {
	public static final String MOD_ID = "kumoe";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private Kumoe() {}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
