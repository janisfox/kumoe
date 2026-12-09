package dev.janisfox.misc;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.Safe;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Experimentation table solvers: Chronomatron, Ultrasequencer and Superpairs. They only outline slots; the player
 * clicks. Menu titles and item names are from memory and kept in constants so they are easy to fix.
 */
final class Experiments {
	private static final String CHRONOMATRON = "Chronomatron";
	private static final String ULTRASEQUENCER = "Ultrasequencer";
	private static final String SUPERPAIRS = "Superpairs";
	/** Phase item names: {@code "Remember the pattern!"} while showing, {@code "Timer: 12s"} while repeating. */
	private static final String REMEMBER = "Remember the";
	private static final String TIMER = "Timer";

	/** Chat: {@code "You claimed the Superpairs rewards!"}. */
	private static final Pattern CLAIM = Patterns.compile("misc.Experiments.CLAIM", "^You claimed the (\\S+) rewards!$");
	/** Chat: {@code "XX ULTRA-RARE BOOK! XX"} (the obfuscated XX are plain text once stripped). */
	private static final Pattern ULTRA = Patterns.compile("misc.Experiments.ULTRA", "ULTRA-RARE BOOK!");
	/** Chat reward line: {@code " +149k Enchanting Exp"}. */
	private static final Pattern EXP = Patterns.compile("misc.Experiments.EXP", "^\\s*\\+\\s*([\\d,.]+[kKmMbB]?) Enchanting Exp");

	/** Dry streak counters, remembered per profile. */
	static final class Streak {
		int attempts;
		double xp;
	}

	private static DataStore<Streak> streak;

	private enum Phase { NONE, SHOW, REPLAY }

	private static String active = "";
	private static Phase phase = Phase.NONE;
	/** Chronomatron: slots lit during the current show phase, and the finished sequence. */
	private static final List<Integer> CURRENT = new ArrayList<>(), SEQUENCE = new ArrayList<>();
	private static int lastLit = -1;
	/** Ultrasequencer: slot by order number minus one. */
	private static final Map<Integer, Integer> ORDER = new HashMap<>();
	private static int[] ordered = new int[0];
	private static int next;
	/** Superpairs: key of the item last seen face up in each slot. */
	private static final String[] KNOWN = new String[54];
	private static final boolean[] HIGHLIGHT = new boolean[54];
	private static int nextSlot = -1;

	private Experiments() {}

