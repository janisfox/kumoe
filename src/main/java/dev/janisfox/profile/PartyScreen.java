package dev.janisfox.profile;

import java.util.List;

import dev.janisfox.KumoeClient;
import dev.janisfox.skyblock.Party;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import net.minecraft.network.chat.Component;

/** {@code /kumoe pv party}: lists the party members (from {@link Party}); clicking one opens their profile. */
public class PartyScreen extends UIScreen {
	public PartyScreen() {
		super(Component.literal("Party profiles"), null);
	}

	@Override
	protected UIComponent<?> build() {
		List<String> members = Party.members();
		Box col = Box.column().gap(3);
		col.add(new Label("Party profiles").color(() -> Theme.current.accent()), Spacer.divider());
		if (!Party.inParty() || members.isEmpty()) {
			col.add(new Label("You are not in a party (run /p list if Kumoe missed it).").color(() -> Theme.current.textMuted()));
		}
		for (String name : members) {
			String label = name.equalsIgnoreCase(Party.leader()) ? name + " (leader)" : name;
			col.add(new Button(label, b -> KumoeClient.openScreen(new ProfileScreen(name))).fill());
		}
		col.add(new Button("Close", b -> onClose()).accent().fill());
		int h = Math.clamp(60 + members.size() * 22, 80, Math.max(80, height - 16));
		return new Panel().layout(UIContainer.Layout.COLUMN).size(Math.clamp(width - 16, 100, 200), h).add(col.fill());
	}
}
