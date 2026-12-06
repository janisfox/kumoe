package dev.janisfox.inventory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.storage.StorageCache;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Storage overlay and global item search in one screen: every remembered backpack, ender chest page, sack, wardrobe,
 * accessory bag, pets menu, vault and museum page of the current profile in one scrollable list, filtered by a search
 * field (name or SkyBlock id). Data comes from {@link StorageCache}, so a menu appears once it was opened. The button
 * above each group runs the command that opens that menu, as one click = one command.
 */
public final class StorageScreen extends UIScreen {
	private static final int W = 360, LIST_H = 210, COLS = 18;
	private static String lastQuery = "";

	private final TextField search = new TextField().placeholder("Search items in storage...").width(W - 20);
	private final Box list = Box.column().gap(2).scrollable().size(W - 10, LIST_H).padding(2);
	private String built = null;
	private long builtStamp = -1;

	public StorageScreen(Screen parent, String query) {
		super(Component.literal("Storage"), parent);
		search.setText(query == null || query.isEmpty() ? lastQuery : query);
	}

	public static void open(String query) {
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> mc.gui.setScreen(new StorageScreen(null, query)));
	}

	@Override
	protected UIComponent<?> build() {
		built = null;
		Label hint = new Label(() -> Component.literal(menuCount() + " menus remembered. Open a storage menu once to add it."))
			.color(() -> Theme.current.textMuted());
		return new Panel("Storage").padding(8).gap(5).add(search, list, hint);
	}

	private static int menuCount() {
		return StorageCache.menus().size();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		refresh();
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void refresh() {
		String q = search.getText().strip().toLowerCase(Locale.ROOT);
		long stamp = menuCount() * 31L + StorageCache.menus().values().stream().mapToLong(s -> s.time).sum();
		if (q.equals(built) && stamp == builtStamp) return;
		built = q;
		builtStamp = stamp;
		lastQuery = search.getText().strip();
		list.clear();
		list.scrollTo(0);

		Map<String, List<StorageCache.Found>> byMenu = new LinkedHashMap<>();
		for (StorageCache.Found f : StorageCache.find(s -> matches(s, q))) {
			byMenu.computeIfAbsent(f.menu(), k -> new java.util.ArrayList<>()).add(f);
		}
		if (byMenu.isEmpty()) {
			list.add(new Label(menuCount() == 0 ? "Nothing remembered yet." : "No item matches.").color(() -> Theme.current.textMuted()));
			return;
		}
		for (Map.Entry<String, List<StorageCache.Found>> menu : byMenu.entrySet()) {
			List<StorageCache.Found> items = menu.getValue();
			String title = items.get(0).title();
			String age = TextUtil.formatAge(java.time.Duration.ofMillis(Math.max(0, System.currentTimeMillis() - items.get(0).time())));
			String command = commandFor(menu.getKey());
			Button header = new Button(title + "  (" + items.size() + " stacks, " + age + " ago)", b -> {
				if (command != null) CommandSender.trigger(() -> CommandSender.send(command));
			}).size(W - 20, 16);
			if (command != null) header.tooltip("Click to open (" + command + ")");
			list.add(header);
			Box row = null;
			for (int i = 0; i < items.size(); i++) {
				if (i % COLS == 0) {
					row = Box.row().gap(0);
					list.add(row);
				}
				ItemStack stack = items.get(i).stack();
				row.add(new ItemSlot(stack).size(18, 18).background(false));
			}
		}
	}

	private static boolean matches(ItemStack stack, String q) {
		if (q.isEmpty()) return true;
		if (TextUtil.strip(stack.getHoverName().getString()).toLowerCase(Locale.ROOT).contains(q)) return true;
		return SkyBlockItem.idOf(stack).toLowerCase(Locale.ROOT).contains(q.replace(' ', '_'));
	}

	/** The command that opens the menu stored under {@code key}, or null if there isn't a known one. */
	static String commandFor(String key) {
		int i = key.indexOf(':');
		String kind = i < 0 ? key : key.substring(0, i);
		String arg = i < 0 ? "" : key.substring(i + 1);
		return switch (kind) {
			case "enderchest" -> "/ec " + arg;
			case "backpack" -> "/bp " + arg;
			case "wardrobe" -> "/wardrobe";
			case "pets" -> "/pets";
			default -> null;
		};
	}
}
