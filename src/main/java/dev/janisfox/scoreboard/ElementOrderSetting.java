package dev.janisfox.scoreboard;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.config.AbstractSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;

/**
 * Order and visibility of the scoreboard elements. The value is a list of element ids top to bottom; a leading
 * {@code !} marks an element as hidden. Ids that are unknown are dropped and new elements are appended, so the list
 * survives updates. Edited with up / down / show buttons per row.
 */
public final class ElementOrderSetting extends AbstractSetting<List<String>, ElementOrderSetting> {
	private final List<ScoreboardElement> elements;

	public ElementOrderSetting(String id, Category category, String name, List<ScoreboardElement> elements) {
		super(id, category, name, defaults(elements));
		this.elements = elements;
	}

	private static List<String> defaults(List<ScoreboardElement> elements) {
		List<String> out = new ArrayList<>();
		for (ScoreboardElement e : elements) out.add(e.id());
		return List.copyOf(out);
	}

	private static String bare(String entry) {
		return entry.startsWith("!") ? entry.substring(1) : entry;
	}

	private static int indexOf(List<String> list, String id) {
		for (int i = 0; i < list.size(); i++) if (bare(list.get(i)).equals(id)) return i;
		return -1;
	}

	public static boolean hidden(String entry) {
		return entry.startsWith("!");
	}

	@Override
	protected List<String> sanitize(List<String> v) {
		if (v == null) return null;
		Set<String> seen = new LinkedHashSet<>();
		List<String> out = new ArrayList<>();
		for (String s : v) {
			if (s == null) continue;
			String id = bare(s.strip());
			if (!seen.add(id) || elements.stream().noneMatch(e -> e.id().equals(id))) continue;
			out.add(s.strip());
		}
		// new elements go right after the element that precedes them in the default order (not after "other")
		for (int i = 0; i < elements.size(); i++) {
			String id = elements.get(i).id();
			if (!seen.add(id)) continue;
			int at = 0;
			for (int j = i - 1; j >= 0; j--) {
				int pos = indexOf(out, elements.get(j).id());
				if (pos >= 0) {
					at = pos + 1;
					break;
				}
			}
			out.add(at, id);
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

	private String nameOf(String id) {
		for (ScoreboardElement e : elements) if (e.id().equals(id)) return e.name();
		return id;
	}

	private void move(int index, int dir) {
		List<String> next = new ArrayList<>(get());
		int to = index + dir;
		if (to < 0 || to >= next.size()) return;
		next.add(to, next.remove(index));
		set(next);
	}

	private void toggle(int index) {
		List<String> next = new ArrayList<>(get());
		String entry = next.get(index);
		next.set(index, hidden(entry) ? bare(entry) : "!" + entry);
		set(next);
	}

	@Override
	public UIComponent<?> createWidget() {
		Box col = Box.column().gap(2);
		Box rows = Box.column().gap(2);
		Runnable[] rebuild = new Runnable[1];
		rebuild[0] = () -> {
			rows.clear();
			List<String> order = get();
			for (int i = 0; i < order.size(); i++) {
				int index = i;
				String entry = order.get(i);
				boolean off = hidden(entry);
				rows.add(Box.row().gap(4).add(
					new Label(nameOf(bare(entry))).color(() -> off ? dev.janisfox.ui.Theme.current.textDisabled() : dev.janisfox.ui.Theme.current.text()).fill(),
					new Button("Up", b -> { move(index, -1); rebuild[0].run(); }).width(26).height(14),
					new Button("Down", b -> { move(index, 1); rebuild[0].run(); }).width(34).height(14),
					new Button(off ? "Hidden" : "Shown", b -> { toggle(index); rebuild[0].run(); }).width(44).height(14)
				).fill());
			}
		};
		rebuild[0].run();
		col.add(new Label(name()).fill(), rows.fill());
		if (!description().isEmpty()) col.tooltip(description());
		return col;
	}
}
