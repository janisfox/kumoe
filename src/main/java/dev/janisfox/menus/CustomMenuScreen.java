package dev.janisfox.menus;

import org.lwjgl.glfw.GLFW;

import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.MenuAccess;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * A Kumoe screen shown in place of a Hypixel chest menu. The {@link ChestMenu} stays the player's open container, so
 * the server keeps updating its slots; the screen redraws from them whenever a slot changes ({@link #refresh}).
 *
 * <p>Rules: the screen only <em>shows</em> the menu. {@link #click} sends exactly one click on one slot, and only from a
 * click or key press of the player; nothing here clicks on its own. "Vanilla view" ({@link #openVanilla}) is always one
 * click away.
 *
 * <p>Deliberately a plain {@link UIScreen}, not a container screen: overlays that other features and mods draw on
 * container screens (slot highlights, side panels) would land on top of this layout.
 */
public abstract class CustomMenuScreen extends UIScreen implements MenuAccess<ChestMenu> {
	/** After a click, wait this long for the server's answer before redrawing (avoids flicker from client prediction). */
	private static final long CLICK_SETTLE_MS = 300;

	protected final ChestMenu menu;
	/** A local menu from {@link MenuPreview}: clicks are only shown, nothing is sent. */
	boolean preview;
	private final ItemStack[] seen;
	private boolean dirty = true;
	private long settleUntil;

	protected CustomMenuScreen(ChestMenu menu, Component title) {
		super(title, null);
		this.menu = menu;
		this.seen = new ItemStack[menu.getRowCount() * 9];
	}

	// ---------------------------------------------------------------- menu access

	@Override
	public ChestMenu getMenu() {
		return menu;
	}

	/** Number of slots of the menu itself (rows x 9), without the player's inventory. */
	public int size() {
		return seen.length;
	}

	public int rows() {
		return menu.getRowCount();
	}

	/** Item in a menu slot; empty for slots out of range. */
	public ItemStack stack(int slot) {
		return slot < 0 || slot >= size() ? ItemStack.EMPTY : menu.getSlot(slot).getItem();
	}

	/** Title without formatting, e.g. {@code Auctions Browser}. */
	public String plainTitle() {
		return TextUtil.strip(getTitle().getString());
	}

	/**
	 * Sends one click on a menu slot, exactly as clicking that slot in the chest screen would. Call it only from the
	 * player's own click or key press, once per input.
	 *
	 * @param button 0 left, 1 right
	 */
	public void click(int slot, int button) {
		if (preview) {
			dev.janisfox.ui.Notify.toast("Preview", "Would click slot " + slot + " (" + MenuItems.name(stack(slot)) + ")");
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		if (mc.gameMode == null || mc.player == null || slot < 0 || slot >= size() || stack(slot).isEmpty()) return;
		mc.gameMode.handleContainerInput(menu.containerId, slot, button, ContainerInput.PICKUP, mc.player);
		settleUntil = System.currentTimeMillis() + CLICK_SETTLE_MS;
		dirty = true;
	}

	/** Switches to the normal chest screen for this menu (and the menus Hypixel opens from it). */
	public void openVanilla() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || preview) return;
		CustomMenus.chooseVanilla();
		mc.gui.setScreen(new ContainerScreen(menu, mc.player.getInventory(), getTitle()));
	}

	/**
	 * Shows this menu in the normal chest screen without remembering a choice, for a menu that turned out not to be
	 * one this screen understands (e.g. a Bazaar product page behind a title that looked like a category).
	 */
	protected void handBack() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || preview || mc.gui.screen() != this) return;
		mc.gui.setScreen(new ContainerScreen(menu, mc.player.getInventory(), getTitle()));
	}

	// ---------------------------------------------------------------- content

	@Override
	protected final UIComponent<?> build() {
		UIComponent<?> root = buildLayout();
		snapshot();
		dirty = false;
		Safe.run("custom menu " + plainTitle(), this::refresh);
		return root;
	}

	/** Builds the fixed part of the screen; called on open and resize. {@link #refresh} fills it afterwards. */
	protected abstract UIComponent<?> buildLayout();

	/** Reads the menu's items into the components. Called after {@link #buildLayout} and whenever a slot changes. */
	protected abstract void refresh();

	/** Asks for a {@link #refresh} before the next frame, e.g. after a local filter changed. */
	public void markDirty() {
		dirty = true;
	}

	private boolean snapshot() {
		boolean changed = false;
		for (int i = 0; i < seen.length; i++) {
			ItemStack s = menu.getSlot(i).getItem();
			if (s != seen[i]) {
				seen[i] = s;
				changed = true;
			}
		}
		return changed;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (snapshot()) dirty = true;
		if (dirty && System.currentTimeMillis() >= settleUntil) {
			dirty = false;
			Safe.run("custom menu " + plainTitle(), this::refresh);
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	// ---------------------------------------------------------------- input and lifecycle

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (getFocus() == null && minecraft != null) {
			if (minecraft.options.keyInventory.matches(event)) {
				onClose();
				return true;
			}
			if (onMenuKey(event)) return true;
		}
		return super.keyPressed(event);
	}

	/** Keys while no text field is focused (one key press may send at most one {@link #click}). */
	protected boolean onMenuKey(KeyEvent event) {
		return false;
	}

	protected static boolean isKey(KeyEvent event, int key) {
		return event.key() == key && (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT)) == 0;
	}

	@Override
	public void tick() {
		super.tick();
		var player = Minecraft.getInstance().player;
		if (player != null && !preview && (!player.isAlive() || player.isRemoved())) player.closeContainer();
	}

	/** Closes the menu on the server too, like closing the chest screen. */
	@Override
	public void onClose() {
		var player = Minecraft.getInstance().player;
		if (player != null && !preview) player.closeContainer();
		else Minecraft.getInstance().gui.setScreen(null);
	}

	@Override
	public void removed() {
		var player = Minecraft.getInstance().player;
		if (player != null) menu.removed(player);
	}

	@Override
	public boolean isInGameUi() {
		return true;
	}

	/** Vanilla closes container screens in a portal (and the container with them); keep the menu and screen together. */
	@Override
	public boolean isAllowedInPortal() {
		return true;
	}
}
