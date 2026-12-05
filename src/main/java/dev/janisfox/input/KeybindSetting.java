package dev.janisfox.input;

import java.util.Locale;

import org.lwjgl.glfw.GLFW;

import com.google.gson.JsonElement;
import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.Kumoe;
import dev.janisfox.config.AbstractSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.util.CommandSender;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * A rebindable key of a Kumoe feature. It is a normal Minecraft key mapping (so it also shows in the vanilla Controls
 * screen, under "Kumoe") and is listed on the "Keybinds" page of the Kumoe settings, where the player clicks it and
 * presses a key (Backspace or right click unbinds it). A key can be left unbound; an unbound key never fires.
 *
 * <pre>{@code
 * static final KeybindSetting WARP = Settings.register(new KeybindSetting("warp_hub", "Warp to hub", GLFW.GLFW_KEY_UNKNOWN)
 *     .description("Sends /warp hub."));
 *
 * WARP.onPress(() -> CommandSender.send("/warp hub"));          // in-game key press, runs as a player trigger
 * if (WARP.matches(keyEvent)) { ... }                            // inside a screen's key handler
 * }</pre>
 *
 * The value is stored by Minecraft in {@code options.txt}; this setting itself saves nothing in the Kumoe config.
 */
public final class KeybindSetting extends AbstractSetting<Void, KeybindSetting> {
	/** Controls category of every Kumoe key. */
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Kumoe.id("main"));
	private static final String PREFIX = "key.kumoe.";

	private final KeyMapping mapping;

	/**
	 * @param key        short name, lower-case letters, digits and {@code _}; the key mapping is {@code key.kumoe.<key>}
	 *                   (add that translation key to the lang file for a nice name in the Controls screen)
	 * @param name       label on the Keybinds page
	 * @param defaultKey GLFW key code, or {@link GLFW#GLFW_KEY_UNKNOWN} for unbound by default
	 */
	public KeybindSetting(String key, String name, int defaultKey) {
		super("keybind." + key.toLowerCase(Locale.ROOT), Category.KEYBINDS, name, null);
		this.mapping = KeyMappingHelper.registerKeyMapping(new KeyMapping(PREFIX + key.toLowerCase(Locale.ROOT), defaultKey, CATEGORY));
	}

	public KeyMapping mapping() {
		return mapping;
	}

	public boolean isBound() {
		return !mapping.isUnbound();
	}

	/** True if the key is bound and is the key of {@code event} (an unbound key never matches). */
	public boolean matches(KeyEvent event) {
		return !mapping.isUnbound() && mapping.matches(event);
	}

	/**
	 * Runs {@code action} on the client thread each time the key is pressed in-game (no screen open), as one player
	 * trigger: {@code CommandSender.send} is allowed inside it. Use {@link #matches} for keys pressed inside screens.
	 */
	public KeybindSetting onPress(Runnable action) {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (mapping.consumeClick()) {
				if (mc.gui.screen() == null && mc.player != null) CommandSender.trigger(action);
			}
		});
		return this;
	}

	/** Binds {@code key} (or unbinds with {@link InputConstants#UNKNOWN}) and saves the options. */
	public void bind(InputConstants.Key key) {
		mapping.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	public void unbind() {
		bind(InputConstants.UNKNOWN);
	}

	/** Name of the current key for display, {@code None} when unbound. */
	public Component keyName() {
		return mapping.isUnbound() ? Component.literal("None") : mapping.getTranslatedKeyMessage();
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
		KeyBox box = new KeyBox(this);
		Box row = Box.row().gap(4).add(new Label(name()).fill(), box);
		if (!description().isEmpty()) row.tooltip(description());
		return row;
	}

	/** Button-like field: click, press a key. */
	private static final class KeyBox extends UIComponent<KeyBox> {
		private final KeybindSetting setting;
		private final Anim hover = new Anim(0);

		KeyBox(KeybindSetting setting) {
			this.setting = setting;
			this.width = 84;
			this.height = 18;
		}

		@Override
		public boolean isFocusable() {
			return true;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button == 1) {
				setting.unbind();
				Sounds.click();
				return true;
			}
			if (button == 0) Sounds.click();
			return button == 0;
		}

		@Override
		public boolean keyPressed(KeyEvent event) {
			if (!focused) return false;
			if (event.key() == GLFW.GLFW_KEY_BACKSPACE || event.key() == GLFW.GLFW_KEY_DELETE) setting.unbind();
			else setting.bind(InputConstants.getKey(event));
			if (Minecraft.getInstance().gui.screen() instanceof UIScreen screen) screen.setFocus(null);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			float h = hover.target(hovered || focused ? 1 : 0).get();
			int fill = Colors.lerp(t.widget(), t.widgetHover(), h);
			int border = focused ? t.accent() : Colors.lerp(t.border(), t.accent(), h);
			Draw.roundedRect(g, x, y, width, height, border);
			Draw.roundedRect(g, x + 1, y + 1, width - 2, height - 2, fill);
			Component label = focused ? Component.literal("> press a key <") : setting.keyName();
			int color = focused ? t.accent() : setting.isBound() ? t.text() : t.textMuted();
			g.centeredText(font(), label, x + width / 2, y + (height - font().lineHeight) / 2 + 1, color);
		}
	}
}
