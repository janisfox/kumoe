package dev.janisfox.qol;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.network.chat.Component;

/** {@code /kumoe remind <duration> <text>}, {@code remind list}, {@code remind clear}. */
final class RemindCommand {
	private RemindCommand() {}

	static void register() {
		KumoeCommands.sub(() -> ClientCommands.literal("remind")
			.then(ClientCommands.literal("list").executes(ctx -> {
				List<Reminders.Entry> list = Reminders.list();
				if (list.isEmpty()) {
					ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7No reminders."));
					return Command.SINGLE_SUCCESS;
				}
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Reminders"));
				for (Reminders.Entry e : list) {
					Duration left = Duration.between(Instant.now(), e.when());
					ctx.getSource().sendFeedback(Component.literal("§7 - §fin " + TextUtil.formatAge(left.isNegative() ? Duration.ZERO : left) + " §7" + e.text));
				}
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("clear").executes(ctx -> {
				Reminders.clear();
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Reminders cleared."));
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.argument("duration", StringArgumentType.word())
				.then(ClientCommands.argument("text", StringArgumentType.greedyString()).executes(ctx -> {
					String raw = StringArgumentType.getString(ctx, "duration");
					Duration d = Reminders.parseDuration(raw);
					if (d == null) {
						ctx.getSource().sendError(Component.literal("[Kumoe] Not a duration: " + raw + " (try 1h30m, 45m, 90s)"));
						return 0;
					}
					String text = StringArgumentType.getString(ctx, "text");
					Reminders.schedule("user:" + System.currentTimeMillis(), Instant.now().plus(d), text);
					ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Reminder set for §f" + TextUtil.formatAge(d) + "§7 from now."));
					return Command.SINGLE_SUCCESS;
				}))));
	}
}
