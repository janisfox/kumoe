package dev.janisfox.screen.settings;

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
	private TextField search;
	private Box list;

	public SettingsScreen(Screen parent) {
		super(Component.literal("Kumoe Settings"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(200, width), 380);
		// Panel chrome (title, search, divider, button, padding, gaps) is roughly 100px.
		int listHeight = Math.clamp(height - 104, 30, 280);

		search = new TextField()
			.placeholder("Search settings...")
			.setText(query)
			.onChange(q -> {
				query = q;
				rebuildList(panelW);
			})
			.fill();

		list = Box.column().gap(4).height(listHeight).scrollable();
		rebuildList(panelW);

		return new Panel("Settings").width(panelW).add(
			search,
			list.fill(),
			Spacer.divider(),
			new Button("Done", b -> onClose()).accent().fill()
		);
	}

	@Override
	protected void init() {
		super.init();
		setFocus(search);
	}

	private void rebuildList(int panelW) {
		list.clear();
		list.scrollTo(0);
		String q = query.trim().toLowerCase(Locale.ROOT);
		if (q.isEmpty()) buildGrid(panelW);
		else buildResults(q);
	}

	// ---------------------------------------------------------------- grid

	private void buildGrid(int panelW) {
		List<Category> categories = SettingsUi.visibleCategories();
		if (categories.isEmpty()) {
			list.add(SettingsUi.muted("Nothing to configure yet.").fill());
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
		return new Card(new ItemStack(category.icon), category.displayName, category.description, () -> SettingsUi.meta(category),
			() -> openCategory(category)).marked(category == lastCategory);
	}

	private void openCategory(Category category) {
		Minecraft.getInstance().gui.setScreen(new CategorySettingsScreen(category, this));
	}

	// ---------------------------------------------------------------- search results

	private void buildResults(String q) {
		int shown = 0;
		for (Category category : Category.values()) {
			for (Feature f : Features.in(category)) {
				if (!f.matches(q)) continue;
				Group g = new Group(f::isEnabled).add(withTag(category, SettingsUi.toggle(f).fill()));
				if (!f.description().isEmpty()) g.add(SettingsUi.muted(f.description()).fill());
				list.add(g.fill());
				shown++;
			}
			for (Setting<?> s : Settings.in(category)) {
				if (!s.matches(q)) continue;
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
				shown++;
			}
		}
		if (shown == 0) list.add(SettingsUi.muted("No settings match \"" + query.trim() + "\".").fill());
	}

	private UIComponent<?> withTag(Category category, UIComponent<?> content) {
		Button tag = SettingsUi.tag(category, () -> openCategory(category));
		tag.tooltip("Open " + category.displayName);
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
