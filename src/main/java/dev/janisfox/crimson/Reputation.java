package dev.janisfox.crimson;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Crimson Isle reputation helper. While a faction quest menu is open, every item whose lore mentions reputation is read
 * as a quest (name, objective line, progress, reputation reward). The list is kept per profile for the current day and
 * shown as a HUD with a hint where to go. Reading only; nothing is accepted or handed in for the player.
 */
final class Reputation {
	// Example lore line: "Reward: +30 Reputation" or "30 Reputation"
	private static final Pattern REP = Patterns.compile("crimson.Reputation.REP", "(?i).*?(\\d+)\\s+reputation.*");
	// Example lore line: "Progress: 3/10" or "Fetched: 12/64"
	private static final Pattern PROGRESS = Patterns.compile("crimson.Reputation.PROGRESS", ".*?([\\d,]+)\\s*/\\s*([\\d,]+).*");
	private static final long SCAN_GAP_MS = 500;

	static final class Quest {
		String name = "";
		String objective = "";
		int cur, total, rep;
		boolean done;
	}

	static final class Data {
		long day;
		List<Quest> quests = new ArrayList<>();
	}

	private static DataStore<Data> store;
	private static long lastScan;
	private static List<Component> lines = List.of();
	private static long lastBuild;

	private Reputation() {}

	static void init() {
		store = DataStore.ofProfile("crimson_reputation", Data.class, Data::new);
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!CrimsonModule.REPUTATION.isEnabled() || !SkyBlock.isOn(Island.CRIMSON_ISLE)) return;
			long now = System.currentTimeMillis();
			if (now - lastScan < SCAN_GAP_MS) return;
			lastScan = now;
			scan(screen);
		});
		TextHud.of("crimson.reputation", "Reputation quests", Reputation::lines)
			.title("Reputation")
			.refreshTicks(20)
			.at(0.01f, 0.5f)
			.showWhen(() -> CrimsonModule.REPUTATION.isEnabled() && SkyBlock.isOn(Island.CRIMSON_ISLE) && !current().isEmpty())
			.register();
	}

	private static List<Quest> current() {
		Data d = store.get();
		long today = LocalDate.now(ZoneOffset.UTC).toEpochDay();
		if (d.day != today) {
			if (d.day != 0 || !d.quests.isEmpty()) {
				d.quests = new ArrayList<>();
				store.markDirty();
			}
			d.day = today;
		}
		return d.quests;
	}

	private static void scan(AbstractContainerScreen<?> screen) {
		List<Quest> found = new ArrayList<>();
		for (Slot slot : ContainerHooks.containerSlots(screen)) {
			if (!slot.hasItem()) continue;
			Quest q = parse(slot.getItem());
			if (q != null) found.add(q);
		}
		if (found.isEmpty()) return;
		Data d = store.get();
		d.day = LocalDate.now(ZoneOffset.UTC).toEpochDay();
		d.quests = found;
		store.markDirty();
	}

	private static Quest parse(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return null;
		Quest q = new Quest();
		boolean rep = false;
		for (Component c : lore.lines()) {
			String line = TextUtil.strip(c.getString()).trim();
			if (line.isEmpty()) continue;
			Matcher r = REP.matcher(line);
			if (r.matches()) {
				rep = true;
				q.rep = Integer.parseInt(r.group(1));
				continue;
			}
			if (line.toLowerCase(Locale.ROOT).contains("complete")) {
				q.done = true;
				continue;
			}
			Matcher p = PROGRESS.matcher(line);
			if (p.matches() && q.total == 0) {
				q.cur = (int) TextUtil.parseNumber(p.group(1));
				q.total = (int) TextUtil.parseNumber(p.group(2));
			} else if (q.objective.isEmpty() && !line.startsWith("Click") && !line.startsWith("Right")) {
				q.objective = line;
			}
		}
		if (!rep) return null;
		q.name = TextUtil.strip(stack.getHoverName().getString()).trim();
		if (q.total > 0 && q.cur >= q.total) q.done = true;
		return q;
	}

	/** Short area hint from the quest text; empty when nothing matches. */
	static String where(Quest q) {
		String t = (q.name + " " + q.objective).toLowerCase(Locale.ROOT);
		if (t.contains("bladesoul") || t.contains("magma boss")) return "Blazing Volcano";
		if (t.contains("ashfang")) return "Ruins of Ashfang";
		if (t.contains("kuudra")) return "Kuudra's Hollow";
		if (t.contains("dojo")) return "Dojo";
		if (t.contains("trophy")) return "Fish with a lava rod";
		return "";
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		if (now - lastBuild < 1000) return lines;
		lastBuild = now;
		List<Component> out = new ArrayList<>();
		int left = 0;
		for (Quest q : current()) {
			String progress = q.total > 0 ? " §7" + q.cur + "/" + q.total : "";
			String place = where(q);
			out.add(Component.literal((q.done ? "§a" : "§f") + q.name + progress + (q.rep > 0 ? " §8+" + q.rep : "")));
			if (!q.done) {
				left += q.rep;
				if (!q.objective.isEmpty()) out.add(Component.literal("§8  " + q.objective));
				if (!place.isEmpty()) out.add(Component.literal("§8  at §7" + place));
			}
		}
		if (left > 0) out.add(Component.literal("§7Reputation left: §f" + left));
		lines = out;
		return lines;
	}
}
