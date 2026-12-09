package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Party finder overlay: parses party / applicant item lore, draws a small level number on each slot, highlights
 * parties by the settings and shows a member panel for the hovered slot. Display only, no API calls.
 */
final class PartyFinderOverlay {
	// Container titles: "Party Finder", "Party Applicants", "Your Party", "Party Members"
	private static final Pattern TITLE = Patterns.compile("dungeons.PartyFinderOverlay.TITLE", "Party Finder|Applicants|Your Party|Party Members");
	// Lore: " Catacombs Level: 42"
	private static final Pattern CATA = Patterns.compile("dungeons.PartyFinderOverlay.CATA", "^\\s*(?:Catacombs|Dungeon) Level: (\\d+).*$");
	// Lore: " Dungeon Level Required: 24" / "Catacombs Level Required: 24+"
	private static final Pattern CATA_REQ = Patterns.compile("dungeons.PartyFinderOverlay.CATA_REQ", "^\\s*(?:Catacombs|Dungeon) Level Required: (\\d+).*$");
	// Lore: " Janis: Archer (Lvl 34)" or "Archer (Lvl 34)" or " [MVP+] Janis: Mage (34)"
	private static final Pattern MEMBER = Patterns.compile("dungeons.PartyFinderOverlay.MEMBER", "^\\s*(?:\\[[^\\]]+\\] )?(?:(\\w{1,16}): )?(Archer|Berserk|Healer|Mage|Tank) \\((?:Lvl )?(\\d+)\\)\\s*$");
	// Lore: "Dungeon: The Catacombs"
	private static final Pattern DUNGEON = Patterns.compile("dungeons.PartyFinderOverlay.DUNGEON", "^\\s*Dungeon: (.+)$");
	// Lore: "Floor: Floor VII"
	private static final Pattern FLOOR = Patterns.compile("dungeons.PartyFinderOverlay.FLOOR", "^\\s*Floor: (.+)$");
	// Lore: "Note: need S+"
	private static final Pattern NOTE = Patterns.compile("dungeons.PartyFinderOverlay.NOTE", "^\\s*Note: (.+)$");
	// Lore: "Secrets: 12,345" (only if the lore shows it)
	private static final Pattern SECRETS = Patterns.compile("dungeons.PartyFinderOverlay.SECRETS", "^\\s*(?:Total )?Secrets(?: Found)?: ([\\d,]+)\\s*$");

	record Member(String name, String cls, int level) {}

	record Info(String dungeon, String floor, String note, int cata, int required, String secrets, List<Member> members, int minLevel) {
		boolean empty() {
			return members.isEmpty() && cata < 0 && dungeon.isEmpty();
		}

		boolean hasClass(String cls) {
			for (Member m : members) if (m.cls.equalsIgnoreCase(cls)) return true;
			return false;
		}
	}

	private static final Map<ItemStack, Info> CACHE = new WeakHashMap<>();
	private static AbstractContainerScreen<?> cachedScreen;
	private static boolean cachedMatch;

	private PartyFinderOverlay() {}

	static void init() {
		ContainerHooks.slotOverlay(PartyFinderOverlay::slot);
		ContainerHooks.onRender(PartyFinderOverlay::panel);
	}

	private static boolean relevant(AbstractContainerScreen<?> screen) {
		if (screen != cachedScreen) {
			cachedScreen = screen;
			cachedMatch = TITLE.matcher(ContainerHooks.title(screen)).find();
		}
		return cachedMatch && DungeonSettings.PARTY_FINDER.isEnabled() && SkyBlock.inSkyBlock();
	}

	private static Info info(ItemStack stack) {
		if (stack.isEmpty()) return null;
		Info cached = CACHE.get(stack);
		if (cached != null) return cached;
		Info parsed = parse(LoreUtil.lore(stack));
		CACHE.put(stack, parsed);
		return parsed;
	}

	private static Info parse(List<String> lore) {
		String dungeon = "", floor = "", note = "", secrets = "";
		int cata = -1, req = -1;
		List<Member> members = new ArrayList<>();
		for (String line : lore) {
			Matcher m;
			if ((m = CATA_REQ.matcher(line)).matches()) req = Integer.parseInt(m.group(1));
			else if ((m = CATA.matcher(line)).matches()) cata = Integer.parseInt(m.group(1));
			else if ((m = MEMBER.matcher(line)).matches()) members.add(new Member(m.group(1) == null ? "" : m.group(1), m.group(2), Integer.parseInt(m.group(3))));
			else if ((m = DUNGEON.matcher(line)).matches()) dungeon = m.group(1).trim();
			else if ((m = FLOOR.matcher(line)).matches()) floor = m.group(1).trim();
			else if ((m = NOTE.matcher(line)).matches()) note = m.group(1).trim();
			else if ((m = SECRETS.matcher(line)).matches()) secrets = m.group(1);
		}
		int min = cata;
		if (min < 0) for (Member mem : members) min = min < 0 ? mem.level : Math.min(min, mem.level);
		return new Info(dungeon, floor, note, cata, req, secrets, members, min);
	}

