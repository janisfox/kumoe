package dev.janisfox.polish;

import java.util.EnumSet;
import java.util.Set;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig.ThemeChoice;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudManager.Density;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Card;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.Toggle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Setup shown on the first launch (and with {@code /kumoe setup}). Four short steps: what you play, how much you want
 * on screen (plus theme), optional texture packs, done. The HUD is arranged automatically from the answers, so nothing has to be positioned by
 * hand; the HUD editor is one click away for anyone who wants to.
 */
public final class FirstRunScreen extends UIScreen {
	private int step;
	private final Set<FirstRun.Interest> interests = EnumSet.noneOf(FirstRun.Interest.class);
	private Density density = Density.BALANCED;
	private FirstRun.Preset preset = FirstRun.Preset.DEFAULT;
	private ThemeChoice theme = CoreSettings.THEME.get();
	private boolean applied;

	public FirstRunScreen(Screen parent) {
		super(Component.literal("Kumoe setup"), parent);
		FirstRun.Interest here = FirstRun.Interest.forIsland(SkyBlock.island());
		if (here != null) interests.add(here);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(240, width), 360);
		Panel panel = new Panel(switch (step) {
			case 0 -> "Welcome to Kumoe  ·  1 / 4";
			case 1 -> "Your HUD  ·  2 / 4";
			case 2 -> "Texture packs  ·  3 / 4";
			default -> "All set  ·  4 / 4";
		}).width(panelW);
		switch (step) {
			case 0 -> interestsStep(panel, panelW);
			case 1 -> hudStep(panel, panelW);
			case 2 -> packsStep(panel, panelW);
			default -> doneStep(panel, panelW);
		}
		return panel;
	}

	private void interestsStep(Panel panel, int panelW) {
		panel.add(new Label("§7What do you play? Pick any. Kumoe shows the matching widgets and arranges them for you.")
			.wrap(panelW - 16).fill());
		FirstRun.Interest[] all = FirstRun.Interest.values();
		int cols = panelW >= 300 ? 2 : 1;
		Box grid = Box.column().gap(3).height(Math.min(height - 110, (all.length + cols - 1) / cols * (Card.HEIGHT + 3))).scrollable();
		for (int i = 0; i < all.length; i += cols) {
			Box row = Box.row().gap(3);
			for (int j = i; j < Math.min(all.length, i + cols); j++) {
				FirstRun.Interest it = all[j];
				boolean on = interests.contains(it);
				row.add(new Card(new ItemStack(it.icon), it.label, it.blurb, () -> on ? "✔" : "", () -> {
					if (!interests.remove(it)) interests.add(it);
					rebuild();
				}).marked(on).fill());
			}
			grid.add(row.fill());
		}
		panel.add(grid.fill());
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("Skip setup", b -> {
				FirstRun.finish();
				onClose();
			}).fill(),
			new Button(interests.isEmpty() ? "Next (nothing picked)" : "Next  ›", b -> {
				step = 1;
				rebuild();
			}).accent().fill()).fill());
	}

	private void hudStep(Panel panel, int panelW) {
		panel.add(new Label("§7How much should be on screen? You can change single widgets later.").wrap(panelW - 16).fill());
		for (Density d : Density.values()) {
			panel.add(new Button((d == density ? "● " : "○ ") + d.label, b -> {
				density = d;
				rebuild();
			}).fill());
			panel.add(new Label("§8" + d.blurb).wrap(panelW - 16).fill());
		}
		panel.add(Spacer.divider().fill(), new Label("Theme").fill());
		Box themes = Box.row().gap(4);
		for (ThemeChoice choice : ThemeChoice.values()) {
			themes.add(new Button((choice == theme ? "● " : "○ ") + choice.displayName(), b -> {
				theme = choice;
				FirstRun.applyTheme(choice);
				rebuild();
			}).fill());
		}
		panel.add(themes.fill());
		panel.add(Box.row().gap(4).add(
			new Toggle("Alert sounds", CoreSettings.ALERT_SOUNDS.get(), CoreSettings.ALERT_SOUNDS::set).fill(),
			new Button("Features: " + preset.label, b -> {
				preset = FirstRun.Preset.values()[(preset.ordinal() + 1) % FirstRun.Preset.values().length];
				rebuild();
			}).tooltip(preset.blurb).fill()).fill());
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("‹  Back", b -> {
				step = 0;
				rebuild();
			}).fill(),
			new Button("Apply  ›", b -> {
				apply();
				step = 2;
				rebuild();
			}).accent().fill()).fill());
	}

	private void packsStep(Panel panel, int panelW) {
		panel.add(new Label("§7Optional: grab a SkyBlock texture pack. Click one to download and switch it on.")
			.wrap(panelW - 16).fill());
		panel.add(TexturePackScreen.list(this, panelW, height - 110));
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("‹  Back", b -> {
				step = 1;
				rebuild();
			}).fill(),
			new Button("Next  ›", b -> {
				step = 3;
				rebuild();
			}).accent().fill()).fill());
	}

	private void doneStep(Panel panel, int panelW) {
		panel.add(new Label("§aYour HUD is ready.").fill(),
			new Label("§7Widgets stack themselves in lists: what you're doing on the left, info on the right, timers at the top. "
				+ "They only appear where they're useful and never overlap.").wrap(panelW - 16).fill(),
			Spacer.divider().fill(),
			new Label(Component.literal("Right Shift").withColor(Theme.current.accent())
				.append(Component.literal(" or ").withColor(Theme.current.textMuted()))
				.append(Component.literal("/km").withColor(Theme.current.accent()))
				.append(Component.literal(" opens the menu.").withColor(Theme.current.textMuted()))).fill(),
			new Label(Component.literal("/km hud").withColor(Theme.current.accent())
				.append(Component.literal(" edits the HUD, ").withColor(Theme.current.textMuted()))
				.append(Component.literal("/km pv").withColor(Theme.current.accent()))
				.append(Component.literal(" opens profiles.").withColor(Theme.current.textMuted()))).fill(),
			Spacer.divider().fill(),
			Box.row().gap(4).add(
				new Button("Fine-tune HUD", b -> {
					FirstRun.finish();
					Minecraft.getInstance().gui.setScreen(new HudEditorScreen(null));
				}).fill(),
				new Button("Start playing", b -> onClose()).accent().fill()).fill());
	}

	private void apply() {
		if (applied) return;
		applied = true;
		FirstRun.apply(preset);
		FirstRun.applyHud(interests, density);
	}

	private void rebuild() {
		if (Minecraft.getInstance().gui.screen() == this) {
			setFocus(null);
			root = build();
		}
	}

	@Override
	public void onClose() {
		boolean wasDone = step == 3;
		FirstRun.finish();
		super.onClose();
		if (wasDone) Notify.toast("Kumoe is ready", "Right Shift opens the menu.");
	}

	@Override
	public void removed() {
		HudManager.save();
	}
}
