package dev.janisfox.hudwidgets;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.config.StringListSetting;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import net.minecraft.network.chat.Component;

/**
 * Custom to-do list. Each entry is {@code task | reset}, where reset is {@code daily} or {@code weekly} (UTC
 * midnight, Monday for weekly), {@code hourly}, or a number of hours such as {@code 12h}. Mark tasks with
 * {@code /kumoe todo done <number>} (and {@code undone}); they reappear when their period resets.
 */
final class TodoWidget {
	private static final long HOUR = 3_600_000L;
	private static final long DAY = 24 * HOUR;

	static final class Data {
		Map<String, Long> done = new HashMap<>();
	}

	static final Feature FEATURE = Features.register(new Feature("hud.todo", Category.HUD, "To-do list")
		.description("Your own recurring tasks with reset timers. Mark them with /kumoe todo done <number>.")
		.defaultEnabled(false));
	static final StringListSetting TASKS = Settings.register(new StringListSetting("hud.todo.tasks", Category.HUD, "Tasks",
		List.of("Daily reward | daily", "Fetch Hypixel reward | daily")).placeholder("Task | daily / weekly / hourly / 12h").parent(FEATURE));
	static final BoolSetting HIDE_DONE = Settings.register(new BoolSetting("hud.todo.hide_done", Category.HUD, "Hide finished tasks", false)
		.description("Only list tasks that are still open.").parent(FEATURE));

	private static final DataStore<Data> STORE = DataStore.of("hud_todo", Data.class, Data::new);

	private TodoWidget() {}

	static void init() {
		TextHud.of("hud.todo", "To-do list", TodoWidget::lines)
			.title("To-do")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.01f, 0.70f)
			.showWhen(() -> FEATURE.isEnabled() && net.minecraft.client.Minecraft.getInstance().level != null)
			.register();
		KumoeCommands.sub(() -> literal("todo")
			.then(literal("done").then(argument("number", IntegerArgumentType.integer(1))
				.executes(ctx -> set(IntegerArgumentType.getInteger(ctx, "number"), true))))
			.then(literal("undone").then(argument("number", IntegerArgumentType.integer(1))
				.executes(ctx -> set(IntegerArgumentType.getInteger(ctx, "number"), false)))));
	}

	/** Parsed task: name and reset period in ms (0 = weekly, handled specially, -1 = daily). */
	private record Task(String name, String key, long period, boolean weekly) {}

	private static Task parse(String entry) {
		int bar = entry.lastIndexOf('|');
		String name = (bar < 0 ? entry : entry.substring(0, bar)).strip();
		String rule = bar < 0 ? "daily" : entry.substring(bar + 1).strip().toLowerCase(java.util.Locale.ROOT);
		if (name.isEmpty()) return null;
		long period = DAY;
		boolean weekly = false;
		switch (rule) {
			case "weekly" -> {
				period = 7 * DAY;
				weekly = true;
			}
			case "hourly" -> period = HOUR;
			case "daily" -> period = DAY;
			default -> {
				if (rule.endsWith("h")) {
					try {
						period = Math.max(1, Long.parseLong(rule.substring(0, rule.length() - 1))) * HOUR;
					} catch (NumberFormatException ignored) {
						// keep daily
					}
				}
			}
		}
		return new Task(name, name.toLowerCase(java.util.Locale.ROOT), period, weekly);
	}

	/** Start of the period that contains {@code now}. */
	private static long periodStart(Task t, long now) {
		if (t.weekly) {
			long days = now / DAY;
			return (days - (days + 3) % 7) * DAY; // epoch day 0 was a Thursday; Monday 00:00 UTC
		}
		return now / t.period * t.period;
	}

	private static int set(int number, boolean done) {
		List<String> tasks = TASKS.get();
		if (number > tasks.size()) return Command.SINGLE_SUCCESS;
		Task t = parse(tasks.get(number - 1));
		if (t == null) return Command.SINGLE_SUCCESS;
		Data d = STORE.get();
		if (done) d.done.put(t.key, System.currentTimeMillis());
		else d.done.remove(t.key);
		STORE.markDirty();
		Notify.chat(Component.literal("§7To-do: §r" + t.name + (done ? " §adone" : " §7reopened")));
		return Command.SINGLE_SUCCESS;
	}

	private static List<Component> lines() {
		long now = System.currentTimeMillis();
		List<String> tasks = TASKS.get();
		List<Component> out = new ArrayList<>(tasks.size());
		for (int i = 0; i < tasks.size(); i++) {
			Task t = parse(tasks.get(i));
			if (t == null) continue;
			long start = periodStart(t, now);
			Long at = STORE.get().done.get(t.key);
			boolean done = at != null && at >= start;
			if (done && HIDE_DONE.enabled()) continue;
			String left = HudFormat.durationMs(start + t.period - now);
			out.add(Component.literal((done ? "§a✔ §7" : "§f☐ §r") + (i + 1) + ". " + t.name + (done ? "" : "") + " §8" + left));
		}
		return out;
	}
}
