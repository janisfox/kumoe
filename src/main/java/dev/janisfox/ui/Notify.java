package dev.janisfox.ui;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.Kumoe;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.SoundSetting;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;

/**
 * Ways to tell the player something: stacked toasts (top right), one big centered title alert, and prefixed chat
 * lines. Safe to call from any thread. The optional sound ping is gated by the global
 * {@link CoreSettings#ALERT_SOUNDS "Alert sounds"} setting; the visuals are not.
 *
 * <pre>{@code
 * Notify.toast("Bazaar", "Buy order filled: Enchanted Diamond");
 * Notify.toast("Reminder", "Cake time!", true);          // with sound
 * Notify.title("RARE CATCH", "Lava Flame", true);        // big alert in the middle
 * Notify.chat("Waypoint added.");                        // [Kumoe] Waypoint added.
 * Notify.chat(Component.literal("x").withStyle(ChatFormatting.GREEN));
 * Notify.ping();                                         // sound only
 * }</pre>
 */
public final class Notify {
	private static final int MAX_TOASTS = 5, TOAST_MAX_WIDTH = 170, MARGIN = 6, PAD = 5;
	private static final long TOAST_MS = 4500, TOAST_IN_MS = 180, TOAST_OUT_MS = 450;
	private static final long TITLE_MS = 3000, TITLE_FADE_MS = 300;

	private static final List<Toast> TOASTS = new ArrayList<>();
	private static Title title;

	private Notify() {}

	/** Registers the HUD layer; called once from {@code KumoeClient}. */
	public static void init() {
		HudElementRegistry.addLast(Kumoe.id("notify"), (g, deltaTracker) -> render(g));
	}

	// ---------------------------------------------------------------- API

	public static void toast(String title, String body) {
		toast(Component.literal(title), Component.literal(body), false);
	}

	public static void toast(String title, String body, boolean sound) {
		toast(Component.literal(title), Component.literal(body), sound);
	}

	/** Shows a toast for a few seconds; the body wraps. Oldest toasts are dropped beyond five. */
	public static void toast(Component title, Component body, boolean sound) {
		onMainThread(() -> {
			if (TOASTS.size() >= MAX_TOASTS) TOASTS.removeFirst();
			TOASTS.add(new Toast(title, body));
			if (sound) ping();
		});
	}

	public static void title(String text, String subtitle) {
		title(Component.literal(text), subtitle == null ? Component.empty() : Component.literal(subtitle), false);
	}

	public static void title(String text, String subtitle, boolean sound) {
		title(Component.literal(text), subtitle == null ? Component.empty() : Component.literal(subtitle), sound);
	}

	/** Big centered alert for about three seconds; a new one replaces the current one. */
	public static void title(Component text, Component subtitle, boolean sound) {
		onMainThread(() -> {
			title = new Title(text, subtitle == null ? Component.empty() : subtitle);
			if (sound) ping();
		});
	}

	/** Chat line {@code [Kumoe] text} (client side only, never sent to the server). */
	public static void chat(String text) {
		chat(Component.literal(text).withStyle(ChatFormatting.GRAY), false);
	}

	public static void chat(Component message) {
		chat(message, false);
	}

	public static void chat(Component message, boolean sound) {
		onMainThread(() -> {
			Component line = Component.empty().append(Component.literal("§d[Kumoe] ")).append(message);
			Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(line);
			if (sound) ping();
		});
	}

	// ---------------------------------------------------------------- with a configurable sound

	/** Toast that plays {@code sound} (a {@link SoundSetting}, may be null for silence). */
	public static void toast(String title, String body, SoundSetting sound) {
		toast(Component.literal(title), Component.literal(body), false);
		ping(sound);
	}

	/** Big centered alert that plays {@code sound} (may be null for silence). */
	public static void title(String text, String subtitle, SoundSetting sound) {
		title(Component.literal(text), subtitle == null ? Component.empty() : Component.literal(subtitle), false);
		ping(sound);
	}

	/** Chat line that plays {@code sound} (may be null for silence). */
	public static void chat(Component message, SoundSetting sound) {
		chat(message, false);
		ping(sound);
	}

