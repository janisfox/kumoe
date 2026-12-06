package dev.janisfox.qol;

import java.util.List;
import java.util.Locale;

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
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Item highlight search: a small field above every container screen. Slots whose name or lore contains the query
 * (case-insensitive) get an accent outline, the others are dimmed. The last query is remembered for the session.
 * While the field is focused every key and character goes to it, so inventory hotkeys (E, Q, number keys) don't fire.
 */
public final class ItemSearch {
	public static final Feature SEARCH = Features.register(new Feature("qol.item_search", Category.QOL, "Item highlight search")
		.description("Shows a search field above containers (chests, auction house, ...). Matching items are outlined, others dimmed."));

	private static final int FIELD_W = 130, FIELD_H = 16;

	private static String lastQuery = "";
	private static SearchField field;
	private static AbstractContainerScreen<?> screenOf;
	private static boolean[] matches = new boolean[0];
	private static boolean active;
	private static String lowerQuery = "";

	private ItemSearch() {}

	/** True while the search field has keyboard focus (other QoL key handlers must stay quiet). */
	public static boolean isTyping() {
		return field != null && field.isFocused() && screenOf != null;
	}

	private static boolean fieldShown() {
		return field != null;
	}

	public static void init() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!SEARCH.isEnabled() || screen != screenOf || field == null) return;
			position(screen);
			field.visible(true);
			if (fieldShown()) field.render(g, mx, my, 0f);
		});
		ContainerHooks.slotOverlay((screen, slot, g) -> {
			if (!active || screen != screenOf || slot.index < 0 || slot.index >= matches.length || !slot.hasItem()) return;
			Theme t = Theme.current;
			if (matches[slot.index]) Draw.border(g, slot.x - 1, slot.y - 1, 18, 18, t.accent());
			else Draw.rect(g, slot.x, slot.y, 16, 16, (t.background() & 0xFFFFFF) | 0xB4000000);
		});

		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			screenOf = container;
			field = new SearchField();
			field.size(FIELD_W, FIELD_H).placeholder("Search items...").maxLength(40).setText(lastQuery);
			field.onChange(q -> {
				lastQuery = q;
				rebuild();
			});
			field.onSubmit(q -> field.focus(false));
			rebuild();

			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!SEARCH.isEnabled() || field == null) return true;
				boolean inside = fieldShown() && field.contains(event.x(), event.y());
				if (inside) {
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
			if (active && screenOf != null && mc.gui.screen() == screenOf) rebuild();
		});
	}

	private static void position(AbstractContainerScreen<?> screen) {
		int x = ContainerHooks.left(screen);
		int y = Math.max(2, ContainerHooks.top(screen) - FIELD_H - 4);
		field.setPosition(x, y);
	}

	/** Recomputes which slots match the current query. */
	private static void rebuild() {
		if (screenOf == null || !SEARCH.isEnabled()) {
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
