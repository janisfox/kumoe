package dev.janisfox.scoreboard;

import java.util.List;

import net.minecraft.network.chat.Component;

/**
 * One block of the custom scoreboard (purse, bits, events, ...). {@link #lines} reads what it needs from the
 * {@link ScoreboardContext} (claiming sidebar lines) and returns its text; an empty list means "not visible right
 * now". Called every refresh for every element, shown or not, so claiming is the same whatever the player hides.
 */
public abstract class ScoreboardElement {
	private final String id;
	private final String name;

	protected ScoreboardElement(String id, String name) {
		this.id = id;
		this.name = name;
	}

	public final String id() { return id; }
	/** Name shown in the settings. */
	public final String name() { return name; }

	public abstract List<Component> lines(ScoreboardContext ctx);

	/** {@code "§7Label: §rvalue"}, label muted and the value in the default text color. */
	protected static Component labeled(String label, String value) {
		return Component.literal("§7" + label + ": §r" + value);
	}
}
