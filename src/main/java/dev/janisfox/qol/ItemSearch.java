package dev.janisfox.qol;

import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * The one search bar of container screens. It searches the item viewer (when that is shown) and highlights matching
 * items in the open inventory: slots whose name or lore contains the query get an accent outline, the others are dimmed.
 *
 * <p>While the item viewer is shown, typing only filters the viewer; a double click on the bar toggles the inventory
 * highlight as well (the bar gets an accent frame). Without the item viewer the bar always highlights.
 *
 * <p>The viewer decides where the bar goes ({@link #setPlacement}); otherwise it sits at the bottom center of the screen,
 * or to the right of the container when that would overlap it. Key and mouse handlers are registered before any other
 * container handler (in {@code BEFORE_INIT}), so while the bar is focused every key, including Ctrl+A / C / V / X and
 * the inventory hotkeys (E, Q, number keys), goes to the bar.
 */
public final class ItemSearch {
	public static final Feature SEARCH = Features.register(new Feature("qol.item_search", Category.QOL, "Item search bar")
		.description("A search bar on container screens. It searches the item viewer and, without the viewer (or after a "
			+ "double click on the bar), highlights matching items in the inventory."));

	public static final int FIELD_H = 16;
	private static final int DEFAULT_W = 180;
	private static final long DOUBLE_CLICK_MS = 350;

	/** Where the bar goes on a screen: {x, y, width}, or null for the default spot. */
	@FunctionalInterface
	public interface Placement {
		int[] place(AbstractContainerScreen<?> screen);
	}

	private static Placement placement = s -> null;
	private static BooleanSupplier viewerShown = () -> false;

	private static String lastQuery = "";
	private static int version;
	private static boolean highlightMode;
	private static long lastClick;
	private static SearchField field;
	private static AbstractContainerScreen<?> screenOf;
	private static boolean[] matches = new boolean[0];
	private static boolean active;
	private static String lowerQuery = "";

	private ItemSearch() {}

	/** The item viewer places the bar next to itself. */
	public static void setPlacement(Placement p) {
		placement = p;
	}

	/** True while the item viewer is on the current screen; the bar then only highlights after a double click. */
	public static void setViewer(BooleanSupplier shown) {
		viewerShown = shown;
	}

	/** Current query as typed. */
	public static String query() {
		return lastQuery;
	}

	/** Changes whenever the query changes. */
	public static int version() {
		return version;
	}

	/** True while the search bar has keyboard focus (other key handlers must stay quiet). */
	public static boolean isTyping() {
		return field != null && field.isFocused() && screenOf != null;
	}

	/** True if the bar is shown on container screens at all. */
	private static boolean enabled() {
		return SEARCH.isEnabled() || viewerShown.getAsBoolean();
	}

	private static boolean highlights() {
		return !viewerShown.getAsBoolean() ? SEARCH.isEnabled() : highlightMode;
	}

	public static void init() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (screen != screenOf || field == null || !enabled()) return;
			position(screen);
			render(g, mx, my);
		});
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!active || screen != screenOf || slot.index < 0 || slot.index >= matches.length || !slot.hasItem()) return;
			Theme t = Theme.current;
			if (matches[slot.index]) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, t.accent());
			else Draw.rect(g, slot.x, slot.y, 16, 16, (t.background() & 0xFFFFFF) | 0xB4000000);
		});

		// BEFORE_INIT: these handlers must run before every other container key / mouse handler.
		ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			boolean wasFocused = screenOf == container && field != null && field.isFocused();
			screenOf = container;
			field = new SearchField();
			field.size(DEFAULT_W, FIELD_H).placeholder("Search items...").maxLength(60).setText(lastQuery);
			field.onChange(q -> {
				lastQuery = q;
				version++;
				rebuild();
			});
			field.onSubmit(q -> field.focus(false));
			if (wasFocused) field.focus(true);
			rebuild();

			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (field == null || !enabled()) return true;
				if (field.contains(event.x(), event.y())) {
					long now = System.currentTimeMillis();
					if (event.button() == 0 && now - lastClick < DOUBLE_CLICK_MS && viewerShown.getAsBoolean()) {
						highlightMode = !highlightMode;
						rebuild();
						now = 0; // a third click starts a new double click
					}
					lastClick = now;
					if (event.button() == 1) field.setText("");
					field.focus(true);
					field.mouseClicked(event.x(), event.y(), event.button());
					return false;
				}
				field.focus(false);
				return true;
			});
			ScreenMouseEvents.allowMouseDrag(screen).register((s, event, dx, dy) -> {
				if (field != null && field.isFocused() && event.button() == 0) {
					field.onDrag(event.x(), event.y(), 0, dx, dy);
					return false;
				}
				return true;
			});
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!isTyping()) return true;
				if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
					field.focus(false);
					return false;
				}
				field.keyPressed(event);
				return false; // swallow everything: no E / Q / number-key hotkeys while typing
			});
			ScreenKeyboardEvents.allowCharType(screen).register((s, event) -> {
				if (!isTyping()) return true;
				field.charTyped(event);
				return false;
			});
			ScreenEvents.remove(screen).register(s -> {
				if (screenOf == container) {
					screenOf = null;
					field = null;
					active = false;
				}
			});
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (screenOf != null && mc.gui.screen() == screenOf) rebuild();
		});
	}

	private static void render(GuiGraphicsExtractor g, int mx, int my) {
		Theme t = Theme.current;
		boolean frame = viewerShown.getAsBoolean() && highlightMode;
		int x = field.getX(), y = field.getY(), w = field.getWidth();
		if (frame) Draw.border(g, x - 1, y - 1, w + 2, FIELD_H + 2, t.accent());
		field.visible(true);
		field.render(g, mx, my, 0f);
		if (frame && field.getText().isEmpty() && !field.isFocused()) {
			String hint = "highlight on";
			var font = Minecraft.getInstance().font;
			g.text(font, hint, x + w - font.width(hint) - 4, y + (FIELD_H - font.lineHeight) / 2 + 1, t.accent(), false);
		}
		if (field.contains(mx, my) && !field.isFocused() && viewerShown.getAsBoolean()) {
			g.setTooltipForNextFrame(List.of(
				Component.literal("Search the item viewer").getVisualOrderText(),
				Component.literal("§7Double click: " + (highlightMode ? "stop highlighting" : "also highlight")
					+ " items in this inventory").getVisualOrderText(),
				Component.literal("§7Right click: clear").getVisualOrderText()), mx, my);
		}
	}

	private static void position(AbstractContainerScreen<?> screen) {
		int[] p = placement.place(screen);
		if (p == null) p = defaultPlace(screen);
		if (field.getWidth() != p[2]) field.size(p[2], FIELD_H);
		field.setPosition(p[0], p[1]);
	}

	/** Bottom center of the screen; beside the container's top-right corner if that would overlap the container. */
	private static int[] defaultPlace(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		int sw = mc.getWindow().getGuiScaledWidth(), sh = mc.getWindow().getGuiScaledHeight();
		int w = Math.min(DEFAULT_W, sw - 8);
		int x = (sw - w) / 2, y = sh - FIELD_H - 4;
		int left = ContainerHooks.left(screen), top = ContainerHooks.top(screen);
		int bottom = top + ContainerHooks.imageHeight(screen) + reservedBelow(screen);
		if (y < bottom && x < left + ContainerHooks.imageWidth(screen) && x + w > left) {
			int rx = left + ContainerHooks.imageWidth(screen) + 4;
			w = Math.min(DEFAULT_W, Math.max(60, sw - rx - 4));
			if (rx + w <= sw) return new int[] {rx, top, w};
			return new int[] {Math.max(2, left), Math.max(2, top - FIELD_H - 4), Math.min(w, ContainerHooks.imageWidth(screen))};
		}
		return new int[] {x, y, w};
	}

	/** Space below the container that other UI (the inventory buttons) uses; the search bar keeps clear of it. */
	public static int reservedBelow(AbstractContainerScreen<?> screen) {
		return reservedBelow.applyAsInt(screen);
	}

	private static java.util.function.ToIntFunction<AbstractContainerScreen<?>> reservedBelow = s -> 0;

	public static void setReservedBelow(java.util.function.ToIntFunction<AbstractContainerScreen<?>> f) {
		reservedBelow = f;
	}

	/** Recomputes which slots match the current query. */
	private static void rebuild() {
		if (screenOf == null || !enabled() || !highlights()) {
			active = false;
			return;
		}
		lowerQuery = lastQuery.strip().toLowerCase(Locale.ROOT);
		active = !lowerQuery.isEmpty();
		if (!active) return;
		List<Slot> slots = screenOf.getMenu().slots;
		if (matches.length != slots.size()) matches = new boolean[slots.size()];
		for (int i = 0; i < matches.length; i++) {
			ItemStack stack = slots.get(i).getItem();
			matches[i] = !stack.isEmpty() && matches(stack);
		}
	}

	private static boolean matches(ItemStack stack) {
		if (TextUtil.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(lowerQuery)) return true;
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return false;
		for (var line : lore.lines()) {
			if (TextUtil.strip(line.getString()).toLowerCase(Locale.ROOT).contains(lowerQuery)) return true;
		}
		return false;
	}
}
