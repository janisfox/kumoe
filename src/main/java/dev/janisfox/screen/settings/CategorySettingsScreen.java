package dev.janisfox.screen.settings;

import java.util.List;

import dev.janisfox.config.Setting;
import dev.janisfox.config.KumoeConfig;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Group;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.RailItem;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One category of the settings. App-shell layout: a rail with every category on the left (click to switch), and on the
 * right a "Settings > Category" header with a Back button, the category description, then the category's options and
 * feature groups in a scrollable list. Back and Esc return to the index; Done in the rail closes the settings.
 */
public class CategorySettingsScreen extends UIScreen {
	/** Scroll position of the category rail, kept while switching categories (each switch is a new screen). */
	private static float railScroll;

	private final Category category;
	private final SettingsScreen index;
	private Box railItems;

	CategorySettingsScreen(Category category, SettingsScreen index) {
		super(Component.literal("Kumoe Settings - " + category.displayName), index);
		this.category = category;
		this.index = index;
		SettingsScreen.lastCategory = category;
	}

	@Override
	protected UIComponent<?> build() {
		boolean compact = width < 340;
		int railW = compact ? 26 : 108;
		int panelW = Math.clamp(width - 16, Math.min(220, width), 460);
		int panelH = Math.clamp(height - 16, Math.min(130, height), 300);
		int innerH = panelH - 12;

		return new Panel().layout(UIContainer.Layout.ROW).gap(6).size(panelW, panelH).add(
			rail(railW, innerH, compact),
			Spacer.vertical(innerH),
			content(innerH).fill()
		);
	}

	// ---------------------------------------------------------------- rail

	private UIComponent<?> rail(int railW, int innerH, boolean compact) {
		Box items = Box.column().gap(2).height(compact ? innerH : innerH - 24).scrollable();
		items.restoreScroll(railScroll);
		railItems = items;
		for (Category c : SettingsUi.visibleCategories()) {
			RailItem item = new RailItem(new ItemStack(c.icon), dev.janisfox.polish.Lang.categoryName(c), c == category, () -> {
				railScroll = items.scrollOffset();
				Minecraft.getInstance().gui.setScreen(new CategorySettingsScreen(c, index));
			});
			if (compact) item.iconOnly();
			items.add(item.fill());
		}
		Box rail = Box.column().gap(4).size(railW, innerH).add(items.fill());
		if (!compact) rail.add(new Button("Done", b -> index.onClose()).accent().fill());
		return rail;
	}

	// ---------------------------------------------------------------- content

	private UIComponent<?> content(int innerH) {
		Box header = Box.row().gap(6).add(
			new Button("< Back", b -> onClose()).width(44).height(18),
			new Label("Settings \u203A").color(() -> Theme.current.textMuted()),
			new Label(dev.janisfox.polish.Lang.categoryName(category)).color(() -> Theme.current.accent())
		);

		Box scroll = Box.column().gap(5).height(innerH - 18 - 5 - 8).scrollable();
		scroll.add(SettingsUi.muted(dev.janisfox.polish.Lang.categoryDescription(category)).fill());

		List<Setting<?>> options = SettingsUi.standaloneSettings(category);
		List<Feature> features = SettingsUi.topFeatures(category);
		if (!options.isEmpty()) {
			if (!features.isEmpty()) scroll.add(SettingsUi.heading("Options"));
			Group g = new Group();
			for (Setting<?> s : options) g.add(SettingsUi.settingRow(s).fill());
			scroll.add(g.fill());
		}
		if (!features.isEmpty()) {
			if (!options.isEmpty()) scroll.add(SettingsUi.heading("Features"));
			for (Feature f : features) scroll.add(SettingsUi.featureGroup(f).fill());
		}

		return Box.column().gap(4).height(innerH).add(header.fill(), Spacer.divider(), scroll.fill());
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
		if (railItems != null) railScroll = railItems.scrollOffset();
		KumoeConfig.save();
	}
}
