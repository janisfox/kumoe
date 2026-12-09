package dev.janisfox.ui.widget;

import java.util.function.Consumer;
import java.util.function.Predicate;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.StringUtil;

/**
 * Single-line text input with cursor, selection (shift+arrows / ctrl+A), clipboard, and
 * horizontal scrolling. Use {@link #filter} to restrict input, e.g. numbers only.
 */
public class TextField extends UIComponent<TextField> {
	private String text = "";
	private String placeholder = "";
	private int maxLength = 256;
	private int cursor;
	private int selection; // other end of the selection; == cursor when nothing is selected
	private int scroll; // index of the first visible character
	private long focusTime;
	private Predicate<String> filter = s -> true;
	private Consumer<String> onChange;
	private Consumer<String> onSubmit;
	private boolean masked;

	public TextField() {
		this.width = 120;
		this.height = 18;
	}

	public TextField placeholder(String placeholder) {
		this.placeholder = placeholder;
		return this;
	}

	public TextField maxLength(int maxLength) {
		this.maxLength = maxLength;
		return this;
	}

	/** Rejects edits whose resulting text doesn't match. */
	public TextField filter(Predicate<String> filter) {
		this.filter = filter;
		return this;
	}

	public TextField onChange(Consumer<String> onChange) {
		this.onChange = onChange;
		return this;
	}

	/** Fired when Enter is pressed. */
	public TextField onSubmit(Consumer<String> onSubmit) {
		this.onSubmit = onSubmit;
		return this;
	}

	/** Draws every character as {@code *} and disables copy/cut, e.g. for API keys. */
	public TextField masked(boolean masked) {
		this.masked = masked;
		return this;
	}

	/** The text as drawn: same length as {@link #getText()}, so indices map 1:1. */
	private String shown() {
		return masked ? "*".repeat(text.length()) : text;
	}

	public String getText() {
		return text;
	}

	/** Sets text without firing {@code onChange}. */
	public TextField setText(String text) {
		this.text = text.length() > maxLength ? text.substring(0, maxLength) : text;
		cursor = selection = this.text.length();
		return this;
	}

	@Override
	public boolean isFocusable() {
		return true;
	}

	@Override
	protected void onFocusChanged(boolean focused) {
		focusTime = System.currentTimeMillis();
		if (!focused) selection = cursor;
	}

	// ---------------------------------------------------------------- editing

	private boolean hasSelection() {
		return cursor != selection;
	}

	private String selected() {
		return text.substring(Math.min(cursor, selection), Math.max(cursor, selection));
	}

	private void insert(String s) {
		int start = Math.min(cursor, selection), end = Math.max(cursor, selection);
		String filtered = StringUtil.filterText(s);
		String next = text.substring(0, start) + filtered + text.substring(end);
		if (next.length() > maxLength) {
			int room = maxLength - (text.length() - (end - start));
			if (room <= 0) return;
			filtered = filtered.substring(0, Math.min(room, filtered.length()));
			next = text.substring(0, start) + filtered + text.substring(end);
		}
		if (!filter.test(next)) return;
		text = next;
		cursor = selection = start + filtered.length();
		changed();
	}

	private void deleteTo(int target) {
		if (hasSelection()) {
			insert("");
			return;
		}
		target = Math.clamp(target, 0, text.length());
		int start = Math.min(cursor, target), end = Math.max(cursor, target);
		if (start == end) return;
		String next = text.substring(0, start) + text.substring(end);
		if (!filter.test(next)) return;
		text = next;
		cursor = selection = start;
		changed();
	}

	private void changed() {
		focusTime = System.currentTimeMillis();
		if (onChange != null) onChange.accept(text);
	}

	private void moveTo(int pos, boolean select) {
		cursor = Math.clamp(pos, 0, text.length());
		if (!select) selection = cursor;
		focusTime = System.currentTimeMillis();
	}

