package dev.janisfox.screen;

import dev.janisfox.screen.settings.SettingsScreen;

import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Main hub. Opened with Right Shift or {@code /kumoe} ({@code /km}). */
public class MenuScreen extends UIScreen {
	public MenuScreen(Screen parent) {
		super(Component.literal("Kumoe"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		return new Panel("Kumoe").width(180).add(
			new Label("§7/kumoe · /km").centered().fill(),
			Spacer.divider(),
			new Button("Settings", b -> open(new SettingsScreen(this))).fill(),
			new Button("Edit HUD", b -> open(new HudEditorScreen(this))).fill(),
			new Button("UI Showcase", b -> open(new ShowcaseScreen(this))).fill(),
			Spacer.divider(),
			new Button("Done", b -> onClose()).accent().fill()
		);
	}

	private static void open(Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}
}
