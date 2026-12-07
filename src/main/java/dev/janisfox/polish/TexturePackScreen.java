package dev.janisfox.polish;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.polish.TexturePacks.Need;
import dev.janisfox.polish.TexturePacks.Pack;
import dev.janisfox.polish.TexturePacks.Release;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Card;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Quick download of popular SkyBlock texture packs ({@link TexturePacks}). Opened from the setup, General settings or
 * {@code /kumoe packs}. Clicking a card downloads and switches the pack on, toggles it, or opens the page of the
 * helper mod it still needs.
 */
public final class TexturePackScreen extends UIScreen {
	public TexturePackScreen(Screen parent) {
		super(Component.literal("Texture packs"), parent);
		TexturePacks.refresh();
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(240, width), 360);
		return new Panel("Texture packs").width(panelW).add(
			intro(panelW),
			list(this, panelW, height - 110),
			Spacer.divider().fill(),
			new Button("Done", b -> onClose()).accent().fill());
	}

	static Label intro(int panelW) {
		return new Label("§7Click a pack to download and switch it on. Click again to switch it off. "
			+ "Packs marked \"Needs ...\" only work with that mod installed.").wrap(panelW - 16).fill();
	}

	/** Scrollable grid of pack cards, shared with the setup screen. */
	static Box list(Screen screen, int panelW, int maxHeight) {
		TexturePacks.refresh();
		int cols = panelW >= 300 ? 2 : 1;
		List<Pack> packs = TexturePacks.PACKS;
		int rows = (packs.size() + cols - 1) / cols;
		Box grid = Box.column().gap(3).height(Math.max(Card.HEIGHT, Math.min(maxHeight, rows * (Card.HEIGHT + 3)))).scrollable();
		for (int i = 0; i < packs.size(); i += cols) {
			Box row = Box.row().gap(3);
			for (int j = i; j < i + cols; j++) {
				row.add(j < packs.size() ? card(screen, packs.get(j)).fill() : new Spacer(0, Card.HEIGHT).fill());
			}
			grid.add(row.fill());
		}
		return grid.fill();
	}

	private static Card card(Screen screen, Pack pack) {
		return new Card(new ItemStack(pack.icon()), pack.name(), pack.blurb(), () -> meta(pack), () -> click(screen, pack))
			.tooltip(() -> tooltip(pack));
	}

	private static String meta(Pack pack) {
		Need need = pack.missing();
		return switch (TexturePacks.state(pack)) {
			case LOADING -> "...";
			case FAILED -> "§cRetry";
			case DOWNLOADING -> "Downloading...";
			case ENABLED -> "§a✔ On";
			case INSTALLED -> "Off";
			case READY -> need != null ? "§eNeeds " + need.label() : "Get · " + TexturePacks.size(TexturePacks.release(pack).size());
		};
	}

	private static List<Component> tooltip(Pack pack) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(pack.name()));
		lines.add(Component.literal("§7" + pack.blurb()));
		Release r = TexturePacks.release(pack);
		if (r != null) {
			lines.add(Component.literal("§8Version " + r.version() + " from Modrinth"));
			if (r.forVersion() != null) lines.add(Component.literal("§eMade for Minecraft " + r.forVersion() + ", may not fully work."));
		}
		String error = TexturePacks.error(pack);
		if (error != null) lines.add(Component.literal("§c" + error + ". Click to retry."));
		Need need = pack.missing();
		if (need != null && r != null && TexturePacks.state(pack) == TexturePacks.State.READY) {
			lines.add(Component.literal("§eNeeds the " + need.label() + " mod. Click to open its page."));
		}
		return lines;
	}

	private static void click(Screen screen, Pack pack) {
		switch (TexturePacks.state(pack)) {
			case FAILED -> TexturePacks.refresh();
			case READY -> {
				Need need = pack.missing();
				if (need != null) ConfirmLinkScreen.confirmLinkNow(screen, need.url(), true);
				else TexturePacks.install(pack);
			}
			case INSTALLED -> TexturePacks.enable(pack);
			case ENABLED -> TexturePacks.disable(pack);
			default -> {}
		}
	}

	/** Opens this screen on top of the current one. */
	static void open() {
		Minecraft mc = Minecraft.getInstance();
		dev.janisfox.KumoeClient.openScreen(new TexturePackScreen(mc.gui.screen()));
	}
}
