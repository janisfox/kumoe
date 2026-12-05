package dev.janisfox.qol;

import dev.janisfox.ui.widget.TextField;

/** A {@link TextField} whose focus can be set from outside a {@code UIScreen} (used on vanilla container screens). */
final class SearchField extends TextField {
	void focus(boolean focus) {
		if (focused == focus) return;
		focused = focus;
		onFocusChanged(focus);
	}
}
