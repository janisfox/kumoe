package dev.janisfox.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

import dev.janisfox.feature.Category;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.Box;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * One of an enum's values, shown as a button that cycles on left click (right click goes back). Stored by constant
 * name. Implement {@link Named} on the enum for a nicer label.
 *
 * <pre>{@code
 * enum Mode implements Named { HIDE, COMPACT; public String displayName() { return name().toLowerCase(); } }
 * static final EnumSetting<Mode> MODE = Settings.register(
 *     new EnumSetting<>("chat.mode", Category.CHAT, "Mode", Mode.class, Mode.HIDE));
 * if (MODE.get() == Mode.COMPACT) { ... }
 * }</pre>
 */
public final class EnumSetting<E extends Enum<E>> extends AbstractSetting<E, EnumSetting<E>> {
	private final Class<E> type;

	public EnumSetting(String id, Category category, String name, Class<E> type, E defaultValue) {
		super(id, category, name, defaultValue);
		this.type = type;
	}

	/** Label of a value: {@link Named#displayName()} if implemented, else {@code toString()}. */
	public static String label(Enum<?> value) {
		return value instanceof Named n ? n.displayName() : value.toString();
	}

	private E step(int dir) {
		E[] all = type.getEnumConstants();
		return all[Math.floorMod(get().ordinal() + dir, all.length)];
	}

	@Override
	protected JsonElement toJson(E v) {
		return new JsonPrimitive(v.name());
	}

	@Override
	protected E fromJson(JsonElement json) {
		return Enum.valueOf(type, json.getAsString());
	}

	@Override
	public UIComponent<?> createWidget() {
		int w = 60;
		for (E e : type.getEnumConstants()) w = Math.max(w, Minecraft.getInstance().font.width(label(e)) + 16);
		Button b = new Button(Component.empty(), btn -> set(step(1)))
			.onRightClick(btn -> set(step(-1)))
			.text(() -> Component.literal(label(get())));
		b.width(w);
		Box row = Box.row().gap(4).add(new Label(name()).fill(), b);
		if (!description().isEmpty()) row.tooltip(description());
		return row;
	}
}
