package dev.janisfox.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.feature.Category;
import dev.janisfox.sound.AlertSounds;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Slider;
import dev.janisfox.ui.widget.TextField;

/**
 * The sound of an alert: a vanilla sound id or an {@code .ogg} file from {@code config/kumoe/sounds/}, a volume, and a
 * test button in the settings screen. An empty sound means "no sound". Pass it to {@code Notify} or call
 * {@link #play()} yourself; {@code play} honors the global "Alert sounds" switch.
 *
 * <pre>{@code
 * static final SoundSetting RARE = Settings.register(
 *     new SoundSetting("fishing.rare_sound", Category.FISHING, "Rare catch sound", "block.note_block.bell", 80)
 *         .parent(FEATURE));
 * Notify.title("RARE CATCH", "Lava Flame", RARE);
 * }</pre>
 */
public final class SoundSetting extends AbstractSetting<SoundSetting.Spec, SoundSetting> {
	/**
	 * @param sound  vanilla sound id such as {@code minecraft:entity.experience_orb.pickup} (namespace optional), a file
	 *               name such as {@code ding.ogg}, or empty for silence
	 * @param volume percent, 0 to 100
	 */
	public record Spec(String sound, int volume) {}

	private float pitch = 1f;

	public SoundSetting(String id, Category category, String name, String defaultSound, int defaultVolume) {
		super(id, category, name, new Spec(defaultSound, Math.clamp(defaultVolume, 0, 100)));
	}

	/** Pitch used when playing (default 1, not configurable by the player). */
	public SoundSetting pitch(float pitch) {
		this.pitch = pitch;
		return this;
	}

	public String sound() {
		return get().sound();
	}

	/** Volume from 0 to 1. */
	public float volume() {
		return get().volume() / 100f;
	}

	public float pitch() {
		return pitch;
	}

	/** Plays the sound unless the global "Alert sounds" setting is off; safe to call on the client thread only. */
	public void play() {
		if (!CoreSettings.ALERT_SOUNDS.get()) return;
		playNow();
	}

	/** Plays the sound regardless of the global switch (the test button). */
	public void playNow() {
		if (get().sound().isBlank() || get().volume() <= 0) return;
		AlertSounds.play(get().sound(), volume(), pitch);
	}

	@Override
	protected Spec sanitize(Spec v) {
		if (v == null) return null;
		return new Spec(v.sound() == null ? "" : v.sound().strip(), Math.clamp(v.volume(), 0, 100));
	}

	@Override
	protected JsonElement toJson(Spec v) {
		JsonObject o = new JsonObject();
		o.addProperty("sound", v.sound());
		o.addProperty("volume", v.volume());
		return o;
	}

	@Override
	protected Spec fromJson(JsonElement json) {
		JsonObject o = json.getAsJsonObject();
		return new Spec(o.has("sound") ? o.get("sound").getAsString() : defaultValue().sound(),
			o.has("volume") ? o.get("volume").getAsInt() : defaultValue().volume());
	}

	@Override
	public UIComponent<?> createWidget() {
		TextField field = new TextField().placeholder("sound id or file.ogg (empty = none)").maxLength(120).setText(get().sound());
		field.onChange(text -> set(new Spec(text, get().volume()))).fill();
		Slider volume = new Slider("Volume", 0, 100, 5, get().volume(), v -> set(new Spec(get().sound(), (int) Math.round(v))))
			.format(v -> Math.round(v) + "%");
		volume.fill();
		Button test = new Button("Test", b -> playNow());
		test.height(18);
		Box row = Box.row().gap(4).add(volume, test);
		Box col = Box.column().gap(2).add(new Label(name()).fill(), field, row.fill());
		String hint = description().isEmpty() ? "" : description() + " ";
		col.tooltip(hint + "Vanilla sound id, or an .ogg file in config/kumoe/sounds/.");
		return col;
	}
}
