package dev.janisfox.screen.settings;

import dev.janisfox.polish.BugReportScreen;
import dev.janisfox.polish.Lang;
import dev.janisfox.polish.WhatsNew;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import dev.janisfox.config.KumoeConfig;
import dev.janisfox.config.Setting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Brand;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Card;
import dev.janisfox.ui.widget.Gate;
import dev.janisfox.ui.widget.Group;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Index page of the settings: a search bar and a two-column grid of category cards. Typing in the search bar swaps the
 * grid for a flat list of matching features and settings from all categories, each with a clickable category tag.
 * A card opens {@link CategorySettingsScreen}. Esc closes to the parent screen; the config is saved on close.
 * Opened from the menu or with {@code /kumoe config}.
 */
public class SettingsScreen extends UIScreen {
	/** Last category page opened this session; its card is outlined on the grid. */
	static @Nullable Category lastCategory;

	private String query = "";
	/** Scroll of the category grid, restored when coming back from a category or after a resize. */
	private float gridScroll;
	private TextField search;
	private Box list;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Kumoe Settings"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(200, width), 380);
		// Panel chrome (title, search, divider, button, padding, gaps) is roughly 100px.
		int listHeight = Math.clamp(height - 120, 30, 280);

		search = new TextField()
			.placeholder(Lang.tr("kumoe.settings.search", "Search settings..."))
			.setText(query)
			.onChange(q -> {
				query = q;
				rebuildList(panelW);
				list.scrollTo(0);
			})
			.fill();

		list = Box.column().gap(4).height(listHeight).scrollable();
		rebuildList(panelW);
		if (query.isBlank()) list.restoreScroll(gridScroll);

