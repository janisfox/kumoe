package dev.janisfox.profile;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Small components of the profile viewer. */
final class ProfileWidgets {
	private ProfileWidgets() {}

	/** Icon, name, level on the right and a thin progress bar along the bottom. */
	static final class StatTile extends UIComponent<StatTile> {
		static final int HEIGHT = 24;
		private final ItemStack icon;
		private final String name, level;
		private final float progress;
		private boolean maxed;

		StatTile(ItemStack icon, String name, String level, float progress) {
			this.icon = icon;
			this.name = name;
			this.level = level;
			this.progress = Math.clamp(progress, 0f, 1f);
			this.height = HEIGHT;
		}

		StatTile maxed(boolean maxed) {
			this.maxed = maxed;
			return this;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			Draw.box(g, x, y, width, height, hovered ? t.widgetHover() : t.widget(), maxed ? Colors.lerp(t.border(), t.accent(), 0.6f) : t.border());
			g.item(icon, x + 3, y + 3);
			int lw = font().width(level);
			int tx = x + 22, max = width - 22 - lw - 8;
			String n = font().width(name) > max ? font().plainSubstrByWidth(name, Math.max(0, max - 6)) + "…" : name;
			g.text(font(), n, tx, y + 5, t.text(), false);
			g.text(font(), level, x + width - lw - 4, y + 5, maxed ? t.accent() : t.text(), false);
			int bw = width - 22 - 4;
			Draw.rect(g, tx, y + height - 6, bw, 2, Colors.withAlpha(t.border(), 0xC0));
			int fw = Math.round(bw * (maxed ? 1f : progress));
			if (fw > 0) Draw.rect(g, tx, y + height - 6, fw, 2, maxed ? t.accent() : Colors.shade(t.accent(), 0.8f));
		}
	}

	/** Muted key on the left, value on the right. */
	static final class KeyValue extends UIComponent<KeyValue> {
		private final String key;
		private final Component value;

		KeyValue(String key, String value) {
			this(key, Component.literal(value));
		}

		KeyValue(String key, Component value) {
			this.key = key;
			this.value = value;
			this.height = 10;
		}

		@Override
		public void layout() {
			if (width == 0) width = font().width(key) + font().width(value) + 8;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			int vw = font().width(value);
			int max = width - vw - 6;
			String k = font().width(key) > max ? font().plainSubstrByWidth(key, Math.max(0, max - 6)) + "…" : key;
			g.text(font(), k, x, y + 1, t.textMuted(), false);
			g.text(font(), value, x + width - vw, y + 1, t.text(), false);
		}
	}

	/** Pet icon with its level, highlighted when selected or active; click to select. */
	static final class PetSlot extends UIComponent<PetSlot> {
		private final ProfileView.Pet pet;
		private final BooleanSupplier selected;
		private final Consumer<ProfileView.Pet> onClick;

		PetSlot(ProfileView.Pet pet, BooleanSupplier selected, Consumer<ProfileView.Pet> onClick) {
			this.pet = pet;
			this.selected = selected;
			this.onClick = onClick;
			this.width = 20;
			this.height = 20;
		}

		@Override
		protected boolean onClick(double mx, double my, int button) {
			if (button != 0) return false;
			Sounds.click();
			onClick.accept(pet);
			return true;
		}

		@Override
		protected void draw(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			Theme t = theme();
			boolean sel = selected.getAsBoolean();
			int rarity = rarityRgb(pet.detail().tier());
			Draw.box(g, x, y, width, height, hovered ? t.widgetHover() : t.widget(),
				sel ? t.accent() : Colors.withAlpha(rarity, 0x90));
			if (pet.active()) Draw.rect(g, x + 1, y + 1, 3, 3, t.success());
			g.item(pet.detail().icon(), x + 2, y + 2);
			String lvl = Integer.toString(pet.level());
			g.pose().pushMatrix();
			g.pose().translate(x + width - 1 - font().width(lvl) * 0.5f, y + height - 5);
			g.pose().scale(0.5f);
			g.text(font(), lvl, 0, 0, pet.level() >= pet.detail().maxLevel() ? t.accent() : 0xFFFFFFFF, true);
			g.pose().popMatrix();
			if (hovered) g.setTooltipForNextFrame(font(), pet.detail().icon(), mouseX, mouseY);
		}
	}

	static int rarityRgb(String tier) {
		return switch (tier == null ? "" : tier) {
			case "UNCOMMON" -> 0xFF55FF55;
			case "RARE" -> 0xFF5555FF;
			case "EPIC" -> 0xFFAA00AA;
			case "LEGENDARY" -> 0xFFFFAA00;
			case "MYTHIC" -> 0xFFFF55FF;
			default -> 0xFFFFFFFF;
		};
	}

	static List<Component> lines(List<String> legacy) {
		return legacy.stream().map(ItemDecoder::legacy).toList();
	}
}
