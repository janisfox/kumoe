package dev.janisfox.polish;

import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Lists the features and settings added since the player last looked. Opened with {@code /kumoe whatsnew}. */
public final class WhatsNewScreen extends UIScreen {
	public WhatsNewScreen(Screen parent) {
		super(Component.literal("What's new"), parent);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(200, width), 340);
		int listH = Math.clamp(height - 130, 30, 220);
		Box list = Box.column().gap(5).height(listH).scrollable();
		var entries = WhatsNew.pending();
		if (entries.isEmpty()) {
			list.add(new Label("§7Nothing new since you last checked.").wrap(panelW - 30).fill());
		}
		String lastCategory = "";
		for (PolishState.NewEntry e : entries) {
			if (!e.category.equals(lastCategory)) {
				lastCategory = e.category;
				list.add(new Label("§d" + e.category).fill());
			}
			list.add(new Label((e.feature ? "§f" : "§7") + e.name + (e.feature ? "" : " §8(option)")).fill());
			if (!e.description.isEmpty()) list.add(new Label("§8" + e.description).wrap(panelW - 30).fill());
		}
		Panel panel = new Panel("What's new in Kumoe " + UpdateChecker.currentVersion()).width(panelW);
		panel.add(list.fill(), Spacer.divider());
		if (!entries.isEmpty()) {
			panel.add(new Button("Turn the new features off", b -> {
				int n = WhatsNew.disablePending();
				b.text(Component.literal(n == 0 ? "Nothing to turn off" : "Turned off " + n));
			}).fill());
		}
		panel.add(new Button("Mark as seen", b -> {
			WhatsNew.markSeen();
			onClose();
		}).accent().fill());
		return panel;
	}
}