	private static void slot(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!relevant(screen) || !ContainerHooks.isContainerSlot(slot)) return;
		Info info = info(slot.getItem());
		if (info == null || info.empty()) return;
		Theme t = Theme.current;
		int x = slot.x, y = slot.y;

		var wanted = DungeonSettings.WANTED_CLASS.get();
		if (wanted != DungeonSettings.DungeonClass.ANY && !info.members.isEmpty() && !info.hasClass(wanted.displayName())) {
			Draw.rect(g, x, y, 16, 16, Colors.withAlpha(t.success(), 0x55));
		}
		int min = DungeonSettings.MIN_CATA.get();
		boolean low = min > 0 && info.minLevel >= 0 && info.minLevel < min;
		if (low) Draw.border(g, x, y, 16, 16, t.danger());

		if (info.minLevel >= 0) {
			Font font = Minecraft.getInstance().font;
			String s = String.valueOf(info.minLevel);
			g.pose().pushMatrix();
			g.pose().translate(x + 16, y + 16 - 6);
			g.pose().scale(0.7f, 0.7f);
			g.text(font, s, -font.width(s), 0, low ? t.danger() : t.text(), true);
			g.pose().popMatrix();
		}
	}

	private static int classColor(String cls) {
		return switch (cls) {
			case "Archer" -> 0xFFFFAA00;
			case "Berserk" -> 0xFFFF5555;
			case "Healer" -> 0xFF55FF55;
			case "Mage" -> 0xFF55FFFF;
			case "Tank" -> 0xFF00AA00;
			default -> 0xFFAAAAAA;
		};
	}

	private static void panel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!relevant(screen)) return;
		Slot hovered = ContainerHooks.hoveredSlot(screen);
		if (hovered == null || !ContainerHooks.isContainerSlot(hovered)) return;
		Info info = info(hovered.getItem());
		if (info == null || info.empty()) return;

		Theme t = Theme.current;
		Font font = Minecraft.getInstance().font;
		List<String> head = new ArrayList<>(4);
		if (!info.dungeon.isEmpty() || !info.floor.isEmpty()) head.add((info.dungeon + " " + info.floor).trim());
		if (info.cata >= 0) head.add("Catacombs " + info.cata);
		if (info.required >= 0) head.add("Requires cata " + info.required);
		if (!info.secrets.isEmpty()) head.add("Secrets " + info.secrets);
		if (!info.note.isEmpty()) head.add("Note: " + info.note);

		int w = 100;
		for (String s : head) w = Math.max(w, font.width(s));
		for (Member m : info.members) w = Math.max(w, font.width(m.name + "  " + m.cls + " " + m.level) + 10);
		w = Math.min(w, 220);
		int rows = head.size() + info.members.size();
		int h = 10 + rows * 11 + (head.isEmpty() || info.members.isEmpty() ? 0 : 3);
		int x = ContainerHooks.left(screen) + ContainerHooks.imageWidth(screen) + 4 + 10;
		if (x + w + 10 > g.guiWidth()) x = Math.max(2, ContainerHooks.left(screen) - w - 14);
		int y = Math.max(2, Math.min(ContainerHooks.top(screen), g.guiHeight() - h - 2));
		w += 10;
		Draw.box(g, x, y, w, h, t.panel(), t.border());
		int cy = y + 5;
		for (String s : head) {
			g.text(font, font.plainSubstrByWidth(s, w - 10), x + 5, cy, s.startsWith("Note") ? t.textMuted() : t.text());
			cy += 11;
		}
		if (!head.isEmpty() && !info.members.isEmpty()) {
			Draw.rect(g, x + 5, cy, w - 10, 1, t.border());
			cy += 3;
		}
		int min = DungeonSettings.MIN_CATA.get();
		for (Member m : info.members) {
			g.text(font, m.name.isEmpty() ? "?" : m.name, x + 5, cy, t.text());
			String right = m.cls + " " + m.level;
			g.text(font, right, x + w - 5 - font.width(right), cy, min > 0 && m.level < min ? t.danger() : classColor(m.cls));
			cy += 11;
		}
	}
}
