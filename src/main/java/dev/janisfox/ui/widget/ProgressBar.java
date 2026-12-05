package dev.janisfox.ui.widget;

import java.util.function.Supplier;

import dev.janisfox.ui.Anim;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Smoothly animated bar for skill XP, cooldowns, mana, etc. Progress is 0..1. */
public class ProgressBar extends UIComponent<ProgressBar> {
	private final Supplier<Float> progress;
	private Supplier<Component> text;
	private Integer color;
	private final Anim shown = new Anim(0, 8);

	public ProgressBar(Supplier<Float> progress) {
		this.progress = progress;
		this.width = 100;
		this.height = 10;
	}

	/** Text drawn centered on the bar, e.g. "12,000 / 50,000". */
	public ProgressBar text(Supplier<Component> text) {
		this.text = text;
		if (height < 12) height = 12;
		return this;
	}

	public ProgressBar color(int argb) {
		this.color = argb;
		return this;
	}

	@Override
	protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		Theme t = theme();
		Float raw = progress.get();
		float p = shown.target(raw == null ? 0 : Math.clamp(raw, 0f, 1f)).get();
		int c = color != null ? color : t.accent();

		Draw.box(g, x, y, width, height, t.widget(), t.border());
		int fw = Math.round((width - 2) * p);
		if (fw > 0) g.fillGradient(x + 1, y + 1, x + 1 + fw, y + height - 1, c, Colors.shade(c, 0.7f));

		if (text != null) {
			Component label = text.get();
			if (label != null) g.centeredText(font(), label, x + width / 2, y + (height - font().lineHeight) / 2 + 1, t.text());
		}
	}
}
