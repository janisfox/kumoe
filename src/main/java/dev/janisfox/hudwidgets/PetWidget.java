package dev.janisfox.hudwidgets;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;

/**
 * Current pet, from the tab list pet widget (name, level, XP) with the chat messages as fallback. The last pet is
 * saved so the widget is filled right after logging in.
 */
final class PetWidget {
	/** Tab list: {@code "[Lvl 100] Golden Dragon"}, optionally prefixed {@code "Pet: "}. */
	private static final Pattern TAB_PET = Patterns.compile("hudwidgets.PetWidget.TAB_PET", "^(?:Pet:\\s*)?\\[Lvl (\\d+)\\] (.+?)$");
	/** Tab list XP row: {@code "1,234/5,000 XP (24.7%)"}, {@code "XP: 1.2k/5k"}. */
	private static final Pattern TAB_XP = Patterns.compile("hudwidgets.PetWidget.TAB_XP", "^(?:\\w+ )?(?:XP: )?([\\d,.]+[kKmMbB]?/[\\d,.]+[kKmMbB]?)(?: XP)?(?: \\(([\\d.]+)%\\))?$");
	private static final Pattern TAB_MAX = Patterns.compile("hudwidgets.PetWidget.TAB_MAX", "^.*MAX LEVEL.*$");
	/** Chat: {@code "You summoned your Golden Dragon!"}. */
	private static final Pattern SUMMONED = Patterns.compile("hudwidgets.PetWidget.SUMMONED", "^You summoned your (.+)!$");
	/** Chat: {@code "Autopet equipped your [Lvl 100] Golden Dragon! VIEW RULE"}. */
	private static final Pattern AUTOPET = Patterns.compile("hudwidgets.PetWidget.AUTOPET", "^Autopet equipped your \\[Lvl (\\d+)\\] (.+?)!(?: VIEW RULE)?$");
	/** Chat: {@code "You despawned your Golden Dragon!"}. */
	private static final Pattern DESPAWNED = Patterns.compile("hudwidgets.PetWidget.DESPAWNED", "^You despawned your (.+)!$");

	static final class PetData {
		String name = "";
		int level;
		int color = 0xAAAAAA;
		String xp = "";
		boolean max;
	}

	static final Feature FEATURE = Features.register(new Feature("hud.pet", Category.HUD, "Pet display")
		.description("Your current pet with level and XP progress."));
	static final BoolSetting SHOW_XP = Settings.register(new BoolSetting("hud.pet.xp", Category.HUD, "Show XP progress", true).parent(FEATURE));

	private static final DataStore<PetData> STORE = DataStore.of("hud_pet", PetData.class, PetData::new);

	private PetWidget() {}

	static void init() {
		ChatHooks.onChat(SUMMONED, m -> set(m.group(1), 0, null));
		ChatHooks.onChat(AUTOPET, m -> set(m.group(2), Integer.parseInt(m.group(1)), null));
		ChatHooks.onChat(DESPAWNED, m -> {
			STORE.set(new PetData());
		});
		TextHud.of("hud.pet", "Pet", PetWidget::lines)
			.refreshTicks(20)
			.minWidth(90)
			.at(0.01f, 0.48f)
			.showWhen(() -> FEATURE.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	private static void set(String name, int level, String xp) {
		PetData d = STORE.get();
		if (!name.equals(d.name)) {
			d.color = 0xAAAAAA; // rarity unknown until the tab list shows it
			d.max = false;
			d.xp = "";
		}
		d.name = name;
		if (level > 0) d.level = level;
		if (xp != null) d.xp = xp;
		STORE.markDirty();
	}

	private static List<Component> lines() {
		readTab();
		PetData d = STORE.get();
		if (d.name.isEmpty()) return List.of();
		List<Component> out = new ArrayList<>(2);
		out.add(Component.literal((d.level > 0 ? "[Lvl " + d.level + "] " : "") + d.name).withColor(d.color));
		if (SHOW_XP.enabled()) {
			if (d.max) out.add(Component.literal("§6MAX LEVEL"));
			else if (!d.xp.isEmpty()) out.add(Component.literal("§7" + d.xp));
		}
		return out;
	}

	/** Updates the stored pet from the tab list pet widget, if it is showing. */
	private static void readTab() {
		List<String> tab = SkyBlock.tabLines();
		for (int i = 0; i < tab.size(); i++) {
			Matcher m = TAB_PET.matcher(tab.get(i));
			if (!m.matches()) continue;
			PetData d = STORE.get();
			String name = m.group(2);
			int level = Integer.parseInt(m.group(1));
			String xp = "";
			boolean max = false;
			for (int j = i + 1; j < Math.min(tab.size(), i + 5); j++) {
				String row = tab.get(j);
				Matcher x = TAB_XP.matcher(row);
				if (x.matches()) {
					xp = x.group(1) + (x.group(2) != null ? " (" + x.group(2) + "%)" : "");
					break;
				}
				if (TAB_MAX.matcher(row).matches()) {
					max = true;
					break;
				}
			}
			int color = rarityColor(tab.get(i), name);
			if (!name.equals(d.name) || level != d.level || max != d.max || !xp.equals(d.xp) || color != d.color) {
				d.name = name;
				d.level = level;
				d.xp = xp;
				d.max = max;
				d.color = color;
				STORE.markDirty();
			}
			return;
		}
	}

	/** Color of the pet name in the tab list entry (the rarity color), or the stored/gray one. */
	private static int rarityColor(String cleanLine, String petName) {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener conn = mc.getConnection();
		if (conn == null) return STORE.get().color;
		Collection<PlayerInfo> players = conn.getListedOnlinePlayers();
		for (PlayerInfo p : players) {
			Component display = p.getTabListDisplayName();
			if (display == null) continue;
			String raw = display.getString();
			if (!raw.contains(petName)) continue;
			int[] found = {-1};
			display.visit((style, text) -> {
				TextColor c = style.getColor();
				if (c != null && !text.isBlank()) found[0] = c.getValue();
				return Optional.empty();
			}, net.minecraft.network.chat.Style.EMPTY);
			if (found[0] >= 0) return found[0];
			int idx = raw.lastIndexOf('§', raw.indexOf(petName));
			if (idx >= 0 && idx + 1 < raw.length()) {
				int c = legacyColor(raw.charAt(idx + 1));
				if (c >= 0) return c;
			}
			break;
		}
		return STORE.get().name.equals(petName) ? STORE.get().color : 0xAAAAAA;
	}

	/** RGB of a legacy color code character, or -1. */
	private static int legacyColor(char code) {
		return switch (Character.toLowerCase(code)) {
			case '0' -> 0x000000;
			case '1' -> 0x0000AA;
			case '2' -> 0x00AA00;
			case '3' -> 0x00AAAA;
			case '4' -> 0xAA0000;
			case '5' -> 0xAA00AA;
			case '6' -> 0xFFAA00;
			case '7' -> 0xAAAAAA;
			case '8' -> 0x555555;
			case '9' -> 0x5555FF;
			case 'a' -> 0x55FF55;
			case 'b' -> 0x55FFFF;
			case 'c' -> 0xFF5555;
			case 'd' -> 0xFF55FF;
			case 'e' -> 0xFFFF55;
			case 'f' -> 0xFFFFFF;
			default -> -1;
		};
	}
}
