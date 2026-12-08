package dev.janisfox.scoreboard;

import java.util.List;

import net.minecraft.network.chat.Component;

/**
 * One block of the custom scoreboard (purse, bits, events, ...). {@link #lines} reads what it needs from the
 * {@link ScoreboardContext} (claiming sidebar lines) and returns its rows; an empty list means "not visible right
 * now". Called every refresh for every element, shown or not, so claiming is the same whatever the player hides.
 *
 * <p>Elements belong to a {@link Section}; the board draws a divider where the section changes.
 */
public abstract class ScoreboardElement {
	/** Groups of elements, separated by a divider on the board. */
	public enum Section { SERVER, TIME, MONEY, STATUS, ACTIVITY, PARTY, OTHER }

	/**
	 * One line of the board: a muted {@code label} on the left and a colored {@code value} (right-aligned or after the
	 * label, depending on the alignment setting). A null label makes the value span the whole line.
	 */
	public record Row(Component label, Component value) {
		public static Row full(Component value) {
			return new Row(null, value);
		}

		public static Row full(String legacy) {
			return new Row(null, Component.literal(legacy));
		}
	}

	private final String id;
	private final String name;
	private final Section section;

	protected ScoreboardElement(String id, String name, Section section) {
		this.id = id;
		this.name = name;
		this.section = section;
	}

	public final String id() { return id; }
	/** Name shown in the settings. */
	public final String name() { return name; }
	public final Section section() { return section; }

	public abstract List<Row> lines(ScoreboardContext ctx);

	/** Row with {@code label} and {@code value} (formatting codes allowed in the value). */
	protected static Row labeled(String label, String value) {
		return new Row(Component.literal(label), Component.literal(value));
	}
}