		return new Panel().padding(8).width(panelW).add(
			new Brand(Lang.tr("kumoe.settings.tagline", "settings · every switch, in one place.")).compact().fill(),
			search,
			list.fill(),
			Spacer.divider(),
			Box.row().gap(4).add(
				new Button(Lang.tr("kumoe.settings.bug_report", "Report a bug"),
					b -> Minecraft.getInstance().gui.setScreen(new BugReportScreen(this))).fill(),
				new Button(Lang.tr("kumoe.settings.done", "Done"), b -> onClose()).accent().fill()
			).fill()
		);
	}

	@Override
	protected void init() {
		super.init();
		setFocus(search);
	}

	private void rebuildList(int panelW) {
		list.clear();
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) buildGrid(panelW);
		else buildResults(q);
	}

	// ---------------------------------------------------------------- grid

	private void buildGrid(int panelW) {
		List<String> fresh = WhatsNew.pendingNames();
		if (!fresh.isEmpty()) {
			list.add(SettingsUi.heading("What's new (" + fresh.size() + ")").fill());
			int max = Math.min(fresh.size(), 6);
			for (int i = 0; i < max; i++) list.add(SettingsUi.muted("+ " + fresh.get(i)).fill());
			if (fresh.size() > max) list.add(SettingsUi.muted("... and " + (fresh.size() - max) + " more").fill());
			list.add(new Button("Turn the new features off", b -> {
				int n = WhatsNew.disablePending();
				b.text(Component.literal(n == 0 ? "Nothing to turn off" : "Turned off " + n));
			}).fill());
			list.add(Spacer.divider());
		}
		List<Category> categories = SettingsUi.visibleCategories();
		if (categories.isEmpty()) {
			list.add(SettingsUi.muted(Lang.tr("kumoe.settings.nothing", "Nothing to configure yet.")).fill());
			return;
		}
		int columns = panelW - 12 >= 270 ? 2 : 1;
		for (int i = 0; i < categories.size(); i += columns) {
			Box row = Box.row().gap(4);
			for (int c = 0; c < columns; c++) {
				row.add(i + c < categories.size() ? card(categories.get(i + c)).fill() : new Spacer(0, Card.HEIGHT).fill());
			}
			list.add(row.fill());
		}
	}

	private Card card(Category category) {
		return new Card(new ItemStack(category.icon), Lang.categoryName(category), Lang.categoryDescription(category), () -> SettingsUi.meta(category),
			() -> openCategory(category)).marked(category == lastCategory);
	}

	private void openCategory(Category category) {
		if (query.isBlank()) gridScroll = list.scrollOffset();
		Minecraft.getInstance().gui.setScreen(new CategorySettingsScreen(category, this));
	}

	// ---------------------------------------------------------------- search results

	/** Most search results built at once; a one-letter query would otherwise build a row for every setting. */
	private static final int MAX_RESULTS = 60;

	private record Hit(int rank, Category category, Feature feature, Setting<?> setting) {}

	private void buildResults(String q) {
		// rank: name contains the query, then name contains every word, then name + description + category do
		String[] words = q.split("\\s+");
		List<Hit> hits = new ArrayList<>();
		for (Category category : Category.values()) {
			for (Feature f : Features.in(category)) {
				int rank = rank(q, words, f.name(), f.description(), category);
				if (rank >= 0) hits.add(new Hit(rank, category, f, null));
			}
			for (Setting<?> s : Settings.in(category)) {
				if (!s.isVisible()) continue;
				int rank = rank(q, words, s.name(), s.description(), category);
				if (rank >= 0) hits.add(new Hit(rank, category, null, s));
			}
		}
		hits.sort(Comparator.comparingInt(Hit::rank)); // stable: keeps category order within a rank
		for (Hit hit : hits.subList(0, Math.min(hits.size(), MAX_RESULTS))) {
			Category category = hit.category();
			if (hit.feature() != null) {
				Feature f = hit.feature();
				Group g = new Group(f::isEnabled).add(withTag(category, SettingsUi.toggle(f).fill()));
				if (!f.description().isEmpty()) g.add(SettingsUi.muted(f.description()).fill());
				list.add(g.fill());
				continue;
			}
			Setting<?> s = hit.setting();
			UIComponent<?> row = SettingsUi.settingRow(s).fill();
			Group g = new Group();
			if (s.parent() != null) {
				Gate gate = new Gate(s::isActive);
				gate.add(row);
				g.add(withTag(category, gate.fill()));
			} else {
				g.add(withTag(category, row));
			}
			list.add(g.fill());
		}
		if (hits.size() > MAX_RESULTS) {
			list.add(SettingsUi.muted("... and " + (hits.size() - MAX_RESULTS) + " more. Keep typing to narrow it down.").fill());
		}
		if (hits.isEmpty()) list.add(SettingsUi.muted(String.format(Lang.tr("kumoe.settings.no_match", "No settings match \"%s\"."), query.trim())).fill());
	}

	/** 0, 1 or 2 (see {@link #buildResults}), or -1 when some word of the query is nowhere in the entry. */
	private static int rank(String q, String[] words, String name, String description, Category category) {
		String n = name.toLowerCase(Locale.ROOT);
		if (n.contains(q)) return 0;
		if (containsAll(n, words)) return 1;
		String all = n + " " + description.toLowerCase(Locale.ROOT) + " " + category.displayName.toLowerCase(Locale.ROOT)
			+ " " + Lang.categoryName(category).toLowerCase(Locale.ROOT);
		return containsAll(all, words) ? 2 : -1;
	}

	private static boolean containsAll(String text, String[] words) {
		for (String w : words) if (!text.contains(w)) return false;
		return true;
	}

	private UIComponent<?> withTag(Category category, UIComponent<?> content) {
		Button tag = SettingsUi.tag(category, () -> openCategory(category));
		tag.tooltip(String.format(Lang.tr("kumoe.settings.open", "Open %s"), Lang.categoryName(category)));
		return Box.row().gap(6).add(content, tag).fill();
	}

	// ---------------------------------------------------------------- input / lifecycle

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.isEscape()) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		KumoeConfig.save();
	}
}
