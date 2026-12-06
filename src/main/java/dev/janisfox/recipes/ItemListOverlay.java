package dev.janisfox.recipes;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.repo.Repo;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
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
 * Searchable, paged grid of every SkyBlock item next to a container screen. Hover for the item tooltip (with prices
 * through the normal price tooltip), left click opens the recipe, right click the "Uses" view; R / U do the same on
 * the hovered entry. Drawn directly on the container screen, input comes from Fabric screen events.
 */
final class ItemListOverlay {
	private static final int COLS = 6, CELL = 18, PAD = 4, SEARCH_H = 16, FOOT_H = 14, MAX_ROWS = 12;

	private static AbstractContainerScreen<?> screenOf;
	private static final StringBuilder QUERY = new StringBuilder();
	private static String lastQuery = "";
	private static boolean typing;
	private static int page;
	private static String builtFor = null;
	private static int builtCount = -1;
	private static List<RepoItems.Item> results = List.of();

	// layout of the current frame
	private static boolean shown;
	private static int px, py, rows;
	private static RepoItems.Item hoveredItem;

	private ItemListOverlay() {}

	static void init() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (screen != screenOf) return;
			render(screen, g, mx, my);
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			screenOf = container;
			typing = false;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!active() || !shown) return true;
				double mx = event.x(), my = event.y();
				if (!inside(mx, my)) {
					typing = false;
					return true;
				}
				click(mx, my, event.button());
				return false;
			});
			ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, dx, dy) -> {
				if (!active() || !shown || !inside(mx, my)) return true;
				page = Math.clamp(page - (int) Math.signum(dy), 0, lastPage());
				return false;
			});
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!active()) return true;
				if (typing) {
					int key = event.key();
					if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) typing = false;
					else if (key == GLFW.GLFW_KEY_BACKSPACE && !QUERY.isEmpty()) {
						QUERY.setLength(QUERY.length() - 1);
						page = 0;
					}
					return false; // swallow while typing: no inventory hotkeys
				}
				RepoItems.Item target = hoveredItem;
				if (target != null && shown && RecipesModule.RECIPE_KEY.matches(event)) {
					RecipeScreen.open(target.id(), false);
					return false;
				}
				if (target != null && shown && RecipesModule.USES_KEY.matches(event)) {
					RecipeScreen.open(target.id(), true);
					return false;
				}
				return true;
			});
			ScreenKeyboardEvents.allowCharType(screen).register((s, event) -> {
				if (!active() || !typing) return true;
				if (event.isAllowedChatCharacter() && QUERY.length() < 60) {
					QUERY.append(event.codepointAsString());
					page = 0;
				}
				return false;
			});
			ScreenEvents.remove(screen).register(s -> {
				if (screenOf == container) {
					screenOf = null;
					typing = false;
					shown = false;
					hoveredItem = null;
				}
			});
		});
	}

	/** True while a typed key must not reach other handlers (used by the R / U keys of containers). */
	static boolean isTyping() {
		return typing && screenOf != null;
	}

	private static boolean active() {
		return RecipesModule.ITEM_LIST.isEnabled() && SkyBlock.inSkyBlock() && screenOf != null && Repo.ready();
	}

	private static int width() {
		return COLS * CELL + PAD * 2;
	}

	private static int lastPage() {
		return Math.max(0, (results.size() - 1) / Math.max(1, COLS * rows));
	}

	private static boolean inside(double mx, double my) {
		return mx >= px && mx < px + width() && my >= py && my < py + height();
	}

	private static int height() {
		return PAD + SEARCH_H + PAD + rows * CELL + PAD + FOOT_H + PAD;
	}

	private static void click(double mx, double my, int button) {
		int gridTop = py + PAD + SEARCH_H + PAD;
		if (my < gridTop) {
			typing = button == 0 || button == 1;
			if (button == 1) {
				QUERY.setLength(0);
				page = 0;
			}
			return;
		}
		typing = false;
		int footTop = gridTop + rows * CELL + PAD;
		if (my >= footTop) {
			if (mx < px + PAD + 24) page = Math.max(0, page - 1);
			else if (mx >= px + width() - PAD - 24) page = Math.min(lastPage(), page + 1);
			return;
		}
		RepoItems.Item item = itemAt(mx, my, gridTop);
		if (item != null) RecipeScreen.open(item.id(), button == 1);
	}

	private static RepoItems.Item itemAt(double mx, double my, int gridTop) {
		int col = (int) Math.floor((mx - (px + PAD)) / CELL);
		int row = (int) Math.floor((my - gridTop) / CELL);
		if (col < 0 || col >= COLS || row < 0 || row >= rows) return null;
		int index = page * COLS * rows + row * COLS + col;
		return index < results.size() ? results.get(index) : null;
	}

	private static void refresh() {
		String q = QUERY.toString();
		int count = RepoItems.count();
		if (q.equals(builtFor) && count == builtCount) return;
		builtFor = q;
		builtCount = count;
		lastQuery = q;
		results = RecipeItems.search(q, 3000);
		page = Math.min(page, lastPage());
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		shown = false;
		hoveredItem = null;
		if (!active()) return;
		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
		rows = Math.clamp((sh - 60) / CELL, 3, MAX_ROWS);
		int w = width();
		int right = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 6;
		int leftX = ContainerHooks.left(screen) - 6 - w;
		if (right + w <= sw) px = right;
		else if (leftX >= 0) px = leftX;
		else return;
		py = Math.max(2, (sh - height()) / 2);
		shown = true;
		refresh();

		Theme t = Theme.current;
		Font font = mc.font;
		Draw.box(g, px, py, w, height(), t.panel(), t.border());
		// search field
		int sx = px + PAD, sy = py + PAD, sw2 = w - PAD * 2;
		Draw.box(g, sx, sy, sw2, SEARCH_H, t.widget(), typing ? t.accent() : t.border());
		String text = QUERY.isEmpty() && !typing ? "Search items (@rarity #type ~lore)" : QUERY + (typing && (System.currentTimeMillis() / 500) % 2 == 0 ? "_" : "");
		String fitted = font.plainSubstrByWidth(text, sw2 - 6);
		g.text(font, fitted, sx + 3, sy + 4, QUERY.isEmpty() && !typing ? t.textDisabled() : t.text(), false);

		int gridTop = sy + SEARCH_H + PAD;
		ItemStack hoverStack = null;
		int per = COLS * rows;
		for (int i = 0; i < per; i++) {
			int index = page * per + i;
			if (index >= results.size()) break;
			int cx = px + PAD + (i % COLS) * CELL, cy = gridTop + (i / COLS) * CELL;
			boolean hot = mx >= cx && mx < cx + CELL && my >= cy && my < cy + CELL;
			if (hot) Draw.rect(g, cx, cy, CELL, CELL, t.widgetHover());
			ItemStack stack = RecipeItems.stack(results.get(index).id());
			g.item(stack, cx + 1, cy + 1);
			if (hot) {
				hoveredItem = results.get(index);
				hoverStack = stack;
			}
		}
		int footTop = gridTop + rows * CELL + PAD;
		String pageText = results.isEmpty() ? "No items" : (page + 1) + "/" + (lastPage() + 1) + "  (" + results.size() + ")";
		g.text(font, "<", px + PAD + 8, footTop + 3, page > 0 ? t.text() : t.textDisabled(), false);
		g.text(font, ">", px + w - PAD - 14, footTop + 3, page < lastPage() ? t.text() : t.textDisabled(), false);
		g.text(font, pageText, px + (w - font.width(pageText)) / 2, footTop + 3, t.textMuted(), false);
		if (hoverStack != null) g.setTooltipForNextFrame(font, hoverStack, mx, my);
	}

	static String lastQuery() {
		return lastQuery;
	}
}
