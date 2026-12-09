package dev.janisfox.dungeons;

import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Colors;
import dev.janisfox.ui.Draw;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Opt-in, highlight-only terminal helper for F7/M7. Once per tick the open terminal is analysed into a per-slot
 * mark; the slot overlay only draws that mark. It never clicks, cancels clicks or sends anything.
 */
final class TerminalSolvers {
	// Titles: "Click in order!", "Click the button on time!", "Select all the RED items!", "What starts with: 'B'?", "Correct all the panes!", "Change all to same color!"
	private static final Pattern ORDER = Patterns.compile("dungeons.TerminalSolvers.ORDER", "^Click in order!$");
	private static final Pattern COLOR = Patterns.compile("dungeons.TerminalSolvers.COLOR", "^Select all the (.+) items!$");
	private static final Pattern STARTS = Patterns.compile("dungeons.TerminalSolvers.STARTS", "^What starts with: '(.)'\\?$");
	private static final Pattern PANES = Patterns.compile("dungeons.TerminalSolvers.PANES", "^Correct all the panes!$");
	private static final Pattern TIMING = Patterns.compile("dungeons.TerminalSolvers.TIMING", "^Click the button on time!$");
	private static final Pattern SAME = Patterns.compile("dungeons.TerminalSolvers.SAME", "^Change all to same color!$");

	/** Click order of the "same color" panes (verify): red, orange, yellow, green, blue. */
	private static final String[] CYCLE = {"red_stained_glass_pane", "orange_stained_glass_pane", "yellow_stained_glass_pane",
		"green_stained_glass_pane", "blue_stained_glass_pane"};
	private static final String[] COLORS = {"light_blue", "light_gray", "white", "orange", "magenta", "yellow", "lime", "pink",
		"gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
	private static final String[] NUMBERS = new String[60];

	static {
		for (int i = 0; i < NUMBERS.length; i++) NUMBERS[i] = String.valueOf(i);
	}

	private static AbstractContainerScreen<?> planScreen;
	private static byte[] kind = new byte[0]; // 0 none, 1 primary, 2 secondary
	private static int[] label = new int[0];  // number drawn on the slot, 0 = none

	private TerminalSolvers() {}

	static void init() {
		Safe.endTick(mc -> plan(mc));
		ContainerHooks.slotOverlay(TerminalSolvers::slot);
	}

	private static void plan(Minecraft mc) {
		planScreen = null;
		if (!DungeonSettings.TERMINALS.isEnabled() || SkyBlock.island() != Island.CATACOMBS) return;
		if (!(mc.gui.screen() instanceof AbstractContainerScreen<?> screen)) return;
		String title = ContainerHooks.title(screen);
		int n = screen.getMenu().slots.size();
		if (kind.length != n) {
			kind = new byte[n];
			label = new int[n];
		}
		Arrays.fill(kind, (byte) 0);
		Arrays.fill(label, 0);

		Matcher m;
		boolean ok = true;
		if (ORDER.matcher(title).matches()) order(screen);
		else if ((m = COLOR.matcher(title)).matches()) byColor(screen, m.group(1));
		else if ((m = STARTS.matcher(title)).matches()) startsWith(screen, m.group(1).toLowerCase(Locale.ROOT));
		else if (PANES.matcher(title).matches()) panes(screen);
		else if (SAME.matcher(title).matches()) sameColor(screen);
		else if (DungeonSettings.TIMING_TERMINAL.get() && TIMING.matcher(title).matches()) timing(screen);
		else ok = false;
		if (ok) planScreen = screen;
	}

	private static boolean isPane(String path) {
		return path.endsWith("glass_pane");
	}

	/** Next N red panes by their stack size (the number on the pane). */
	private static void order(AbstractContainerScreen<?> screen) {
		int count = DungeonSettings.NEXT_COUNT.get();
		int last = 0;
		for (int pass = 0; pass < count; pass++) {
			Slot best = null;
			int bestN = Integer.MAX_VALUE;
			for (Slot s : ContainerHooks.containerSlots(screen)) {
				ItemStack st = s.getItem();
				if (st.isEmpty() || !LoreUtil.path(st).equals("red_stained_glass_pane")) continue;
				int c = st.getCount();
				if (c > last && c < bestN) {
					bestN = c;
					best = s;
				}
			}
			if (best == null) return;
			kind[best.index] = (byte) (pass == 0 ? 1 : 2);
			label[best.index] = Math.min(bestN, NUMBERS.length - 1);
			last = bestN;
		}
	}

	private static String colorOf(String path) {
		if (path.equals("bone_meal")) return "white";
		if (path.equals("ink_sac")) return "black";
		if (path.equals("lapis_lazuli")) return "blue";
		if (path.equals("cocoa_beans")) return "brown";
		for (String c : COLORS) if (path.startsWith(c + "_")) return c;
		return "";
	}

	private static void byColor(AbstractContainerScreen<?> screen, String wanted) {
		String w = wanted.toLowerCase(Locale.ROOT).trim().replace(' ', '_');
		if (w.equals("silver")) w = "light_gray";
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			if (st.isEmpty() || st.hasFoil()) continue;
			String path = LoreUtil.path(st);
			if (isPane(path)) continue;
			if (colorOf(path).equals(w)) kind[s.index] = 1;
		}
	}

