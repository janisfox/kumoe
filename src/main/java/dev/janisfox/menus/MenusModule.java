package dev.janisfox.menus;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.regex.Pattern;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;

import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.module.Module;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Sounds;
import dev.janisfox.ui.Theme;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Custom menus: Kumoe's own screens in place of Hypixel's chest menus ({@link CustomMenus}). Every button in them is
 * one click on the menu slot it stands for; "Vanilla" brings the normal menu back until it is closed, and a
 * "Custom view" button on that vanilla menu switches back.
 */
public final class MenusModule implements Module {
	public static final Feature PARTY_FINDER = Features.register(new Feature("menus.party_finder", Category.MENUS, "Party Finder")
		.description("The dungeon Party Finder as a list of party cards: floor, note, classes and levels at a glance, "
			+ "filter by text, missing class or free spots. Clicking a card is one click on that party."));
	public static final Feature AUCTIONS = Features.register(new Feature("menus.auctions", Category.MENUS, "Auction House")
		.description("The Auctions Browser as tiles with price, seller, time left and the deal versus lowest BIN. "
			+ "Search field with instant item suggestions and their lowest BIN."));
	public static final Feature BAZAAR = Features.register(new Feature("menus.bazaar", Category.MENUS, "Bazaar")
		.description("Bazaar categories and search results as tiles with buy and sell prices. Search field with instant "
			+ "results over every product (prices, margin, weekly volume)."));
	public static final EnumSetting<MenuSearch.Mode> SEARCH_MODE = Settings.register(
		new EnumSetting<>("menus.search_mode", Category.MENUS, "Search with", MenuSearch.Mode.class, MenuSearch.Mode.SIGN)
			.description("Search sign: Enter clicks the menu's search button and fills in the sign, you confirm it. "
				+ "Command: Enter sends /ahs or /bz with your text (needs a Booster Cookie)."));

	// "Party Finder"
	static final Pattern PARTY_FINDER_TITLE = Pattern.compile("^Party Finder$");
	// "Auctions Browser", "Auctions: \"hyperion\""
	static final Pattern AUCTIONS_TITLE = Pattern.compile("^Auctions(?: Browser\\b.*|: \".*\".*)$");
	// "Bazaar ➜ Farming", "Bazaar ➜ \"diamond\"", "Farming ➜ Wheat & Seeds" (category ➜ product group)
	static final Pattern BAZAAR_TITLE = Pattern.compile("^(?:Bazaar|Farming|Mining|Combat|Woods & Fishes|Oddities) [➜→>] .+$");

	private static final int BTN_W = 62, BTN_H = 12;

	@Override
	public void init() {
		MenuSearch.init();
		CustomMenus.register(PARTY_FINDER, t -> PARTY_FINDER_TITLE.matcher(t).matches(), PartyFinderMenu::new);
		CustomMenus.register(AUCTIONS, t -> AUCTIONS_TITLE.matcher(t).matches(), AuctionsMenu::new);
		CustomMenus.register(BAZAAR, t -> BAZAAR_TITLE.matcher(t).matches(), BazaarMenu::new);
		KumoeCommands.sub(() -> literal("menus").then(literal("preview")
			.then(argument("menu", StringArgumentType.word())
				.suggests((ctx, builder) -> {
					for (String s : new String[] {"pf", "ah", "bazaar"}) if (s.startsWith(builder.getRemainingLowerCase())) builder.suggest(s);
					return builder.buildFuture();
				})
				.executes(ctx -> {
					String kind = StringArgumentType.getString(ctx, "menu");
					if (!MenuPreview.open(kind)) ctx.getSource().sendError(Component.literal("[Kumoe] Unknown menu: " + kind + " (pf, ah, bazaar)"));
					return Command.SINGLE_SUCCESS;
				}))));

		// "Custom view" above a vanilla menu after the player picked "Vanilla".
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!showSwitch(screen)) return;
			int x = btnX(screen), y = btnY(screen);
			Theme t = Theme.current;
			boolean hot = mx >= x && mx < x + BTN_W && my >= y && my < y + BTN_H;
			Draw.box(g, x, y, BTN_W, BTN_H, hot ? t.widgetHover() : t.widget(), hot ? t.accent() : Colors.withAlpha(t.border(), 0xFF));
			var font = Minecraft.getInstance().font;
			g.centeredText(font, "Custom view", x + BTN_W / 2, y + 2, t.text());
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (event.button() != 0 || !showSwitch(container)) return true;
				int x = btnX(container), y = btnY(container);
				if (event.x() < x || event.x() >= x + BTN_W || event.y() < y || event.y() >= y + BTN_H) return true;
				Sounds.click();
				CustomMenus.reopenCustom(container);
				return false;
			});
		});
	}

	private static boolean showSwitch(AbstractContainerScreen<?> screen) {
		return CustomMenus.vanillaChosen() && CustomMenus.hasSkin(ContainerHooks.title(screen));
	}

	private static int btnX(AbstractContainerScreen<?> screen) {
		return ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) - BTN_W;
	}

	private static int btnY(AbstractContainerScreen<?> screen) {
		return Math.max(0, ContainerHooks.top(screen) - BTN_H - 2);
	}
}
