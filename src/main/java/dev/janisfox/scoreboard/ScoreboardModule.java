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
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;

/**
 * Custom scoreboard (replaces the sidebar with reorderable elements, event lines by priority, unknown lines passed
 * through) and the tab list features in {@link TabListModule}. The sidebar mixin lives in
 * {@code dev.janisfox.mixin.scoreboard}.
 */
public final class ScoreboardModule implements Module {
	public static final Feature FEATURE = Features.register(new Feature("scoreboard.custom", Category.SCOREBOARD, "Custom scoreboard")
		.description("Replaces the sidebar with a themed, sorted board: time and place, coins, buffs, activity and party in "
			+ "sections, values in their SkyBlock colors. Move it in the HUD editor.").defaultEnabled(false));
	public static final ElementOrderSetting ORDER = Settings.register(new ElementOrderSetting("scoreboard.order",
		Category.SCOREBOARD, "Elements", CustomScoreboard.elements())
		.description("Order and visibility of the scoreboard elements.").parent(FEATURE));
	public static final IntSetting EVENT_LIMIT = Settings.register(new IntSetting("scoreboard.event_limit",
		Category.SCOREBOARD, "Event lines", 3, 1, 8).description("Most event lines shown at once, highest priority first.")
		.parent(FEATURE));
	public enum Align implements dev.janisfox.config.Named {
		TABLE("Table (values on the right)"),
		INLINE("Inline (Label: value)");

		private final String label;

		Align(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	public static final dev.janisfox.config.EnumSetting<Align> ALIGN = Settings.register(new dev.janisfox.config.EnumSetting<>(
		"scoreboard.align", Category.SCOREBOARD, "Layout", Align.class, Align.TABLE)
		.description("Table: muted labels on the left, colored values lined up on the right. Inline: one \"Label: value\" per line.")
		.parent(FEATURE));
	public static final BoolSetting HEADER = Settings.register(new BoolSetting("scoreboard.header", Category.SCOREBOARD,
		"Show the title", true).description("SKYBLOCK title bar with the profile type (co-op, ironman, ...).").parent(FEATURE));
	public static final BoolSetting DIVIDERS = Settings.register(new BoolSetting("scoreboard.dividers", Category.SCOREBOARD,
		"Section dividers", true).description("A thin line between time and place, coins, buffs, activity and party.").parent(FEATURE));
	public static final BoolSetting HIDE_OVERLAYS = Settings.register(new BoolSetting("scoreboard.hide_overlays",
		Category.SCOREBOARD, "Hide while chat, F3 or tab list is open", true).parent(FEATURE));

	@Override
	public void init() {
		CustomScoreboard.init();
		HudManager.register(new HudWidget("scoreboard.custom", "Custom scoreboard", new ScoreboardBody(), 0.99f, 0.4f)
			.showWhen(ScoreboardModule::visible));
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
