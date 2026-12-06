package dev.janisfox.scam;

import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.TextField;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** {@code /kumoe scam}: blacklist, whitelist and the review queue of flagged messages. */
public final class ScamScreen extends UIScreen {
	private enum Tab { REVIEW, BLACK, WHITE }

	private static final int W = 360, LIST_H = 170;

	private Tab tab = Tab.REVIEW;
	private final Box list = Box.column().gap(2).scrollable().size(W, LIST_H).padding(2);
	private final TextField name = new TextField().placeholder("Player name").maxLength(16).width(120);
	private boolean dirty = true;

	public ScamScreen(Screen parent) {
		super(Component.literal("Scam protection"), parent);
	}

	private Button tabButton(Tab t, String label) {
		return new Button(label, b -> {
			tab = t;
			dirty = true;
		}).text(() -> Component.literal(tab == t ? "§l" + label : label)).size(80, 18);
	}

	@Override
	protected UIComponent<?> build() {
		dirty = true;
		Box tabs = Box.row().gap(4).add(tabButton(Tab.REVIEW, "Review"), tabButton(Tab.BLACK, "Blacklist"), tabButton(Tab.WHITE, "Whitelist"));
		Box add = Box.row().gap(4).add(name,
			new Button("Blacklist", b -> addName(true)).size(70, 18),
			new Button("Whitelist", b -> addName(false)).size(70, 18),
			new Button("Clear reviewed", b -> {
				ScamData.clearReviewed();
				dirty = true;
			}).size(90, 18));
		return new Panel("Scam protection").padding(8).gap(5).add(tabs, add, list);
	}

	private void addName(boolean black) {
		String n = name.getText().strip();
		if (!n.matches("\\w{1,16}")) return;
		if (black) ScamData.blacklist(n);
		else ScamData.whitelist(n);
		name.setText("");
		dirty = true;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		if (dirty) {
			dirty = false;
			rebuildList();
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	private void rebuildList() {
		list.clear();
		list.scrollTo(0);
		int muted = Theme.current.textMuted();
		switch (tab) {
			case REVIEW -> {
				var queue = ScamData.queue();
				if (queue.isEmpty()) list.add(new Label("Nothing flagged yet.").color(muted));
				for (int i = queue.size() - 1; i >= 0; i--) {
					ScamData.Flag f = queue.get(i);
					String state = f.verdict.isEmpty() ? "" : f.verdict.equals("safe") ? " [safe]" : " [scam]";
					Label text = new Label(f.player + " (" + f.score + ")" + state + ": " + f.message).wrap(W - 150);
					Box row = Box.row().gap(4).add(text,
						new Button("Safe", b -> verdict(f, "safe")).size(40, 16),
						new Button("Scam", b -> verdict(f, "scam")).size(40, 16),
						new Button("X", b -> {
							ScamData.remove(f);
							dirty = true;
						}).size(18, 16));
					list.add(row);
				}
			}
			case BLACK -> listNames(ScamData.black(), true);
			case WHITE -> listNames(ScamData.white(), false);
		}
	}

	private void verdict(ScamData.Flag f, String v) {
		ScamData.verdict(f, v);
		if (v.equals("scam")) ScamData.blacklist(f.player);
		else if (v.equals("safe")) ScamData.whitelist(f.player);
		dirty = true;
	}

	private void listNames(java.util.List<String> names, boolean black) {
		if (names.isEmpty()) list.add(new Label("Empty.").color(Theme.current.textMuted()));
		for (String n : names) {
			list.add(Box.row().gap(6).add(new Label(n).width(150),
				new Button(black ? "To whitelist" : "To blacklist", b -> {
					if (black) ScamData.whitelist(n);
					else ScamData.blacklist(n);
					dirty = true;
				}).size(90, 16),
				new Button("Remove", b -> {
					ScamData.unlist(n);
					dirty = true;
				}).size(60, 16)));
		}
	}
}
