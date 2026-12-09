package dev.janisfox.tablist;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import net.minecraft.network.chat.Component;

/** Compact tab list and pinned tab widgets. Started from {@code ScoreboardModule}. */
public final class TabListModule {
	private static final int PIN_SLOTS = 4;

	public static final Feature COMPACT = Features.register(new Feature("tablist.compact", Category.SCOREBOARD, "Compact tab list")
		.description("Shows the SkyBlock tab list as themed cards (hold the player list key)."));
	public enum Layout implements dev.janisfox.config.Named {
		CARDS("Cards"),
		PANEL("Vanilla style (cards at the top)");

		private final String label;

		Layout(String label) {
			this.label = label;
		}

		@Override
		public String displayName() {
			return label;
		}
	}

	public static final dev.janisfox.config.EnumSetting<Layout> LAYOUT = Settings.register(new dev.janisfox.config.EnumSetting<>(
		"tablist.layout", Category.SCOREBOARD, "Layout", Layout.class, Layout.CARDS)
		.description("Cards: one card per widget, in columns. Vanilla style: a compact block at the top like the vanilla tab list, "
			+ "with the server's header and footer (unless untitled widgets are hidden); every widget is its own card.").parent(COMPACT));
	public static final BoolSetting HIDE_UNTITLED = Settings.register(new BoolSetting("tablist.hide_untitled", Category.SCOREBOARD,
		"Hide untitled widgets", true).description("Hides blocks without a title of their own, like the server's header "
		+ "(\"You are playing on...\") and footer (\"Active Effects\", store link).").parent(COMPACT));
	public static final BoolSetting SHOW_PLAYERS = Settings.register(new BoolSetting("tablist.players", Category.SCOREBOARD,
		"Show player list", false).description("Keep the player list card.").parent(COMPACT));
	public static final BoolSetting HIDE_BORING = Settings.register(new BoolSetting("tablist.hide_boring", Category.SCOREBOARD,
		"Hide empty widgets", true).description("Hides widgets with no lines or only \"None\" / \"Not active\" style lines.").parent(COMPACT));
	public static final BoolSetting OWN_OPACITY = Settings.register(new BoolSetting("tablist.own_opacity", Category.SCOREBOARD,
		"Own opacity", false).description("Use the opacity below instead of General's HUD background / border opacity.").parent(COMPACT));
	public static final IntSetting BACKGROUND_OPACITY = Settings.register(new IntSetting("tablist.background_opacity", Category.SCOREBOARD,
		"Background opacity", 100, 0, 100).format(v -> v + "%").description("Used while \"Own opacity\" is on.").parent(COMPACT));
	public static final IntSetting BORDER_OPACITY = Settings.register(new IntSetting("tablist.border_opacity", Category.SCOREBOARD,
		"Border opacity", 100, 0, 100).format(v -> v + "%").description("Used while \"Own opacity\" is on.").parent(COMPACT));
	public static final StringListSetting HIDDEN = Settings.register(new StringListSetting("tablist.hidden", Category.SCOREBOARD,
		"Hidden widgets", List.of()).placeholder("widget title...").suggestions(TabListModule::widgetTitles)
		.description("Tab widgets (by title, case-insensitive prefix) that are never shown. Click a current widget below "
			+ "to hide it, or type a title.").parent(COMPACT));

	public static final Feature PINS = Features.register(new Feature("tablist.pins", Category.SCOREBOARD, "Pinned tab widgets")
		.description("Show chosen tab widgets as movable HUD elements. Enter the widget title in a slot."));
	private static final StringSetting[] PIN = new StringSetting[PIN_SLOTS];

	private TabListModule() {}

	public static void init() {
		TabWidgets.init();
		for (int i = 0; i < PIN_SLOTS; i++) {
			int slot = i + 1;
			StringSetting pin = Settings.register(new StringSetting("tablist.pin" + slot, Category.SCOREBOARD,
				"Pinned widget " + slot, "").allowEmpty().placeholder("widget title...")
				.description("Title (or its start) of the tab widget to pin, e.g. Pet or Cookie Buff.").parent(PINS));
			PIN[i] = pin;
			TextHud.of("tablist.pin" + slot, "Pinned tab widget " + slot, () -> pinnedLines(pin))
				.refreshTicks(10)
				.at(0.02f, 0.25f + 0.1f * i)
				.showWhen(() -> PINS.isEnabled() && SkyBlock.inSkyBlock())
				.register();
		}
		Settings.register(new ActionSetting("tablist.list_widgets", Category.SCOREBOARD, "List current widgets", "Print",
			TabListModule::printWidgets).description("Prints the titles of the tab widgets currently shown by the server.")
			.parent(PINS));
		CompactTabList.init();
	}

	/** Called by the tab list mixin; true when the compact layout was drawn instead of the vanilla one. */
	public static boolean renderCompact(net.minecraft.client.gui.GuiGraphicsExtractor g, int screenWidth) {
		return CompactTabList.render(g, screenWidth);
	}

	private static List<Component> pinnedLines(StringSetting pin) {
		TabWidget w = TabWidgets.find(pin.get());
		if (w == null) return List.of();
		List<Component> out = new ArrayList<>(w.lines().size() + 1);
		out.add(Component.literal(w.title()).withStyle(s -> s.withBold(true)));
		out.addAll(w.lines());
		return out;
	}

	/** Titles of the widgets the server shows right now (no player list, no untitled blocks). */
	private static List<String> widgetTitles() {
		List<String> out = new ArrayList<>();
		for (TabWidget w : TabWidgets.all()) {
			if (!w.players() && !w.title().isEmpty() && !out.contains(w.title())) out.add(w.title());
		}
		return out;
	}

	private static void printWidgets() {
		List<TabWidget> all = TabWidgets.all();
		if (all.isEmpty()) {
			Notify.chat("No tab widgets found (are you in SkyBlock?).");
			return;
		}
		StringBuilder sb = new StringBuilder("Tab widgets: ");
		for (int i = 0; i < all.size(); i++) {
			if (i > 0) sb.append(", ");
			sb.append(all.get(i).title().isEmpty() ? "(untitled)" : all.get(i).title());
		}
		Notify.chat(sb.toString());
	}
}
