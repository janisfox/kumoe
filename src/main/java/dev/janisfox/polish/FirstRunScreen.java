package dev.janisfox.polish;

import java.util.EnumSet;
import java.util.Set;

import dev.janisfox.config.CoreSettings;
import dev.janisfox.config.KumoeConfig.ThemeChoice;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Box;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Panel;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.UIComponent;
import dev.janisfox.ui.UIScreen;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.ui.hud.HudManager;
import dev.janisfox.ui.hud.HudManager.Density;
import dev.janisfox.ui.widget.Button;
import dev.janisfox.ui.widget.Card;
import dev.janisfox.ui.widget.Label;
import dev.janisfox.ui.widget.Spacer;
import dev.janisfox.ui.widget.TextField;
import dev.janisfox.ui.widget.Toggle;
import dev.janisfox.dungeons.secrets.SecretSettings;
import dev.janisfox.hudwidgets.StatusBars;
import dev.janisfox.inventory.InventoryButtons;
import dev.janisfox.misc.MiscModule;
import dev.janisfox.profile.ProfileModule;
import dev.janisfox.recipes.RecipesModule;
import dev.janisfox.scoreboard.ScoreboardModule;
import dev.janisfox.tablist.TabListModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Setup shown on the first launch (and with {@code /kumoe setup}). Five short steps: what you play, the essentials
 * (tab list, scoreboard, status HUD, inventory, prices and chat, fairy souls, Discord and updates, API key; skippable), how much you want on screen (plus
 * theme), optional texture packs, done. The HUD is arranged automatically from the answers, so nothing has to be positioned by
 * hand; the HUD editor is one click away for anyone who wants to.
 */
public final class FirstRunScreen extends UIScreen {
	private int step;
	private final Set<FirstRun.Interest> interests = EnumSet.noneOf(FirstRun.Interest.class);
	private Density density = Density.BALANCED;
	private FirstRun.Preset preset = FirstRun.Preset.DEFAULT;
	private ThemeChoice theme = CoreSettings.THEME.get();
	private boolean applied;
	/** Features switched in the essentials step; the feature preset leaves them alone. */
	private final Set<dev.janisfox.feature.Feature> chosen = new java.util.HashSet<>();

	public FirstRunScreen(Screen parent) {
		super(Component.literal("Kumoe setup"), parent);
		FirstRun.Interest here = FirstRun.Interest.forIsland(SkyBlock.island());
		if (here != null) interests.add(here);
	}

	@Override
	protected UIComponent<?> build() {
		int panelW = Math.clamp(width - 16, Math.min(240, width), 360);
		Panel panel = new Panel(switch (step) {
			case 0 -> "Welcome to Kumoe  ·  1 / 5";
			case 1 -> "Essentials  ·  2 / 5";
			case 2 -> "Your HUD  ·  3 / 5";
			case 3 -> "Texture packs  ·  4 / 5";
			default -> "All set  ·  5 / 5";
		}).width(panelW);
		switch (step) {
			case 0 -> interestsStep(panel, panelW);
			case 1 -> essentialsStep(panel, panelW);
			case 2 -> hudStep(panel, panelW);
			case 3 -> packsStep(panel, panelW);
			default -> doneStep(panel, panelW);
		}
		return panel;
	}

