package dev.janisfox.config;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;

/**
 * Editable list of strings (chat filter patterns, highlight terms, ...), shown as rows with remove buttons and an
 * add field. Blank and duplicate entries are dropped. The value is an immutable list.
 *
 * <pre>{@code
 * static final StringListSetting TERMS = Settings.register(
 *     new StringListSetting("qol.highlight_terms", Category.QOL, "Highlight terms", List.of())
 *         .placeholder("add a term..."));
 * for (String term : TERMS.get()) { ... }
 * TERMS.add("hyperion");
 * }</pre>
 */
public final class StringListSetting extends AbstractSetting<List<String>, StringListSetting> {
	private String placeholder = "Add entry...";
	private Supplier<List<String>> suggestions;

	public StringListSetting(String id, Category category, String name, List<String> defaultValue) {
		super(id, category, name, List.copyOf(defaultValue));
	}

	public StringListSetting placeholder(String placeholder) {
		this.placeholder = placeholder;
		return this;
	}

	/**
	 * Entries offered with an "Add" button under the list (those not already in it), so players can pick one instead
	 * of typing it. Read whenever the list is rebuilt.
	 */
	public StringListSetting suggestions(Supplier<List<String>> suggestions) {
		this.suggestions = suggestions;
		return this;
	}

	/** Appends {@code entry} (ignored when blank or already present). */
	public void add(String entry) {
		List<String> next = new ArrayList<>(get());
		next.add(entry);
		set(next);
	}

	public void remove(String entry) {
		List<String> next = new ArrayList<>(get());
		next.remove(entry);
		set(next);
	}

	@Override
	protected List<String> sanitize(List<String> v) {
		if (v == null) return null;
		List<String> out = new ArrayList<>();
		for (String s : v) {
			if (s == null) continue;
			String t = s.strip();
			if (!t.isEmpty() && !out.contains(t)) out.add(t);
		}
		return List.copyOf(out);
	}

	@Override
	protected JsonElement toJson(List<String> v) {
		JsonArray arr = new JsonArray();
		v.forEach(s -> arr.add(new JsonPrimitive(s)));
		return arr;
	}

	@Override
	protected List<String> fromJson(JsonElement json) {
		List<String> out = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray()) out.add(e.getAsString());
		return out;
	}

	@Override
	public UIComponent<?> createWidget() {
		Box col = Box.column().gap(2);
		Box rows = Box.column().gap(2);
		TextField field = new TextField().placeholder(placeholder).maxLength(200);
		Box offered = Box.column().gap(2);
		Runnable[] rebuild = new Runnable[1];
		Runnable addFromField = () -> {
			String text = field.getText().strip();
			if (text.isEmpty()) return;
			add(text);
			field.setText("");
			rebuild[0].run();
		};
		field.onSubmit(s -> addFromField.run());
		rebuild[0] = () -> {
			rows.clear();
			for (String entry : get()) {
				rows.add(Box.row().gap(4).add(
					new Label(entry).fill(),
					new Button("x", b -> {
						remove(entry);
						rebuild[0].run();
					}).width(16).height(14)
				).fill());
			}
			offered.clear();
			if (suggestions == null) return;
			List<String> current = get();
			for (String s : suggestions.get()) {
				if (s == null || s.isBlank() || current.stream().anyMatch(e -> e.equalsIgnoreCase(s.strip()))) continue;
				offered.add(Box.row().gap(4).add(
					new Label(s).color(() -> dev.janisfox.ui.Theme.current.textMuted()).fill(),
					new Button("+", b -> {
						add(s);
						rebuild[0].run();
					}).width(16).height(14)
				).fill());
			}
		};
		rebuild[0].run();

		col.add(new Label(name()).fill(), rows.fill(),
			Box.row().gap(4).add(field.fill(), new Button("Add", b -> addFromField.run()).width(34)).fill(), offered.fill());
		if (!description().isEmpty()) col.tooltip(description());
		return col;
	}
}