	private static void startsWith(AbstractContainerScreen<?> screen, String letter) {
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			if (st.isEmpty() || st.hasFoil() || isPane(LoreUtil.path(st))) continue;
			if (LoreUtil.name(st).toLowerCase(Locale.ROOT).startsWith(letter)) kind[s.index] = 1;
		}
	}

	private static void panes(AbstractContainerScreen<?> screen) {
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			if (!st.isEmpty() && LoreUtil.path(st).equals("red_stained_glass_pane")) kind[s.index] = 1;
		}
	}

	/** The lime pane is the target of the timing terminal (layout from memory, verify in game). */
	private static void timing(AbstractContainerScreen<?> screen) {
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			if (!st.isEmpty() && LoreUtil.path(st).equals("lime_stained_glass_pane")) kind[s.index] = 1;
		}
	}

	/** True if {@code title} is one of the floor 7 terminal menus. */
	static boolean isTerminalTitle(String title) {
		return ORDER.matcher(title).matches() || COLOR.matcher(title).matches() || STARTS.matcher(title).matches()
			|| PANES.matcher(title).matches() || SAME.matcher(title).matches() || TIMING.matcher(title).matches();
	}

	private static int cycleIndex(String path) {
		for (int i = 0; i < CYCLE.length; i++) if (CYCLE[i].equals(path)) return i;
		return -1;
	}

	/** Target = the most common color; every other pane shows the clicks needed to reach it. */
	private static void sameColor(AbstractContainerScreen<?> screen) {
		int[] counts = new int[CYCLE.length];
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			int i = st.isEmpty() ? -1 : cycleIndex(LoreUtil.path(st));
			if (i >= 0) counts[i]++;
		}
		int target = 0;
		for (int i = 1; i < counts.length; i++) if (counts[i] > counts[target]) target = i;
		for (Slot s : ContainerHooks.containerSlots(screen)) {
			ItemStack st = s.getItem();
			int i = st.isEmpty() ? -1 : cycleIndex(LoreUtil.path(st));
			if (i < 0) continue;
			int clicks = Math.floorMod(target - i, CYCLE.length);
			if (clicks > 0) {
				kind[s.index] = 1;
				label[s.index] = clicks;
			}
		}
	}

	private static void slot(AbstractContainerScreen<?> screen, Slot slot, GuiGraphicsExtractor g) {
		if (planScreen != screen || slot.index >= kind.length) return;
		byte k = kind[slot.index];
		if (k == 0) return;
		Theme t = Theme.current;
		Draw.rect(g, slot.x, slot.y, 16, 16, Colors.withAlpha(t.accent(), k == 1 ? 0x80 : 0x40));
		Draw.border(g, slot.x, slot.y, 16, 16, t.accent());
		int num = label[slot.index];
		if (num > 0) {
			Font font = Minecraft.getInstance().font;
			String s = NUMBERS[Math.min(num, NUMBERS.length - 1)];
			g.text(font, s, slot.x + 8 - font.width(s) / 2, slot.y + 4, 0xFFFFFFFF, true);
		}
	}
}
