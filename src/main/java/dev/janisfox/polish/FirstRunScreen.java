package dev.janisfox.polish;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig.ThemeChoice;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.Toggle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** One-page setup shown on the first launch (and with {@code /kumoe setup}): theme, sounds and a feature preset. */
public final class FirstRunScreen extends UIScreen {
	private FirstRun.Preset preset = FirstRun.Preset.DEFAULT;
	private ThemeChoice theme = CoreSettings.THEME.get();

	public FirstRunScreen(Screen parent) {
		super(Component.literal("Kumoe setup"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(200, width), 300);
		Panel panel = new Panel("Welcome to Kumoe").width(panelW);
		panel.add(new Label("§7Pick a few basics. Everything can be changed later in the settings.").wrap(panelW - 24).fill(),
			Spacer.divider(), new Label("Theme").fill());
		Box themes = Box.row().gap(4);
		for (ThemeChoice choice : ThemeChoice.values()) {
			themes.add(new Button((choice == theme ? "● " : "○ ") + choice.displayName(), b -> {
				theme = choice;
				FirstRun.applyTheme(choice);
				init();
			}).fill());
		}
		panel.add(themes.fill(), Spacer.divider(), new Label("Features").fill());
		for (FirstRun.Preset p : FirstRun.Preset.values()) {
			panel.add(new Button((p == preset ? "● " : "○ ") + p.label, b -> {
				preset = p;
				init();
			}).fill());
			panel.add(new Label("§8" + p.blurb).wrap(panelW - 24).fill());
		}
		panel.add(Spacer.divider(),
			new Toggle("Alert sounds", CoreSettings.ALERT_SOUNDS.get(), CoreSettings.ALERT_SOUNDS::set).fill(),
			Spacer.divider(),
			new Button("Apply", b -> {
				FirstRun.apply(preset);
				FirstRun.finish();
				onClose();
			}).accent().fill(),
			new Button("Skip", b -> {
				FirstRun.finish();
				onClose();
			}).fill());
		return panel;
	}

	@Override
	public void onClose() {
		FirstRun.finish();
		super.onClose();
	}
}
