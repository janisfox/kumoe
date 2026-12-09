package dev.janisfox.menus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.menus.MenuWidgets.Heading;
import dev.janisfox.menus.MenuWidgets.SlotButton;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Generic layout for list-like Hypixel menus (Auction House, Bazaar, Party Finder):
 *
 * <pre>
 * [ search .................... ] [chips] [Vanilla]
 * [ categories ] [ entry tiles ............... ]
 * [ menu       ] [ ........................... ]
 * status text                    [◀] Page 2 [▶]
 * </pre>
 *
 * Every item of the menu that isn't filler ends up somewhere: entries ({@link #isEntry}) as tiles, the left column
 * of the chest as categories when it holds three or more items, page arrows in the footer and everything else as
 * sidebar buttons. So a menu Hypixel changes keeps working, only less pretty.
 */
public abstract class BrowserMenuScreen extends CustomMenuScreen {
	/** A non-filler item of the menu. {@code lore} is without formatting. */
	public record Part(int slot, ItemStack stack, String name, List<String> lore) {}

	protected static final int SIDE_W = 122, GAP = 4;
	// Page arrows: "Previous Page", "Next Page", "← Previous Page", "Next Page →"
	private static final Pattern PREV = Pattern.compile("(?i)^(?:[←◀<]\\s*)?(?:previous|prev)(?: page)?\\b.*");
	private static final Pattern NEXT = Pattern.compile("(?i)^next(?: page)?\\b.*");
	// Buttons Hypixel sometimes puts in the left column of the bottom row; never categories.
	private static final Pattern NOT_CATEGORY = Pattern.compile("(?i)^(?:search.*|go back|close|.*\\bpage\\b.*|sell .*|manage .*)$");
	// The menu's own close button: we have Esc and the vanilla button for that.
	private static final Pattern CLOSE = Pattern.compile("(?i)^close$");
	// Lore of the selected category, e.g. "Currently viewing!" / "Currently selected!"
	private static final Pattern ACTIVE = Pattern.compile("(?i).*\\b(?:currently (?:viewing|selected|browsing)|selected!).*");
	// Page in a title: "Auctions Browser (2/30)"
	private static final Pattern TITLE_PAGE = Pattern.compile("\\((\\d+)/(\\d+)\\)\\s*$");

	protected TextField search;
	private Box side, content;
	private Button prevButton, nextButton;
	private String statusText = "", pageText = "";
	private Part prev, next;
	protected int panelW, bodyH;
	private boolean resetScroll;

	protected BrowserMenuScreen(ChestMenu menu, Component title) {
		super(menu, title);
	}

	// ---------------------------------------------------------------- hooks for the menus

	/** Whether this item is one of the menu's entries (a listing, a party, a product). */
	protected abstract boolean isEntry(Part part);

	/** The tile of one entry, {@code width} wide. */
	protected abstract UIComponent<?> entryCard(Part part, int width);

	/** Narrowest useful tile; the grid fits as many columns as the width allows. */
	protected int minCardWidth() {
		return 170;
	}

	/** Entries in display order, after local filters. Default: menu order. */
	protected List<Part> arrange(List<Part> entries) {
		return entries;
	}

	/** Placeholder of the search field, or null for no field. */
	protected String searchPlaceholder() {
		return null;
	}

	/** Text the search field starts with (e.g. the query of a results page). */
	protected String initialSearch() {
		return "";
	}

	/** The player edited the search field. */
	protected void onSearchChanged(String query) {}

	/** The player pressed Enter in the search field (a player trigger: one click or command may be sent). */
	protected void onSearchSubmit(String query) {}

	/** Extra buttons right of the search field (local sort and filters). */
	protected List<UIComponent<?>> headerChips() {
		return List.of();
	}

	/**
	 * Fills the content column. Default: the entries as a grid of tiles, or {@link #emptyText} when there are none.
	 * Menus override this to show something else, e.g. instant search results while typing.
	 */
	protected void fillContent(Box content, List<Part> entries, int width) {
		if (entries.isEmpty()) {
			content.add(new Label(emptyText()).color(() -> Theme.current.textMuted()).wrap(width));
			return;
		}
		int cols = Math.max(1, (width + GAP) / (minCardWidth() + GAP));
		int cardW = (width - (cols - 1) * GAP) / cols;
		Box row = null;
		for (int i = 0; i < entries.size(); i++) {
			if (i % cols == 0) {
				row = Box.row().gap(GAP);
				content.add(row);
			}
			row.add(entryCard(entries.get(i), cardW));
		}
	}

	protected String emptyText() {
		return "Nothing here.";
	}

	/** Footer text; default the number of entries. */
	protected String status(List<Part> entries, int total) {
		return entries.size() == total ? total + " entries" : entries.size() + " of " + total + " shown";
	}

	/** Heading above the left-column buttons. */
	protected String categoriesHeading() {
		return "Categories";
	}

	// ---------------------------------------------------------------- layout