	static void init() {
		streak = DataStore.ofProfile("misc_experiment_streak", Streak.class, Streak::new);
		ChatHooks.onChat(CLAIM, m -> {
			if (!MiscModule.DRY_STREAK.isEnabled()) return;
			if (m.group(1).equalsIgnoreCase("Superpairs")) streak.get().attempts++;
			streak.markDirty();
		});
		ChatHooks.onChat(EXP, m -> {
			if (!MiscModule.DRY_STREAK.isEnabled()) return;
			double v = TextUtil.parseNumber(m.group(1));
			if (!Double.isNaN(v)) streak.get().xp += v;
			streak.markDirty();
		});
		ChatHooks.onChat(ULTRA, m -> {
			if (!MiscModule.DRY_STREAK.isEnabled()) return;
			Streak s = streak.get();
			Notify.chat("Ultra-rare book after " + s.attempts + " Superpairs and " + TextUtil.formatCoinsShort(s.xp) + " Enchanting XP.");
			s.attempts = 0;
			s.xp = 0;
			streak.markDirty();
		});
		TextHud.of("misc.experiment_streak", "Experiment dry streak", () -> List.of(
				Component.literal("§7Superpairs: §f" + streak.get().attempts),
				Component.literal("§7Enchanting XP: §f" + TextUtil.formatCoinsShort(streak.get().xp))))
			.title("Ultra-rare dry streak")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.01f, 0.5f)
			.showWhen(() -> MiscModule.DRY_STREAK.isEnabled() && SkyBlock.inSkyBlock())
			.register();
		Safe.endTick(Experiments::tick);
		ContainerHooks.slotOverlay(Experiments::overlay);
		ContainerHooks.onSlotClick((screen, slot, button, input) -> {
			if (slot != null && phase == Phase.REPLAY && ContainerHooks.isContainerSlot(slot) && slot.hasItem()) {
				if (active.equals(CHRONOMATRON) && slot.index == nextSlot) next++;
				else if (active.equals(ULTRASEQUENCER) && slot.index == nextSlot) next++;
			}
			return false;
		});
	}

	private static void reset(String to) {
		active = to;
		phase = Phase.NONE;
		CURRENT.clear();
		SEQUENCE.clear();
		ORDER.clear();
		ordered = new int[0];
		next = 0;
		lastLit = -1;
		nextSlot = -1;
		Arrays.fill(KNOWN, null);
		Arrays.fill(HIGHLIGHT, false);
	}

	private static String which(AbstractContainerScreen<?> screen) {
		String title = MiscUtil.title(screen);
		if (MiscModule.CHRONOMATRON.isEnabled() && title.startsWith(CHRONOMATRON)) return CHRONOMATRON;
		if (MiscModule.ULTRASEQUENCER.isEnabled() && title.startsWith(ULTRASEQUENCER)) return ULTRASEQUENCER;
		if (MiscModule.SUPERPAIRS.isEnabled() && title.startsWith(SUPERPAIRS)) return SUPERPAIRS;
		return "";
	}

	private static void tick(Minecraft mc) {
		AbstractContainerScreen<?> screen = MiscUtil.container();
		String now = screen == null ? "" : which(screen);
		if (!now.equals(active)) reset(now);
		if (now.isEmpty()) return;
		List<Slot> slots = screen.getMenu().slots;
		if (now.equals(SUPERPAIRS)) {
			superpairs(slots);
			return;
		}
		Phase seen = Phase.NONE;
		for (Slot s : slots) {
			if (!ContainerHooks.isContainerSlot(s) || !s.hasItem()) continue;
			String n = MiscUtil.name(s.getItem());
			if (n.startsWith(REMEMBER)) seen = Phase.SHOW;
			else if (n.startsWith(TIMER) && seen == Phase.NONE) seen = Phase.REPLAY;
		}
		if (seen != phase) {
			if (seen == Phase.SHOW) {
				CURRENT.clear();
				ORDER.clear();
				lastLit = -1;
			} else if (seen == Phase.REPLAY && phase == Phase.SHOW) {
				SEQUENCE.clear();
				SEQUENCE.addAll(CURRENT);
				if (now.equals(ULTRASEQUENCER)) {
					ordered = new int[ORDER.size()];
					for (int i = 0; i < ordered.length; i++) ordered[i] = ORDER.getOrDefault(i, -1);
				}
				next = 0;
			}
			phase = seen;
		}
		if (phase == Phase.SHOW) {
			if (now.equals(CHRONOMATRON)) recordLit(slots);
			else recordNumbers(slots);
		}
		nextSlot = -1;
		if (phase == Phase.REPLAY) {
			if (now.equals(CHRONOMATRON) && next < SEQUENCE.size()) nextSlot = SEQUENCE.get(next);
			else if (now.equals(ULTRASEQUENCER) && next < ordered.length) nextSlot = ordered[next];
		}
	}

	/** Chronomatron shows the pattern by turning one glass slot into terracotta for a moment. */
	private static void recordLit(List<Slot> slots) {
		int lit = -1;
		for (Slot s : slots) {
			if (!ContainerHooks.isContainerSlot(s) || !s.hasItem()) continue;
			if (MiscUtil.path(s.getItem()).endsWith("terracotta")) {
				lit = s.index;
				break;
			}
		}
		if (lit >= 0 && lit != lastLit) CURRENT.add(lit);
		lastLit = lit;
	}

	/** Ultrasequencer shows numbered items: the stack size is the position in the order. */
	private static void recordNumbers(List<Slot> slots) {
		for (Slot s : slots) {
			if (!ContainerHooks.isContainerSlot(s) || !s.hasItem()) continue;
			ItemStack stack = s.getItem();
			if (MiscUtil.isPane(stack) || stack.getCount() < 1) continue;
			String n = MiscUtil.name(stack);
			if (n.startsWith(REMEMBER) || n.startsWith(TIMER) || n.isEmpty()) continue;
			int col = s.index % 9, row = s.index / 9;
			if (row < 1 || row > 4 || col < 1 || col > 7) continue;
			ORDER.put(stack.getCount() - 1, s.index);
		}
	}

	private static void superpairs(List<Slot> slots) {
		Arrays.fill(HIGHLIGHT, false);
		for (Slot s : slots) {
			int i = s.index;
			if (!ContainerHooks.isContainerSlot(s) || i >= KNOWN.length || !s.hasItem()) continue;
			int col = i % 9, row = i / 9;
			if (row < 1 || row > 4 || col < 1 || col > 7) continue;
			ItemStack stack = s.getItem();
			if (MiscUtil.isPane(stack)) continue;
			KNOWN[i] = MiscUtil.path(stack) + "|" + MiscUtil.name(stack);
		}
		for (Slot s : slots) {
			int i = s.index;
			if (!ContainerHooks.isContainerSlot(s) || i >= KNOWN.length || KNOWN[i] == null || !s.hasItem()) continue;
			if (!MiscUtil.isPane(s.getItem())) continue;
			for (int j = 0; j < KNOWN.length; j++) {
				if (j != i && KNOWN[i].equals(KNOWN[j])) {
					HIGHLIGHT[i] = true;
					break;
				}
			}
		}
	}

	private static void overlay(AbstractContainerScreen<?> screen, Slot slot, net.minecraft.client.gui.GuiGraphicsExtractor g) {
		if (active.isEmpty() || !ContainerHooks.isContainerSlot(slot)) return;
		boolean hit;
		int color;
		if (active.equals(SUPERPAIRS)) {
			hit = slot.index < HIGHLIGHT.length && HIGHLIGHT[slot.index];
			color = MiscModule.EXPERIMENT_PAIR.argb();
		} else {
			hit = phase == Phase.REPLAY && slot.index == nextSlot;
			color = MiscModule.EXPERIMENT_NEXT.argb();
		}
		if (!hit) return;
		g.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, (color & 0xFFFFFF) | 0x60000000);
		g.outline(slot.x, slot.y, 16, 16, color);
	}
}
