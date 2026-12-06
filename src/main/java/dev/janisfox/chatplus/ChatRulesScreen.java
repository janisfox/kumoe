package dev.janisfox.chatplus;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.ui.Box;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.ui.widget.Toggle;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Editor for {@link ChatRules}: a list of rules, and a form for the selected one. Changes save when you press Done / Back. */
public final class ChatRulesScreen extends UIScreen {
	private final List<ChatRules.Rule> rules = ChatRules.load();
	private ChatRules.Rule editing;

	public ChatRulesScreen(Screen parent) {
		super(Component.literal("Chat rules"), parent);
	}

	private void rebuild() {
		setFocus(null);
		root = build();
	}

	@Override
	public void onClose() {
		ChatRules.save(rules);
		super.onClose();
	}

	@Override
	protected UIComponent<?> build() {
		return editing == null ? list() : form(editing);
	}

	private UIComponent<?> list() {
		Box items = Box.column().gap(3).height(150).scrollable();
		if (rules.isEmpty()) items.add(new Label("§7No rules yet. Add one below."));
		for (ChatRules.Rule r : new ArrayList<>(rules)) {
			Toggle on = new Toggle("", r.enabled, v -> r.enabled = v);
			items.add(Box.row().gap(4).add(
				on,
				new Button(r.name.isBlank() ? "(unnamed)" : r.name, b -> { editing = r; rebuild(); }).fill(),
				new Button("Delete", b -> { rules.remove(r); rebuild(); })));
		}
		return new Panel("Chat rules").width(300).add(
			new Label("§7Match a chat line with a regex, then hide, rewrite, play a sound, show a title or toast.").wrap(280),
			Spacer.divider(),
			items,
			Spacer.divider(),
			Box.row().gap(4).add(
				new Button("Add rule", b -> {
					ChatRules.Rule r = new ChatRules.Rule();
					rules.add(r);
					editing = r;
					rebuild();
				}).fill(),
				new Button("Done", b -> onClose()).accent().fill()));
	}

	private UIComponent<?> form(ChatRules.Rule r) {
		Label status = Label.of(() -> r.regex.isEmpty() ? "§7Enter a regex." : r.validRegex() ? "§aRegex ok." : "§cInvalid regex.");
		return new Panel("Edit rule").width(320).add(
			field("Name", r.name, "rule name", v -> r.name = v),
			field("Regex", r.regex, "e.g. ^You found (.+)!$", v -> { r.regex = v; r.compiled = null; r.compileFailed = false; }),
			status,
			new Toggle("Hide the message", r.hide, v -> r.hide = v),
			field("Replace match", r.replace, "text, $1 for groups", v -> r.replace = v),
			field("Sound", r.sound, "minecraft:entity.experience_orb.pickup", v -> r.sound = v),
			field("Title", r.title, "big text, $1 for groups", v -> r.title = v),
			new Toggle("Show a toast", r.toast, v -> r.toast = v),
			field("Islands", r.islands, "empty = everywhere, e.g. Hub, The Park", v -> r.islands = v),
			Spacer.divider(),
			new Button("Back", b -> { editing = null; rebuild(); }).accent().fill());
	}

	private static UIComponent<?> field(String label, String value, String placeholder, java.util.function.Consumer<String> set) {
		return Box.row().gap(4).add(
			new Label(label).width(80),
			new TextField().placeholder(placeholder).maxLength(200).setText(value).onChange(set).fill());
	}
}