	/** Plays {@code sound} unless "Alert sounds" is off; a null sound plays nothing. */
	public static void ping(SoundSetting sound) {
		if (sound == null) return;
		onMainThread(sound::play);
	}

	/** Plays the alert sound, unless "Alert sounds" is off. */
	public static void ping() {
		if (!CoreSettings.ALERT_SOUNDS.get()) return;
		onMainThread(() -> Minecraft.getInstance().getSoundManager()
			.play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.4f)));
	}

	private static void onMainThread(Runnable task) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.isSameThread()) task.run();
		else mc.execute(task);
	}

	// ---------------------------------------------------------------- rendering

	private static final class Toast {
		final Component title;
		final List<FormattedCharSequence> body;
		final int width, height;
		final long created = System.currentTimeMillis();

		Toast(Component title, Component body) {
			Font font = Minecraft.getInstance().font;
			this.title = title;
			this.body = body.getString().isEmpty() ? List.of() : font.split(body, TOAST_MAX_WIDTH - PAD * 2);
			int w = font.width(title);
			for (FormattedCharSequence line : this.body) w = Math.max(w, font.width(line));
			this.width = Math.min(TOAST_MAX_WIDTH, w + PAD * 2 + 3);
			this.height = PAD * 2 + font.lineHeight + this.body.size() * (font.lineHeight + 1) + (this.body.isEmpty() ? 0 : 2);
		}
	}

	private record Title(Component text, Component subtitle, long created) {
		Title(Component text, Component subtitle) {
			this(text, subtitle, System.currentTimeMillis());
		}
	}

	private static void render(GuiGraphicsExtractor g) {
		if (TOASTS.isEmpty() && title == null) return;
		long now = System.currentTimeMillis();
		Minecraft mc = Minecraft.getInstance();
		Font font = mc.font;
		Theme t = Theme.current;

		TOASTS.removeIf(toast -> now - toast.created > TOAST_MS);
		int y = MARGIN;
		for (Toast toast : TOASTS) {
			long age = now - toast.created;
			float in = Math.min(1f, age / (float) TOAST_IN_MS);
			float out = Math.clamp((TOAST_MS - age) / (float) TOAST_OUT_MS, 0f, 1f);
			float a = in * out;
			int slide = Math.round((1f - in) * 24);
			int x = g.guiWidth() - toast.width - MARGIN + slide;
			int alpha = Math.round(a * 255);
			if (alpha > 8) {
				Draw.rect(g, x, y, toast.width, toast.height, Colors.withAlpha(t.panel() | 0xFF000000, Math.min(alpha, 0xF0)));
				Draw.border(g, x, y, toast.width, toast.height, Colors.withAlpha(t.border(), alpha));
				Draw.rect(g, x, y, 2, toast.height, Colors.withAlpha(t.accent(), alpha));
				int tx = x + PAD + 2, ty = y + PAD;
				g.text(font, toast.title, tx, ty, Colors.withAlpha(t.accent(), alpha), false);
				ty += font.lineHeight + 3;
				for (FormattedCharSequence line : toast.body) {
					g.text(font, line, tx, ty, Colors.withAlpha(t.text(), alpha), false);
					ty += font.lineHeight + 1;
				}
			}
			y += toast.height + 3;
		}

		if (title != null) {
			long age = now - title.created();
			if (age > TITLE_MS) {
				title = null;
				return;
			}
			float a = Math.min(1f, Math.min(age, TITLE_MS - age) / (float) TITLE_FADE_MS);
			int alpha = Math.round(a * 255);
			if (alpha > 8) {
				int cx = g.guiWidth() / 2, cy = g.guiHeight() / 3;
				g.pose().pushMatrix();
				g.pose().translate(cx, cy);
				g.pose().scale(3f, 3f);
				g.centeredText(font, title.text(), 0, 0, Colors.withAlpha(t.accent(), alpha));
				g.pose().popMatrix();
				if (!title.subtitle().getString().isEmpty()) {
					g.pose().pushMatrix();
					g.pose().translate(cx, cy + 3 * font.lineHeight + 4);
					g.pose().scale(1.5f, 1.5f);
					g.centeredText(font, title.subtitle(), 0, 0, Colors.withAlpha(t.text(), alpha));
					g.pose().popMatrix();
				}
			}
		}
	}
}
