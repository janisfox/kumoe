package dev.janisfox.screen;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.polish.Lang;
import dev.janisfox.screen.settings.SettingsScreen;

import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.widget.Brand;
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
		Panel panel = new Panel().padding(10).gap(5).width(230).add(
			new Brand(Lang.tr("kumoe.menu.tagline", "a quiet sky over skyblock.")).fill(),
			new Label(Lang.tr("kumoe.menu.description", "Client-side tools for Hypixel SkyBlock: HUD, prices, dungeons, events and more."))
				.color(() -> dev.janisfox.ui.Theme.current.textMuted()).wrap(206).fill(),
			Spacer.divider(),
			new Button(Lang.tr("kumoe.menu.settings", "Settings"), b -> open(new SettingsScreen(this))).fill(),
			new Button(Lang.tr("kumoe.menu.edit_hud", "Edit HUD"), b -> open(new HudEditorScreen(this))).fill(),
			new Button(Lang.tr("kumoe.menu.profile", "My profile"), b -> dev.janisfox.profile.ProfileModule.open(null, dev.janisfox.profile.ProfileScreen.Tab.OVERVIEW))
				.tooltip("Your SkyBlock profile: gear, pets with stats, skills. Needs a Hypixel API key.").fill(),
			new Button(Lang.tr("kumoe.menu.setup", "Setup wizard"), b -> open(new dev.janisfox.polish.FirstRunScreen(this)))
				.tooltip("Pick what you play and let Kumoe arrange the HUD again.").fill()
		);
		if (CoreSettings.DEBUG_MODE.get()) {
			panel.add(new Button(Lang.tr("kumoe.menu.showcase", "UI Showcase"), b -> open(new ShowcaseScreen(this))).fill());
		}
		return panel.add(
			Spacer.divider(),
			new Button(Lang.tr("kumoe.menu.done", "Done"), b -> onClose()).accent().fill(),
			new Label("§8Right Shift · /kumoe · /km").centered().fill()
		);
	}

	private static void open(Screen screen) {
		Minecraft.getInstance().gui.setScreen(screen);
	}
}
