package dev.janisfox.profile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import dev.janisfox.profile.ProfileWidgets.KeyValue;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIContainer;
import dev.janisfox.ui.widget.ItemSlot;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.ProgressBar;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;

/** The pet detail card of the profile viewer's pets tab. */
final class PetCard {
	private PetCard() {}

	/** Card with the pet's level, XP, stats at its level, abilities and held item. */
	static UIComponent<?> of(ProfileView.Pet p) {
		PetInfo.Detail d = p.detail();
		Box card = Box.column().gap(3).padding(5).background(Theme.current.widget());
		Box head = Box.row().gap(6).align(UIContainer.Align.CENTER);
		head.add(new ItemSlot(d.icon()));
		Box names = Box.column().gap(1);
		names.add(new Label(ItemDecoder.legacy("§7[Lvl " + d.level() + "] " + d.name() + (p.active() ? " §a● active" : ""))));
		names.add(new Label(ItemDecoder.legacy(PetInfo.rarityColor(d.tier()) + ProfileView.pretty(d.tier())
			+ (p.candy() > 0 ? " §8· §c" + p.candy() + " candy" : "")
			+ (p.value() > 0 ? " §8· §6~" + TextUtil.formatCoinsShort(p.value()) : ""))));
		head.add(names.fill());
		card.add(head.fill());
		boolean maxed = d.level() >= d.maxLevel();
		card.add(new ProgressBar(() -> (float) (maxed ? 1 : d.progress())).text(() -> Component.literal(maxed
			? String.format(Locale.ROOT, "Max level · %s XP", TextUtil.formatCoinsShort(p.exp()))
			: String.format(Locale.ROOT, "%s / %s XP to %d", TextUtil.formatCoinsShort(d.xpInto()), TextUtil.formatCoinsShort(d.xpNeed()), d.level() + 1)))
			.fill());

		if (!d.stats().isEmpty()) {
			card.add(new Label("§7Stats"));
			List<UIComponent<?>> stats = new ArrayList<>();
			for (var e : d.stats().entrySet()) stats.add(new KeyValue(e.getKey(), statValue(e.getValue())));
			for (int i = 0; i < stats.size(); i += 2) {
				Box r = Box.row().gap(10).add(stats.get(i).fill());
				r.add(i + 1 < stats.size() ? stats.get(i + 1).fill() : new Spacer(0, 10).fill());
				card.add(r.fill());
			}
		}
		List<String> abilities = abilities(d.lore());
		if (!abilities.isEmpty()) {
			card.add(Spacer.divider());
			for (String line : abilities) {
				if (TextUtil.strip(line).isBlank()) card.add(new Spacer(0, 2));
				else card.add(new Label(ItemDecoder.legacy(line)).fill());
			}
		}
		if (!d.heldName().isEmpty()) {
			card.add(Spacer.divider());
			card.add(new Label(ItemDecoder.legacy("§7Held item: " + d.heldName())).fill());
			for (String line : d.heldLore()) card.add(new Label(ItemDecoder.legacy(line)).fill());
		}
		return card;
	}

	private static Component statValue(String v) {
		return Component.literal(v).withColor(v.startsWith("-") ? 0xFFFF5555 : 0xFF55FF55);
	}

	/** The lore after the stat block, without the type line at the top and the rarity footer. */
	private static List<String> abilities(List<String> lore) {
		List<String> out = new ArrayList<>();
		boolean started = false;
		for (int i = 0; i < lore.size(); i++) {
			String p = TextUtil.strip(lore.get(i));
			if (i == lore.size() - 1 && p.endsWith(" PET")) break;
			if (!started) {
				// skip "Combat Pet", blank and "Stat: +x" lines
				if (p.isBlank() || p.endsWith(" Pet") || p.matches("^[A-Za-z' ]+: [+-]?[\\d,.]+%?.*$")) continue;
				started = true;
			}
			out.add(lore.get(i));
		}
		while (!out.isEmpty() && TextUtil.strip(out.getLast()).isBlank()) out.removeLast();
		return out;
	}
}
