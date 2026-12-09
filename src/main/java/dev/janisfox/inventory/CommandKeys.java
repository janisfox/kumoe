package dev.janisfox.inventory;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.blaze3d.platform.InputConstants;

import dev.janisfox.config.ActionSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/**
 * Command and warp keybinds. Each of the {@value #SLOTS} slots is a key (on the Keybinds page, unbound by default), a
 * command and an optional context: islands, dungeon classes and held items the key is limited to. One key press sends exactly one
 * command. The whole set (commands and contexts, not the keys) can be copied to the clipboard as text and pasted back,
 * which is how profiles are shared.
 */
public final class CommandKeys {
	public static final Feature KEYS = Features.register(new Feature("inventory.command_keys", Category.INVENTORY, "Command keybinds")
		.description("Bind keys to commands such as /warp hub. One key press runs one command; each can be limited to islands or held items."));

	private static final int SLOTS = 8;

	private static final KeybindSetting[] KEY = new KeybindSetting[SLOTS];
	private static final StringSetting[] COMMAND = new StringSetting[SLOTS];
	private static final StringSetting[] ISLANDS = new StringSetting[SLOTS];
	private static final StringSetting[] HOLDING = new StringSetting[SLOTS];
	private static final StringSetting[] CLASS = new StringSetting[SLOTS];
	// Example (dungeon tab list): "[320] Steve (Mage XXVI)" or "[320] Steve (Berserk L)"; own name filled in at use
	private static final Pattern TAB_CLASS = Patterns.compile("inventory.CommandKeys.TAB_CLASS", "^(?:\\[\\d+\\] )?(?:\\S+ )?(\\w{3,16}) \\((Healer|Mage|Berserk|Archer|Tank)(?: [IVXL]+)?\\)");

	private CommandKeys() {}

	public static void init() {
		for (int i = 0; i < SLOTS; i++) {
			int n = i + 1;
			KEY[i] = Settings.register(new KeybindSetting("command_" + n, "Command key " + n, InputConstants.UNKNOWN.getValue())
				.description("Runs the command of slot " + n + " from the Inventory settings."));
			COMMAND[i] = Settings.register(new StringSetting("inventory.command_keys." + n + ".command", Category.INVENTORY, "Command " + n, "")
				.allowEmpty().placeholder("/warp hub").maxLength(128).parent(KEYS));
			ISLANDS[i] = Settings.register(new StringSetting("inventory.command_keys." + n + ".islands", Category.INVENTORY, "Islands " + n, "")
				.allowEmpty().placeholder("hub, garden (empty = anywhere)").maxLength(128).parent(KEYS));
			HOLDING[i] = Settings.register(new StringSetting("inventory.command_keys." + n + ".holding", Category.INVENTORY, "Holding " + n, "")
				.allowEmpty().placeholder("item id or name part (empty = anything)").maxLength(128).parent(KEYS));
			CLASS[i] = Settings.register(new StringSetting("inventory.command_keys." + n + ".class", Category.INVENTORY, "Dungeon class " + n, "")
				.allowEmpty().placeholder("mage, healer (empty = any class)").maxLength(64).parent(KEYS));
			int slot = i;
			KEY[i].onPress(() -> press(slot));
		}
		Settings.register(new ActionSetting("inventory.command_keys.copy", Category.INVENTORY, "Share command keys", "Copy as text",
			CommandKeys::copy).description("Copies all slots (command, islands, holding) to the clipboard.").parent(KEYS));
		Settings.register(new ActionSetting("inventory.command_keys.paste", Category.INVENTORY, "Import command keys", "Paste from clipboard",
			CommandKeys::paste).description("Replaces the slots with text copied by 'Copy as text'. Keys stay as you bound them.").parent(KEYS));
	}

	private static void press(int slot) {
		if (!KEYS.isEnabled() || !SkyBlock.inSkyBlock()) return;
		String command = COMMAND[slot].get();
		if (command.isBlank() || !inContext(slot)) return;
		CommandSender.send(command.startsWith("/") ? command : "/" + command);
	}

	private static boolean inContext(int slot) {
		String islands = ISLANDS[slot].get().strip();
		if (!islands.isEmpty()) {
			String here = (SkyBlock.island().displayName + "|" + SkyBlock.island().name()).toLowerCase(Locale.ROOT);
			boolean ok = false;
			for (String part : islands.toLowerCase(Locale.ROOT).split(",")) {
				String p = part.strip();
				if (!p.isEmpty() && (here.contains(p) || p.equals(SkyBlock.islandName().toLowerCase(Locale.ROOT)))) ok = true;
			}
			if (!ok) return false;
		}
		String classes = CLASS[slot].get().strip();
		if (!classes.isEmpty()) {
			String mine = dungeonClass();
			boolean ok = false;
			for (String part : classes.toLowerCase(Locale.ROOT).split(",")) {
				if (!part.isBlank() && part.strip().equals(mine)) ok = true;
			}
			if (!ok) return false;
		}
		String holding = HOLDING[slot].get().strip();
		if (!holding.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return false;
			ItemStack held = mc.player.getMainHandItem();
			String hay = (SkyBlockItem.idOf(held) + "|" + TextUtil.strip(held.getHoverName().getString())).toLowerCase(Locale.ROOT);
			boolean ok = false;
			for (String part : holding.toLowerCase(Locale.ROOT).split(",")) {
				String p = part.strip();
				if (!p.isEmpty() && hay.contains(p)) ok = true;
			}
			return ok;
		}
		return true;
	}

	/** Own dungeon class in lower case (from the tab list), empty when not in a dungeon or unknown. */
	private static String dungeonClass() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return "";
		String me = mc.player.getGameProfile().name();
		for (String line : SkyBlock.tabLines()) {
			Matcher m = TAB_CLASS.matcher(TextUtil.strip(line).strip());
			if (m.find() && m.group(1).equalsIgnoreCase(me)) return m.group(2).toLowerCase(Locale.ROOT);
		}
		return "";
	}

	/** One line per non-empty slot: {@code slot<TAB>command<TAB>islands<TAB>holding<TAB>class}. */
	private static void copy() {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < SLOTS; i++) {
			if (COMMAND[i].get().isBlank()) continue;
			sb.append(i + 1).append('\t').append(COMMAND[i].get()).append('\t')
				.append(ISLANDS[i].get()).append('\t').append(HOLDING[i].get()).append('\t').append(CLASS[i].get()).append('\n');
		}
		Minecraft.getInstance().keyboardHandler.setClipboard(sb.toString());
		Notify.toast("Command keys", "Copied to the clipboard.");
	}

	private static void paste() {
		String text = Minecraft.getInstance().keyboardHandler.getClipboard();
		int applied = 0;
		for (String line : text.split("\\R")) {
			String[] f = line.split("\t", -1);
			if (f.length < 2) continue;
			try {
				int slot = Integer.parseInt(f[0].strip()) - 1;
				if (slot < 0 || slot >= SLOTS) continue;
				COMMAND[slot].set(f[1]);
				ISLANDS[slot].set(f.length > 2 ? f[2] : "");
				HOLDING[slot].set(f.length > 3 ? f[3] : "");
				CLASS[slot].set(f.length > 4 ? f[4] : "");
				applied++;
			} catch (NumberFormatException ignored) {
				// not a data line
			}
		}
		Notify.toast("Command keys", applied == 0 ? "The clipboard has no command keys." : "Imported " + applied + " slots.");
	}
}
