package dev.janisfox.qol;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Wiki lookup key (unbound by default, set it in Controls): opens the wiki page of the hovered container item, or of
 * the held item when no screen is open, through the vanilla "open link" confirmation screen.
 */
public final class WikiLookup {
	public enum Site implements Named {
		OFFICIAL("Official wiki", "https://wiki.hypixel.net/"),
		FANDOM("Fandom wiki", "https://hypixel-skyblock.fandom.com/wiki/");

		private final String label, base;

		Site(String label, String base) {
			this.label = label;
			this.base = base;
		}

		@Override
		public String displayName() { return label; }
	}

	public static final Feature WIKI = Features.register(new Feature("qol.wiki", Category.QOL, "Wiki lookup")
		.description("Press the wiki key (set it in Controls) over an item to open its SkyBlock wiki page."));

	public static final EnumSetting<Site> SITE = Settings.register(
		new EnumSetting<>("qol.wiki.site", Category.QOL, "Wiki", Site.class, Site.OFFICIAL)
			.description("Which wiki to open.").parent(WIKI));

	// Example: "[Lvl 100] Ender Dragon" -> "Ender Dragon"
	private static final Pattern PET_LEVEL = Pattern.compile("^\\[Lvl \\d+\\]\\s*");
	// Example: "Withered Hyperion ✪✪✪✪✪➎" -> stars and master-star glyphs are removed
	private static final Pattern STARS = Pattern.compile("[\\s✪✦➊➋➌➍➎⚚]+$");

	private static KeyMapping wikiKey;

	private WikiLookup() {}

	public static void init() {
		wikiKey = Keys.register("key.kumoe.wiki", InputConstants.UNKNOWN.getValue());
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			while (wikiKey.consumeClick()) {
				if (mc.gui.screen() == null && mc.player != null && WIKI.isEnabled()) open(mc.player.getMainHandItem());
			}
		});
		ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (!WIKI.isEnabled() || !Keys.matches(wikiKey, event) || ItemSearch.isTyping()) return true;
				Slot hovered = ContainerHooks.hoveredSlot(container);
				if (hovered == null || !hovered.hasItem()) return true;
				open(hovered.getItem());
				return false;
			});
		});
	}

	/** Wiki page name of an item: display name without reforge, stars and pet level. */
	static String pageName(ItemStack stack) {
		String name = TextUtil.strip(stack.getHoverName().getString()).strip();
		name = PET_LEVEL.matcher(name).replaceFirst("");
		name = STARS.matcher(name).replaceFirst("");
		SkyBlockItem item = SkyBlockItem.of(stack);
		if (item != null && item.hasReforge()) {
			int space = name.indexOf(' ');
			if (space > 0 && name.substring(0, space).equalsIgnoreCase(item.reforge())) name = name.substring(space + 1);
		}
		return name.strip();
	}

	private static void open(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return;
		String name = pageName(stack);
		if (name.isEmpty()) return;
		String url = SITE.get().base + URLEncoder.encode(name.replace(' ', '_'), StandardCharsets.UTF_8);
		Minecraft mc = Minecraft.getInstance();
		Notify.toast("Wiki", name);
		ConfirmLinkScreen.confirmLinkNow(mc.gui.screen(), url, true);
	}
}
