package dev.janisfox.config;

import com.google.gson.JsonElement;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import net.minecraft.network.chat.Component;

/**
 * A button in the settings screen that runs a {@link Runnable}, e.g. "Open waypoint manager" or "Reset tracker".
 * Holds no value and stores nothing.
 *
 * <pre>{@code
 * Settings.register(new ActionSetting("economy.reset", Category.PRICES, "Reset session", "Reset",
 *         () -> TRACKER.reset())
 *     .parent(PURSE_TRACKER));
 * }</pre>
 */
public final class ActionSetting extends AbstractSetting<Void, ActionSetting> {
	private final String buttonText;
	private final Runnable action;
	private boolean confirm;

	/**
	 * @param name       row label
	 * @param buttonText text on the button
	 * @param action     run on click (client thread)
	 */
	public ActionSetting(String id, Category category, String name, String buttonText, Runnable action) {
		super(id, category, name, null);
		this.buttonText = buttonText;
		this.action = action;
	}

	/** Asks for a second click ("Click again") within a few seconds before running, for destructive actions. */
	public ActionSetting confirm() {
		this.confirm = true;
		return this;
	}

	/** Runs the action. */
	public void run() {
		action.run();
	}

	@Override
	protected boolean persistent() {
		return false;
	}

	@Override
	protected JsonElement toJson(Void v) {
		throw new UnsupportedOperationException();
	}

	@Override
	protected Void fromJson(JsonElement json) {
		return null;
	}

	@Override
	public UIComponent<?> createWidget() {
		Button b;
		if (confirm) {
			long[] armedUntil = {0};
			b = new Button(buttonText, btn -> {
				long now = System.currentTimeMillis();
				if (now < armedUntil[0]) {
					armedUntil[0] = 0;
					action.run();
				} else {
					armedUntil[0] = now + 4000;
				}
			});
			b.text(() -> Component.literal(System.currentTimeMillis() < armedUntil[0] ? "Click again" : buttonText));
			var font = net.minecraft.client.Minecraft.getInstance().font;
			b.width(Math.max(font.width(buttonText), font.width("Click again")) + 16);
		} else {
			b = new Button(buttonText, btn -> action.run());
		}
		b.height(18);
		Box row = Box.row().gap(4).add(new Label(name()).fill(), b);
		if (!description().isEmpty()) row.tooltip(description());
		return row;
	}
}
