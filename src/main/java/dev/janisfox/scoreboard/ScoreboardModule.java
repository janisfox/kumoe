package dev.janisfox.scoreboard;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.tablist.TabListModule;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Custom scoreboard (replaces the sidebar with reorderable elements, event lines by priority, unknown lines passed
 * through) and the tab list features in {@link TabListModule}. The sidebar mixin lives in
 * {@code dev.janisfox.mixin.scoreboard}.
 */
public final class ScoreboardModule implements Module {
	public static final Feature FEATURE = Features.register(new Feature("scoreboard.custom", Category.SCOREBOARD, "Custom scoreboard")
		.description("Replaces the sidebar with a themed panel. Move it in the HUD editor.").defaultEnabled(false));
	public static final ElementOrderSetting ORDER = Settings.register(new ElementOrderSetting("scoreboard.order",
		Category.SCOREBOARD, "Elements", CustomScoreboard.elements())
		.description("Order and visibility of the scoreboard elements.").parent(FEATURE));
	public static final IntSetting EVENT_LIMIT = Settings.register(new IntSetting("scoreboard.event_limit",
		Category.SCOREBOARD, "Event lines", 3, 1, 8).description("Most event lines shown at once, highest priority first.")
		.parent(FEATURE));
	public static final BoolSetting HIDE_OVERLAYS = Settings.register(new BoolSetting("scoreboard.hide_overlays",
		Category.SCOREBOARD, "Hide while chat, F3 or tab list is open", true).parent(FEATURE));

	@Override
	public void init() {
		CustomScoreboard.init();
		TextHud.of("scoreboard.custom", "Custom scoreboard", CustomScoreboard::lines)
			.refreshTicks(5)
			.at(0.99f, 0.4f)
			.minWidth(90)
			.showWhen(ScoreboardModule::visible)
			.register();
		TabListModule.init();
	}

	/** True while the vanilla sidebar must not be drawn (the custom one takes over). */
	public static boolean hidesVanilla() {
		return FEATURE.isEnabled() && SkyBlock.inSkyBlock();
	}

	private static boolean visible() {
		if (!hidesVanilla()) return false;
		if (!HIDE_OVERLAYS.get()) return true;
		Minecraft mc = Minecraft.getInstance();
		return !(mc.gui.screen() instanceof ChatScreen) && !mc.debugEntries.isOverlayVisible()
			&& !mc.options.keyPlayerList.isDown();
	}
}
