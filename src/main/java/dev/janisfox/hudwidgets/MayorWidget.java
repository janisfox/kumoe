package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/** Current mayor and minister with their active perks (from {@link MayorInfo}). */
final class MayorWidget {
	static final Feature FEATURE = Features.register(new Feature("hud.mayor", Category.HUD, "Mayor & minister")
		.description("The current mayor and minister with their active perks.")
		.defaultEnabled(false));
	static final BoolSetting PERKS = Settings.register(new BoolSetting("hud.mayor.perks", Category.HUD, "Show perks", true)
		.description("List the active perks. Off: only the names.").parent(FEATURE));
	static final BoolSetting DESCRIPTIONS = Settings.register(new BoolSetting("hud.mayor.descriptions", Category.HUD, "Show perk descriptions", false)
		.description("Add each perk's description (long lines).").parent(FEATURE));

	private MayorWidget() {}

	static void init() {
		TextHud.of("hud.mayor", "Mayor & minister", MayorWidget::lines)
			.title("Mayor")
			.refreshTicks(100)
			.minWidth(100)
			.at(0.01f, 0.60f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static List<Component> lines() {
		MayorInfo.ensureLoaded();
		if (!MayorInfo.loaded()) return List.of(Component.literal("§7Loading..."));
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(HudFormat.line("Mayor", MayorInfo.mayor())));
		if (PERKS.enabled()) {
			for (MayorInfo.Perk p : MayorInfo.mayorPerks()) {
				out.add(Component.literal("§7 - §r" + p.name()));
				if (DESCRIPTIONS.enabled() && !p.description().isEmpty()) out.add(Component.literal("§8   " + p.description()));
			}
		}
		if (!MayorInfo.minister().isEmpty()) {
			out.add(Component.literal(HudFormat.line("Minister", MayorInfo.minister())));
			MayorInfo.Perk perk = MayorInfo.ministerPerk();
			if (PERKS.enabled() && perk != null) {
				out.add(Component.literal("§7 - §r" + perk.name()));
				if (DESCRIPTIONS.enabled() && !perk.description().isEmpty()) out.add(Component.literal("§8   " + perk.description()));
			}
		}
		return out;
	}
}