	private void interestsStep(Panel panel, int panelW) {
		panel.add(new dev.janisfox.ui.widget.Brand("a quiet sky over skyblock.").compact().noVersion().fill());
		panel.add(new Label("§7What do you play? Pick any. Kumoe shows the matching widgets and arranges them for you.")
			.wrap(panelW - 16).fill());
		FirstRun.Interest[] all = FirstRun.Interest.values();
		int cols = panelW >= 300 ? 2 : 1;
		Box grid = Box.column().gap(3).height(Math.min(height - 140, (all.length + cols - 1) / cols * (Card.HEIGHT + 3))).scrollable();
		for (int i = 0; i < all.length; i += cols) {
			Box row = Box.row().gap(3);
			for (int j = i; j < Math.min(all.length, i + cols); j++) {
				FirstRun.Interest it = all[j];
				boolean on = interests.contains(it);
				row.add(new Card(new ItemStack(it.icon), it.label, it.blurb, () -> on ? "✔" : "", () -> {
					if (!interests.remove(it)) interests.add(it);
					rebuild();
				}).marked(on).fill());
			}
			grid.add(row.fill());
		}
		panel.add(grid.fill());
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("Skip setup", b -> {
				FirstRun.finish();
				onClose();
			}).fill(),
			new Button(interests.isEmpty() ? "Next (nothing picked)" : "Next  ›", b -> {
				step = 1;
				rebuild();
			}).accent().fill()).fill());
	}

	private void essentialsStep(Panel panel, int panelW) {
		panel.add(new Label("§7The things most players want. Everything here can be changed later in the settings.")
			.wrap(panelW - 16).fill());
		Box list = Box.column().gap(3).height(Math.max(60, height - 120)).scrollable();

		list.add(section("Tab list"));
		list.add(feature("Compact tab list", "SkyBlock's tab list as themed widgets.", TabListModule.COMPACT));
		list.add(toggle("Show the player list", "Keep the list of players in the lobby in the tab list.",
			TabListModule.SHOW_PLAYERS.get(), TabListModule.SHOW_PLAYERS::set));
		list.add(new Button("Tab list layout: " + TabListModule.LAYOUT.get().displayName(), b -> {
			TabListModule.Layout[] all = TabListModule.Layout.values();
			TabListModule.LAYOUT.set(all[(TabListModule.LAYOUT.get().ordinal() + 1) % all.length]);
			rebuild();
		}).tooltip("Cards in columns, or one panel at the top like the vanilla tab list.").fill());

		list.add(section("HUD"));
		list.add(feature("Custom scoreboard", "A sorted, colored scoreboard instead of the vanilla sidebar.", ScoreboardModule.FEATURE));
		if (ScoreboardModule.FEATURE.isEnabled()) {
			list.add(new Button("   Scoreboard layout: " + ScoreboardModule.ALIGN.get().displayName(), b -> {
				ScoreboardModule.Align[] all = ScoreboardModule.Align.values();
				ScoreboardModule.ALIGN.set(all[(ScoreboardModule.ALIGN.get().ordinal() + 1) % all.length]);
				rebuild();
			}).tooltip("Table: labels left, values right. Inline: one \"Label: value\" per line.").fill());
			list.add(toggle("   Scoreboard title bar", "SKYBLOCK title with the profile type above the board.",
				ScoreboardModule.HEADER.get(), ScoreboardModule.HEADER::set));
		}
		list.add(feature("Custom status HUD", "Health, mana, defense and XP bars instead of the vanilla hearts, XP bar and action bar.", StatusBars.FEATURE));
		if (StatusBars.FEATURE.isEnabled()) {
			list.add(toggle("   XP bar", "Show the XP bar and level under health and mana.", StatusBars.SHOW_XP.get(), StatusBars.SHOW_XP::set));
			list.add(toggle("   Action bar line", "Skill XP, ability names, ... as their own line above the bars.",
				StatusBars.SHOW_ACTION.get(), StatusBars.SHOW_ACTION::set));
		}
		list.add(new dev.janisfox.ui.widget.Slider("HUD background opacity", 0, 100, 5, PolishModule.BACKGROUND_OPACITY.get(),
			v -> PolishModule.BACKGROUND_OPACITY.set((int) Math.round(v))).format(v -> Math.round(v) + "%")
			.tooltip("Backgrounds of HUD widgets, scoreboard and tab list.").fill());

		list.add(section("Inventory"));
		list.add(feature("Item viewer", "Every SkyBlock item with recipes and uses, beside your inventory.", RecipesModule.ITEM_LIST));
		list.add(new Button("Item viewer layout: " + RecipesModule.itemViewerLayout(), b -> {
			RecipesModule.cycleItemViewerLayout();
			rebuild();
		}).fill());
		list.add(feature("Shortcut buttons", "Ender chest, storage, Bazaar, Auction House, ... below the inventory.", InventoryButtons.BUTTONS));
		list.add(feature("Storage overlay", "Every backpack, ender chest page, sack, wardrobe, ... on one screen, with search.", dev.janisfox.inventory.InventoryModule.STORAGE));
		list.add(feature("Rarity backgrounds", "Color inventory slots by item rarity.", dev.janisfox.inventory.SlotDecor.RARITY));
		list.add(feature("Item protection", "Press the lock key over an item to protect it from accidental drops and sales.", dev.janisfox.qol.ItemLocks.PROTECTION));
		list.add(feature("Item search bar", "A search bar on container screens.", dev.janisfox.qol.ItemSearch.SEARCH));

		list.add(section("Prices and chat"));
		list.add(feature("Tooltip prices", "Bazaar, lowest BIN and NPC prices in item tooltips.", dev.janisfox.feature.Features.PRICE_TOOLTIP));
		list.add(feature("Shorten coin numbers", "1,234,567 coins in server messages becomes 1.23M.", dev.janisfox.chatplus.ChatPlusModule.SHORT_COINS));
		list.add(feature("Compact repeated messages", "Repeated chat lines collapse into one with a counter.", dev.janisfox.chatqol.ChatCompactor.COMPACT_ALL));

		list.add(section("Fairy souls"));
		list.add(feature("Fairy soul waypoints", "Waypoints to the fairy souls you have not found yet.", MiscModule.FAIRY_SOULS));
		if (interests.contains(FirstRun.Interest.DUNGEONS)) {
			list.add(toggle("   In dungeons too", "Mark the fairy soul in dungeon fairy rooms (secret waypoints).",
				SecretSettings.FAIRY.get(), SecretSettings.FAIRY::set));
		}

		list.add(section("General"));
		list.add(feature("Discord Rich Presence", "Show \"Playing Hypixel SkyBlock\" and your island on Discord.", PolishModule.DISCORD));
		list.add(feature("Check for updates", "Say in chat when a newer Kumoe release is out.", PolishModule.UPDATE_CHECK));
		list.add(feature("UI sounds", "Click sounds in Kumoe menus.", dev.janisfox.feature.Features.UI_SOUNDS));
		list.add(toggle("Start new features off", "Features added by future updates start switched off (see /km whatsnew).",
			PolishModule.NEW_FEATURES_OFF.get(), PolishModule.NEW_FEATURES_OFF::set));

		list.add(section("Hypixel API key"));
		list.add(new Label("§7Needed for the profile viewer (/km pv). Create one at §fdeveloper.hypixel.net§7; it is only sent to api.hypixel.net.")
			.wrap(panelW - 24).fill());
		TextField key = new TextField().placeholder("Paste your API key (optional)").masked(true).maxLength(100)
			.setText(ProfileModule.API_KEY.get() == null ? "" : ProfileModule.API_KEY.get())
			.onChange(ProfileModule.API_KEY::set);
		list.add(key.fill());

		panel.add(list.fill());
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("‹  Back", b -> {
				step = 0;
				rebuild();
			}).fill(),
			new Button("Skip", b -> {
				step = 2;
				rebuild();
			}).tooltip("Keep the defaults for all of these.").fill(),
			new Button("Next  ›", b -> {
				step = 2;
				rebuild();
			}).accent().fill()).fill());
	}

	private static Label section(String title) {
		return new Label(title).color(() -> Theme.current.accent());
	}

	private UIComponent<?> feature(String label, String hint, dev.janisfox.feature.Feature f) {
		return new Toggle(label, f.isEnabled(), v -> {
			f.setEnabled(v);
			chosen.add(f);
		}).tooltip(hint).fill();
	}

	private static UIComponent<?> toggle(String label, String hint, boolean value, java.util.function.Consumer<Boolean> set) {
		return new Toggle(label, value, set).tooltip(hint).fill();
	}

	private void hudStep(Panel panel, int panelW) {
		panel.add(new Label("§7How much should be on screen? You can change single widgets later.").wrap(panelW - 16).fill());
		for (Density d : Density.values()) {
			panel.add(new Button((d == density ? "● " : "○ ") + d.label, b -> {
				density = d;
				rebuild();
			}).fill());
			panel.add(new Label("§8" + d.blurb).wrap(panelW - 16).fill());
		}
		panel.add(Spacer.divider().fill(), new Label("Theme").fill());
		Box themes = Box.row().gap(4);
		for (ThemeChoice choice : ThemeChoice.values()) {
			themes.add(new Button((choice == theme ? "● " : "○ ") + choice.displayName(), b -> {
				theme = choice;
				FirstRun.applyTheme(choice);
				rebuild();
			}).fill());
		}
		panel.add(themes.fill());
		panel.add(Box.row().gap(4).add(
			new Toggle("Alert sounds", CoreSettings.ALERT_SOUNDS.get(), CoreSettings.ALERT_SOUNDS::set).fill(),
			new Button("Features: " + preset.label, b -> {
				preset = FirstRun.Preset.values()[(preset.ordinal() + 1) % FirstRun.Preset.values().length];
				rebuild();
			}).tooltip(preset.blurb).fill()).fill());
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("‹  Back", b -> {
				step = 1;
				rebuild();
			}).fill(),
			new Button("Apply  ›", b -> {
				apply();
				step = 3;
				rebuild();
			}).accent().fill()).fill());
	}

	private void packsStep(Panel panel, int panelW) {
		panel.add(new Label("§7Optional: grab a SkyBlock texture pack. Click one to download and switch it on.")
			.wrap(panelW - 16).fill());
		panel.add(TexturePackScreen.list(this, panelW, height - 110));
		panel.add(Spacer.divider().fill(), Box.row().gap(4).add(
			new Button("‹  Back", b -> {
				step = 2;
				rebuild();
			}).fill(),
			new Button("Next  ›", b -> {
				step = 4;
				rebuild();
			}).accent().fill()).fill());
	}

	private void doneStep(Panel panel, int panelW) {
		panel.add(new Label("§aYour HUD is ready.").fill(),
			new Label("§7Widgets stack themselves in lists: what you're doing on the left, info on the right, timers at the top. "
				+ "They only appear where they're useful and never overlap.").wrap(panelW - 16).fill(),
			Spacer.divider().fill(),
			new Label(Component.literal("Right Shift").withColor(Theme.current.accent())
				.append(Component.literal(" or ").withColor(Theme.current.textMuted()))
				.append(Component.literal("/km").withColor(Theme.current.accent()))
				.append(Component.literal(" opens the menu.").withColor(Theme.current.textMuted()))).fill(),
			new Label(Component.literal("/km hud").withColor(Theme.current.accent())
				.append(Component.literal(" edits the HUD, ").withColor(Theme.current.textMuted()))
				.append(Component.literal("/km pv").withColor(Theme.current.accent()))
				.append(Component.literal(" opens profiles.").withColor(Theme.current.textMuted()))).fill(),
			Spacer.divider().fill(),
			Box.row().gap(4).add(
				new Button("Fine-tune HUD", b -> {
					FirstRun.finish();
					Minecraft.getInstance().gui.setScreen(new HudEditorScreen(null));
				}).fill(),
				new Button("Start playing", b -> onClose()).accent().fill()).fill());
	}

	private void apply() {
		if (applied) return;
		applied = true;
		FirstRun.apply(preset, chosen);
		FirstRun.applyHud(interests, density);
	}

	private void rebuild() {
		if (Minecraft.getInstance().gui.screen() == this) {
			setFocus(null);
			root = build();
		}
	}

	@Override
	public void onClose() {
		boolean wasDone = step == 4;
		FirstRun.finish();
		super.onClose();
		if (wasDone) Notify.toast("Kumoe is ready", "Right Shift opens the menu.");
	}

	@Override
	public void removed() {
		HudManager.save();
	}
}