	@Override
	protected UIComponent<?> buildLayout() {
		panelW = Math.max(240, Math.min(width - 8, 540));
		int panelH = Math.max(160, Math.min(height - 8, 340));
		// panel title 16 + padding 12 + header 18 + footer 14 + 3 gaps
		bodyH = panelH - 16 - 12 - 18 - 14 - 3 * GAP;

		Box header = Box.row().gap(GAP).fill();
		String placeholder = searchPlaceholder();
		if (placeholder != null) {
			String keep = search == null ? initialSearch() : search.getText();
			search = new TextField().placeholder(placeholder).maxLength(64).fill();
			search.setText(keep);
			search.onChange(q -> {
				resetScroll = true;
				onSearchChanged(q);
				markDirty();
			});
			search.onSubmit(this::onSearchSubmit);
			header.add(search);
		} else {
			header.add(new Spacer(0, 18).fill());
		}
		for (UIComponent<?> chip : headerChips()) header.add(chip);
		header.add(new Button("Vanilla", b -> openVanilla()).size(50, 18)
			.tooltip("Show Hypixel's normal menu until you close it.", "Turn custom menus off in /kumoe settings > Custom Menus."));

		side = Box.column().gap(2).scrollable().size(SIDE_W, bodyH);
		content = Box.column().gap(GAP).scrollable().height(bodyH).fill();
		Box body = Box.row().gap(GAP).fill().add(side, content);

		prevButton = new Button("◀", b -> clickPage(prev)).size(16, 14).tooltip("Previous page (Left arrow)");
		nextButton = new Button("▶", b -> clickPage(next)).size(16, 14).tooltip("Next page (Right arrow)");
		Label status = new Label(() -> Component.literal(statusText)).color(() -> Theme.current.textMuted()).ellipsis().fill();
		Label page = new Label(() -> Component.literal(pageText)).color(() -> Theme.current.text());
		Box footer = Box.row().gap(GAP).fill().add(status, prevButton, page, nextButton);

		return new Panel(getTitle()).padding(6).gap(GAP).width(panelW).add(header, body, footer);
	}

	/** Width available to entry tiles. */
	protected int contentWidth() {
		return panelW - 12 - SIDE_W - GAP - 6;
	}

	/** All items of the menu that aren't filler, in slot order. */
	public List<Part> parts() {
		List<Part> out = new ArrayList<>();
		for (int i = 0; i < size(); i++) {
			ItemStack s = stack(i);
			if (MenuItems.isFiller(s)) continue;
			out.add(new Part(i, s, MenuItems.name(s), MenuItems.lore(s)));
		}
		return out;
	}

	/** The first non-entry item whose name matches {@code regex} (case-insensitive, whole name), or null. */
	public Part control(String regex) {
		Pattern p = Pattern.compile("(?i)" + regex);
		for (Part part : parts()) {
			if (!isEntry(part) && p.matcher(part.name()).matches()) return part;
		}
		return null;
	}

	@Override
	protected void refresh() {
		List<Part> categories = new ArrayList<>(), controls = new ArrayList<>(), entries = new ArrayList<>();
		prev = next = null;
		for (Part p : parts()) {
			if (isEntry(p)) entries.add(p);
			else if (PREV.matcher(p.name()).matches()) prev = p;
			else if (NEXT.matcher(p.name()).matches()) next = p;
			else if (CLOSE.matcher(p.name()).matches()) continue;
			else if (p.slot() % 9 == 0 && !NOT_CATEGORY.matcher(p.name()).matches()) categories.add(p);
			else controls.add(p);
		}
		if (categories.size() < 3) {
			controls.addAll(categories);
			controls.sort(Comparator.comparingInt(Part::slot));
			categories.clear();
		}

		float sideScroll = side.scrollOffset();
		side.clear();
		if (!categories.isEmpty()) {
			side.add(new Heading(categoriesHeading()).fill());
			for (Part c : categories) side.add(new SlotButton(this, c, label(c), isActive(c)).fill());
		}
		if (!controls.isEmpty()) {
			if (!categories.isEmpty()) side.add(new Spacer(0, 3));
			side.add(new Heading("Menu").fill());
			for (Part c : controls) side.add(new SlotButton(this, c, label(c), isActive(c)).fill());
		}
		side.restoreScroll(sideScroll);

		float scroll = resetScroll ? 0 : content.scrollOffset();
		resetScroll = false;
		content.clear();
		List<Part> shown = arrange(entries);
		fillContent(content, shown, contentWidth());
		content.restoreScroll(scroll);

		statusText = status(shown, entries.size());
		prevButton.visible(prev != null);
		nextButton.visible(next != null);
		pageText = pageText();
	}

	/** Sidebar label: the item name, plus the selected option of cycle buttons ({@code "Sort: Highest Bid"}). */
	protected String label(Part part) {
		String option = MenuItems.selectedOption(part.lore());
		return option == null ? part.name() : part.name() + ": " + option;
	}

	protected boolean isActive(Part part) {
		if (part.stack().hasFoil() && part.slot() % 9 == 0) return true;
		for (String line : part.lore()) if (ACTIVE.matcher(line).matches()) return true;
		return false;
	}

	private String pageText() {
		Matcher m = TITLE_PAGE.matcher(plainTitle());
		if (m.find()) return m.group(1) + "/" + m.group(2);
		int[] n = next == null ? null : MenuItems.page(next.lore());
		if (n != null) return "Page " + (n[0] - 1) + (n[1] > 0 ? "/" + n[1] : "");
		int[] p = prev == null ? null : MenuItems.page(prev.lore());
		if (p != null) return "Page " + (p[0] + 1) + (p[1] > 0 ? "/" + p[1] : "");
		return "";
	}

	private void clickPage(Part arrow) {
		if (arrow != null) click(arrow.slot(), 0);
	}

	@Override
	protected boolean onMenuKey(KeyEvent event) {
		if (isKey(event, GLFW.GLFW_KEY_LEFT) && prev != null) {
			clickPage(prev);
			return true;
		}
		if (isKey(event, GLFW.GLFW_KEY_RIGHT) && next != null) {
			clickPage(next);
			return true;
		}
		boolean find = event.key() == GLFW.GLFW_KEY_F && event.hasControlDown();
		if (search != null && (find || isKey(event, GLFW.GLFW_KEY_TAB))) {
			setFocus(search);
			return true;
		}
		return false;
	}

	/** Lower-cased search text, stripped. */
	protected String query() {
		return search == null ? "" : search.getText().strip().toLowerCase(Locale.ROOT);
	}
}