	private int wordBoundary(int from, int dir) {
		int i = from;
		if (dir < 0) {
			while (i > 0 && text.charAt(i - 1) == ' ') i--;
			while (i > 0 && text.charAt(i - 1) != ' ') i--;
		} else {
			while (i < text.length() && text.charAt(i) != ' ') i++;
			while (i < text.length() && text.charAt(i) == ' ') i++;
		}
		return i;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		if (!isEnabled()) return false;
		Minecraft mc = Minecraft.getInstance();
		boolean shift = e.hasShiftDown(), ctrl = e.hasControlDownWithQuirk();
		if (e.isSelectAll()) {
			selection = 0;
			cursor = text.length();
			return true;
		}
		if (e.isCopy()) {
			if (hasSelection() && !masked) mc.keyboardHandler.setClipboard(selected());
			return true;
		}
		if (e.isCut()) {
			if (hasSelection() && !masked) {
				mc.keyboardHandler.setClipboard(selected());
				insert("");
			}
			return true;
		}
		if (e.isPaste()) {
			insert(mc.keyboardHandler.getClipboard());
			return true;
		}
		switch (e.key()) {
			case GLFW.GLFW_KEY_BACKSPACE -> deleteTo(ctrl ? wordBoundary(cursor, -1) : cursor - 1);
			case GLFW.GLFW_KEY_DELETE -> deleteTo(ctrl ? wordBoundary(cursor, 1) : cursor + 1);
			case GLFW.GLFW_KEY_LEFT -> moveTo(!shift && hasSelection() ? Math.min(cursor, selection) : ctrl ? wordBoundary(cursor, -1) : cursor - 1, shift);
			case GLFW.GLFW_KEY_RIGHT -> moveTo(!shift && hasSelection() ? Math.max(cursor, selection) : ctrl ? wordBoundary(cursor, 1) : cursor + 1, shift);
			case GLFW.GLFW_KEY_HOME -> moveTo(0, shift);
			case GLFW.GLFW_KEY_END -> moveTo(text.length(), shift);
			case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
				if (onSubmit != null) onSubmit.accept(text);
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (!isEnabled() || !e.isAllowedChatCharacter()) return false;
		insert(e.codepointAsString());
		return true;
	}

	// ---------------------------------------------------------------- mouse

	private int indexAt(double mx) {
		String visible = shown().substring(scroll);
		int rel = (int) Math.round(mx - (x + 4));
		return scroll + font().plainSubstrByWidth(visible, Math.max(0, rel)).length();
	}

	@Override
	protected boolean onClick(double mx, double my, int button) {
		if (button != 0) return false;
		moveTo(indexAt(mx), false);
		return true;
	}

	@Override
	public void onDrag(double mx, double my, int button, double dx, double dy) {
		if (button == 0) moveTo(indexAt(mx), true);
	}

	// ---------------------------------------------------------------- rendering

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		boolean enabled = isEnabled();
		int inner = width - 8;
		String shown = shown();

		// Keep the cursor visible.
		scroll = Math.min(scroll, Math.min(cursor, text.length()));
		while (scroll < cursor && font().width(shown.substring(scroll, cursor)) > inner) scroll++;
		String visible = font().plainSubstrByWidth(shown.substring(scroll), inner);

		Draw.box(g, x, y, width, height, enabled ? t.widget() : t.widgetDisabled(),
			focused ? t.accent() : hovered && enabled ? t.textMuted() : t.border());

		int tx = x + 4, ty = y + (height - font().lineHeight) / 2 + 1;
		if (text.isEmpty() && !focused) {
			String hint = font().width(placeholder) <= inner ? placeholder
				: font().plainSubstrByWidth(placeholder, Math.max(0, inner - font().width("..."))) + "...";
			g.text(font(), hint, tx, ty, t.textDisabled(), false);
			return;
		}

		if (focused && hasSelection()) {
			int a = Math.clamp(Math.min(cursor, selection) - scroll, 0, visible.length());
			int b = Math.clamp(Math.max(cursor, selection) - scroll, 0, visible.length());
			int sx = tx + font().width(visible.substring(0, a));
			int ex = tx + font().width(visible.substring(0, b));
			g.textHighlight(sx, ty - 1, ex, ty + font().lineHeight, true);
		}

		g.text(font(), visible, tx, ty, enabled ? t.text() : t.textDisabled(), false);

		boolean blink = (System.currentTimeMillis() - focusTime) / 500 % 2 == 0;
		if (focused && blink) {
			int cx = tx + font().width(visible.substring(0, Math.clamp(cursor - scroll, 0, visible.length())));
			Draw.rect(g, cx, ty - 1, 1, font().lineHeight + 1, t.text());
		}
	}
}
