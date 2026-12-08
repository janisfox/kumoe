package dev.janisfox.recipes;

import java.util.List;

import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.qol.ItemSearch;
import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.item.ItemStack;

/**
 * Searchable, paged grid of every SkyBlock item next to a container screen (the "item viewer"). Hover for the item
 * tooltip (with prices through the normal price tooltip), left click opens the recipe, right click the "Uses" view;
 * R / U do the same on the hovered entry. The query comes from the shared {@link ItemSearch} bar, which the viewer
 * places next to itself.
 *
 * <p>Two layouts: {@link Layout#BESIDE} puts a compact panel beside the container with the search bar above it;
 * {@link Layout#SIDEBAR} fills the right edge of the screen and puts the search bar at the bottom center.
 */
final class ItemListOverlay {
	enum Layout implements Named {
		BESIDE("Beside the inventory"),
		SIDEBAR("Right side, full height");

		private final String label;

		Layout(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	static final EnumSetting<Layout> LAYOUT = Settings.register(new EnumSetting<>("recipes.item_list.layout", Category.RECIPES,
		"Item viewer layout", Layout.class, Layout.BESIDE)
		.description("Beside the inventory with the search bar above it, or along the right edge of the screen with the "
			+ "search bar at the bottom center.").parent(RecipesModule.ITEM_LIST));

	private static final int CELL = 18, PAD = 5, HEAD_H = 13, FOOT_H = 14, GAP = 4, MIN_COLS = 4;

	private static AbstractContainerScreen<?> screenOf;
	private static int page;
	private static String builtFor = null;
	private static int builtCount = -1;
	private static List<RepoItems.Item> results = List.of();

	/** Geometry of the current frame. */
	private static final class Geo {
		boolean shown;
		int px, py, w, h, cols, rows;
		int fx, fy, fw;
		int sw, sh, layoutKey, leftKey;
		AbstractContainerScreen<?> forScreen;
	}

	private static final Geo GEO = new Geo();
	private static RepoItems.Item hoveredItem;

	private ItemListOverlay() {}

	static void init() {
		ItemSearch.setViewer(() -> active() && GEO.shown);
		ItemSearch.setPlacement(screen -> {
			if (screen != screenOf || !active()) return null;
			compute(screen);
			return GEO.shown ? new int[] {GEO.fx, GEO.fy, GEO.fw} : null;
		});
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (screen != screenOf) return;
			render(screen, g, mx, my);
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			screenOf = container;
			GEO.forScreen = null;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!active() || !GEO.shown || !inside(event.x(), event.y())) return true;
				click(event.x(), event.y(), event.button());
				return false;
			});
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, dx, dy) -> {
				if (!active() || !GEO.shown || !inside(mx, my)) return true;
				page = Math.clamp(page - (int) Math.signum(dy), 0, lastPage());
				return false;
			});
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!active() || ItemSearch.isTyping()) return true;
				RepoItems.Item target = hoveredItem;
				if (target != null && GEO.shown && RecipesModule.RECIPE_KEY.matches(event)) {
					RecipeScreen.open(target.id(), false);
					return false;
				}
				if (target != null && GEO.shown && RecipesModule.USES_KEY.matches(event)) {
					RecipeScreen.open(target.id(), true);
					return false;
				}
				return true;
			});
			ScreenEvents.remove(screen).register(s -> {
				if (screenOf == container) {
					screenOf = null;
					GEO.shown = false;
					hoveredItem = null;
				}
			});
		});
	}

	/** True while the viewer is drawn on the current container screen (vanilla effects are hidden then). */
	static boolean shownOn(AbstractContainerScreen<?> screen) {
		return screen == screenOf && active() && GEO.shown;
	}

	private static boolean active() {
		return RecipesModule.ITEM_LIST.isEnabled() && SkyBlock.inSkyBlock() && screenOf != null && Repo.ready();
	}

	private static int lastPage() {
		return Math.max(0, (results.size() - 1) / Math.max(1, GEO.cols * GEO.rows));
	}

	private static boolean inside(double mx, double my) {
		return mx >= GEO.px && mx < GEO.px + GEO.w && my >= GEO.py && my < GEO.py + GEO.h;
	}

	private static int gridTop() {
		return GEO.py + PAD + HEAD_H + 3;
	}

	private static int footTop() {
		return gridTop() + GEO.rows * CELL + 3;
	}

	/** Chrome (everything but the grid rows) of the panel. */
	private static int chrome() {
		return PAD + HEAD_H + 3 + 3 + FOOT_H + PAD - 2;
	}

	// ---------------------------------------------------------------- layout

	/** Places the panel and the search bar for this frame (cached while the screen and its size stay the same). */
	private static void compute(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
		if (GEO.forScreen == screen && GEO.sw == sw && GEO.sh == sh && GEO.layoutKey == LAYOUT.get().ordinal()
			&& GEO.leftKey == ContainerHooks.left(screen)) return;
		GEO.forScreen = screen;
		GEO.sw = sw;
		GEO.sh = sh;
		GEO.layoutKey = LAYOUT.get().ordinal();
		GEO.leftKey = ContainerHooks.left(screen);
		GEO.shown = false;

		int left = ContainerHooks.left(screen), top = ContainerHooks.top(screen);
		int right = left + ContainerHooks.imageWidth(screen);
		int bottom = top + ContainerHooks.imageHeight(screen) + ItemSearch.reservedBelow(screen);
		int fh = ItemSearch.FIELD_H;

		if (LAYOUT.get() == Layout.SIDEBAR) {
			int avail = sw - right - 8 - 4;
			int cols = Math.clamp((avail - PAD * 2) / CELL, 0, 12);
			if (cols < MIN_COLS) {
				besides(screen, sw, sh, left, top, right, fh);
				return;
			}
			GEO.cols = cols;
			GEO.w = cols * CELL + PAD * 2;
			GEO.px = sw - GEO.w - 4;
			GEO.py = 4;
			// search bar at the bottom center, unless the container (and what sits below it) is in the way
			GEO.fw = Math.min(200, sw - 8);
			GEO.fx = (sw - GEO.fw) / 2;
			GEO.fy = sh - fh - 4;
			boolean blocked = GEO.fy < bottom && GEO.fx < right && GEO.fx + GEO.fw > left
				|| GEO.fx + GEO.fw > GEO.px - 2;
			int panelBottom = sh - 4;
			if (blocked) {
				GEO.fx = GEO.px;
				GEO.fw = GEO.w;
				panelBottom = GEO.fy - GAP;
			}
			GEO.rows = Math.max(2, (panelBottom - GEO.py - chrome()) / CELL);
			GEO.h = chrome() + GEO.rows * CELL;
			GEO.shown = true;
			return;
		}
		besides(screen, sw, sh, left, top, right, fh);
	}

	/** Panel beside the container (right, else left), search bar right above the panel. */
	private static void besides(AbstractContainerScreen<?> screen, int sw, int sh, int left, int top, int right, int fh) {
		int availRight = sw - right - 6 - 4, availLeft = left - 6 - 4;
		boolean onRight = availRight >= availLeft || availRight >= MIN_COLS * CELL + PAD * 2;
		int avail = onRight ? availRight : availLeft;
		int cols = Math.clamp((avail - PAD * 2) / CELL, 0, 8);
		if (cols < MIN_COLS) return;
		GEO.cols = cols;
		GEO.w = cols * CELL + PAD * 2;
		GEO.px = onRight ? right + 6 : left - 6 - GEO.w;
		GEO.py = Math.max(top, fh + GAP + 4);
		GEO.rows = Math.clamp((sh - 4 - GEO.py - chrome()) / CELL, 3, 14);
		// keep the panel about as tall as the container, unless that leaves too few rows
		int containerRows = Math.max(3, (ContainerHooks.imageHeight(screen) + 40 - chrome()) / CELL);
		GEO.rows = Math.min(GEO.rows, Math.max(containerRows, 6));
		GEO.h = chrome() + GEO.rows * CELL;
		GEO.fx = GEO.px;
		GEO.fw = GEO.w;
		GEO.fy = GEO.py - fh - GAP;
		GEO.shown = true;
	}

	// ---------------------------------------------------------------- input

	private static void click(double mx, double my, int button) {
		int footTop = footTop();
		if (my >= footTop) {
			if (mx < GEO.px + PAD + 14) page = Math.max(0, page - 1);
			else if (mx >= GEO.px + GEO.w - PAD - 14) page = Math.min(lastPage(), page + 1);
			return;
		}
		RepoItems.Item item = itemAt(mx, my);
		if (item != null) RecipeScreen.open(item.id(), button == 1);
	}

	private static RepoItems.Item itemAt(double mx, double my) {
		int col = (int) Math.floor((mx - (GEO.px + PAD)) / CELL);
		int row = (int) Math.floor((my - gridTop()) / CELL);
		if (col < 0 || col >= GEO.cols || row < 0 || row >= GEO.rows) return null;
		int index = page * GEO.cols * GEO.rows + row * GEO.cols + col;
		return index < results.size() ? results.get(index) : null;
	}

	private static void refresh() {
		String q = ItemSearch.query();
		int count = RepoItems.count();
		if (q.equals(builtFor) && count == builtCount) return;
		if (!q.equals(builtFor)) page = 0;
		builtFor = q;
		builtCount = count;
		results = RecipeItems.search(q, 5000);
		page = Math.min(page, lastPage());
	}

	// ---------------------------------------------------------------- drawing

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		hoveredItem = null;
		if (!active()) {
			GEO.shown = false;
			return;
		}
		compute(screen);
		if (!GEO.shown) return;
		refresh();
		page = Math.min(page, lastPage());

		Theme t = Theme.current;
		Font font = Minecraft.getInstance().font;
		int px = GEO.px, py = GEO.py, w = GEO.w;

		Draw.rect(g, px, py, w, GEO.h, t.panel());
		Draw.rect(g, px, py, w, PAD + HEAD_H, t.panelHeader());
		Draw.border(g, px, py, w, GEO.h, t.border());

		// header: title and result count
		g.text(font, "Items", px + PAD, py + PAD, t.accent(), false);
		String count = results.isEmpty() ? "none" : String.format("%,d", results.size());
		g.text(font, count, px + w - PAD - font.width(count), py + PAD, t.textMuted(), false);
		Draw.rect(g, px, py + PAD + HEAD_H, w, 1, t.border());

		// grid
		int gridTop = gridTop();
		ItemStack hoverStack = null;
		int per = GEO.cols * GEO.rows;
		int slotBg = Colors.withAlpha(t.background(), 0x50);
		for (int i = 0; i < per; i++) {
			int cx = px + PAD + (i % GEO.cols) * CELL, cy = gridTop + (i / GEO.cols) * CELL;
			Draw.rect(g, cx + 1, cy + 1, CELL - 2, CELL - 2, slotBg);
			int index = page * per + i;
			if (index >= results.size()) continue;
			RepoItems.Item item = results.get(index);
			boolean hot = mx >= cx && mx < cx + CELL && my >= cy && my < cy + CELL;
			int rarity = rarityColor(item);
			if (rarity != 0) Draw.rect(g, cx + 1, cy + CELL - 2, CELL - 2, 1, Colors.withAlpha(rarity, 0xB0));
			if (hot) {
				Draw.rect(g, cx + 1, cy + 1, CELL - 2, CELL - 2, t.widgetHover());
				Draw.border(g, cx, cy, CELL, CELL, t.accent());
			}
			ItemStack stack = RecipeItems.stack(item.id());
			g.item(stack, cx + 1, cy + 1);
			if (hot) {
				hoveredItem = item;
				hoverStack = stack;
			}
		}
		if (results.isEmpty()) {
			String none = ItemSearch.query().isBlank() ? "Loading items..." : "No items match";
			g.text(font, none, px + (w - font.width(none)) / 2, gridTop + 6, t.textMuted(), false);
		}

		// footer: arrow buttons and the page, which never overlaps the buttons
		int footTop = footTop();
		Draw.rect(g, px + PAD, footTop - 2, w - PAD * 2, 1, t.border());
		arrow(g, font, "<", px + PAD, footTop + 1, page > 0, mx, my, t);
		arrow(g, font, ">", px + w - PAD - 14, footTop + 1, page < lastPage(), mx, my, t);
		String pageText = (page + 1) + " / " + (lastPage() + 1);
		int room = w - PAD * 2 - 32;
		if (font.width(pageText) > room) pageText = String.valueOf(page + 1);
		g.text(font, pageText, px + (w - font.width(pageText)) / 2, footTop + 3, t.textMuted(), false);

		if (hoverStack != null) g.setTooltipForNextFrame(font, hoverStack, mx, my);
	}

	private static void arrow(GuiGraphicsExtractor g, Font font, String s, int x, int y, boolean enabled, int mx, int my, Theme t) {
		boolean hot = enabled && mx >= x && mx < x + 14 && my >= y && my < y + 12;
		Draw.box(g, x, y, 14, 12, hot ? t.widgetHover() : t.widget(), hot ? t.accent() : t.border());
		g.text(font, s, x + (14 - font.width(s)) / 2 + 1, y + 2, enabled ? t.text() : t.textDisabled(), false);
	}

	private static int rarityColor(RepoItems.Item item) {
		return switch (item.rarity()) {
			case COMMON -> 0xFFFFFFFF;
			case UNCOMMON -> 0xFF55FF55;
			case RARE -> 0xFF5555FF;
			case EPIC -> 0xFFAA00AA;
			case LEGENDARY -> 0xFFFFAA00;
			case MYTHIC -> 0xFFFF55FF;
			case DIVINE -> 0xFF55FFFF;
			case SPECIAL, VERY_SPECIAL -> 0xFFFF5555;
			default -> 0;
		};
	}
}
