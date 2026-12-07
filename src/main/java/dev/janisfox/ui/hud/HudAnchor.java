package dev.janisfox.ui.hud;

/**
 * Where a {@link HudWidget} lives. Every anchor except {@link #FREE} is a <em>list</em>: the visible widgets docked to it
 * are stacked in their {@link HudWidget#order() order} with a fixed gap, aligned to the same edge and (optionally) given
 * the same width, so they never overlap and always line up. Hidden or empty widgets take no space.
 */
public enum HudAnchor {
	/** Column at the left edge, filled top-down; wraps into a second column before it reaches the chat. */
	LEFT("Left", "◧"),
	/** Column at the right edge, filled top-down below status effects; skips the vanilla sidebar. */
	RIGHT("Right", "◨"),
	/** Centered column below the boss bar, filled top-down. */
	TOP("Top", "⬒"),
	/** Centered column above the hotbar and action bar, filled bottom-up. */
	BOTTOM("Bottom", "⬓"),
	/** Placed at a stored position (fraction of the free screen space), like the old HUD. */
	FREE("Free", "✥");

	public final String label;
	public final String glyph;

	HudAnchor(String label, String glyph) {
		this.label = label;
		this.glyph = glyph;
	}

	public boolean isList() {
		return this != FREE;
	}

	/** Right-aligned list. */
	boolean alignEnd() {
		return this == RIGHT;
	}

	boolean centered() {
		return this == TOP || this == BOTTOM;
	}
}
