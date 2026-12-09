package dev.janisfox.dungeons;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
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
 * Bigger overlay for the spirit leap menu: one card per head with class, name and status (alive / dead), and the card
 * number drawn on the head itself. Display only; the player still clicks the head in the real menu.
 */
final class SpiritLeap {
	// Container titles: "Spirit Leap", "Infinileap"
	private static final Pattern TITLE = Patterns.compile("dungeons.SpiritLeap.TITLE", "^(?:Spirit Leap|Infinileap)$");
	// Head name after stripping: "[MVP+] Name" or "Name"
	private static final Pattern HEAD_NAME = Patterns.compile("dungeons.SpiritLeap.HEAD_NAME", "^(?:\\[[^\\]]+\\] )?(\\w{3,16})$");

	private record Card(int slotIndex, String name, String cls, String level, boolean dead) {}

	private static AbstractContainerScreen<?> cachedScreen;
	private static boolean cachedMatch;
	private static long lastPlan;
	private static List<Card> cards = List.of();

	private SpiritLeap() {}

	static void init() {
		ContainerHooks.onRender(SpiritLeap::render);
		ContainerHooks.slotOverlay(SpiritLeap::slot);
	}

	private static boolean active(AbstractContainerScreen<?> screen) {
		if (screen != cachedScreen) {
			cachedScreen = screen;
			cachedMatch = TITLE.matcher(ContainerHooks.title(screen)).matches();
			lastPlan = 0;
			cards = List.of();
		}
		return cachedMatch && DungeonSettings.SPIRIT_LEAP.isEnabled() && SkyBlock.island() == Island.CATACOMBS;
	}

	private static void plan(AbstractContainerScreen<?> screen) {
		long now = System.currentTimeMillis();
		if (now - lastPlan < 250) return;
		lastPlan = now;
		List<Card> out = new ArrayList<>(5);
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			if (st.isEmpty() || !LoreUtil.path(st).equals("player_head")) continue;
			Matcher m = HEAD_NAME.matcher(LoreUtil.name(st));
			if (!m.matches()) continue;
			String name = m.group(1);
			DungeonRoster.Member member = null;
			for (DungeonRoster.Member r : DungeonRoster.members()) if (r.name().equals(name)) member = r;
			String cls = member != null ? member.cls() : DungeonRoster.classOf(name) == null ? "" : DungeonRoster.classOf(name);
			boolean dead = member != null && member.dead();
			if (!dead) for (String l : LoreUtil.lore(st)) if (l.contains("DEAD") || l.contains("Dead")) dead = true;
			out.add(new Card(s.index, name, cls, member == null ? "" : member.level(), dead));
		}
		cards = out;
	}

	private static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!active(screen)) return;
		plan(screen);
		if (cards.isEmpty()) return;
		Font font = Minecraft.getInstance().font;
		Theme t = Theme.current;
		int cw = 110, ch = 26, gap = 4;
		int total = cards.size() * cw + (cards.size() - 1) * gap;
		int x = (screen.width - total) / 2;
		int y = Math.max(4, ContainerHooks.top(screen) - ch - 8);
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			int cx = x + i * (cw + gap);
			int accent = 0xFF000000 | DungeonRoster.color(c.cls());
			Draw.box(g, cx, y, cw, ch, Colors.withAlpha(t.panel(), 0xE0), c.dead() ? t.danger() : t.border());
			Draw.rect(g, cx, y, 3, ch, accent);
			g.text(font, (i + 1) + "  " + c.name(), cx + 8, y + 4, c.dead() ? t.textMuted() : t.text(), true);
			String sub = c.dead() ? "DEAD" : (c.cls().isEmpty() ? "?" : c.cls() + (c.level().isEmpty() ? "" : " " + c.level()));
			g.text(font, sub, cx + 8, y + 15, c.dead() ? t.danger() : accent, true);
		}
	}

	private static void slot(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (!active(screen) || screen != cachedScreen) return;
		for (int i = 0; i < cards.size(); i++) {
			Card c = cards.get(i);
			if (c.slotIndex() != slot.index) continue;
			int color = 0xFF000000 | DungeonRoster.color(c.cls());
			Draw.border(g, slot.x, slot.y, 16, 16, c.dead() ? Theme.current.danger() : color);
			g.text(Minecraft.getInstance().font, String.valueOf(i + 1), slot.x + 1, slot.y + 1, 0xFFFFFFFF, true);
			return;
		}
	}
}
