package dev.janisfox.progression;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.module.Module;
import dev.janisfox.ui.Notify;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * Progression helper: pick what you main and get a path of levels, gear, pets, areas and tips, checked against your
 * profile ({@link Progression}, {@link ProgressionScreen}).
 * <ul><li>{@code /kumoe progress} opens the screen on your main</li>
 * <li>{@code /kumoe progress <path>} picks a main (e.g. {@code mage}, {@code mining}) and opens it</li></ul>
 */
public final class ProgressionModule implements Module {
	@Override
	public void init() {
		Progression.init();
		KumoeCommands.sub(() -> literal("sblevel").executes(ctx -> {
			KumoeClient.openScreen(new SbLevelScreen(null));
			return Command.SINGLE_SUCCESS;
		}));
		KumoeCommands.sub(() -> literal("progress")
			.executes(ctx -> {
				KumoeClient.openScreen(new ProgressionScreen(null));
				return Command.SINGLE_SUCCESS;
			})
			.then(argument("main", StringArgumentType.word())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(pathIds(), b))
				.executes(ctx -> {
					String id = StringArgumentType.getString(ctx, "main").toLowerCase(java.util.Locale.ROOT);
					ProgressionData.Data data = Progression.data();
					if (data == null || data.path(id) == null) {
						Notify.chat("§cUnknown main '" + id + "'. §7Try one of: " + String.join(", ", pathIds()));
						return 0;
					}
					KumoeClient.openScreen(new ProgressionScreen(null, id));
					return Command.SINGLE_SUCCESS;
				})));
	}

	private static List<String> pathIds() {
		List<String> out = new ArrayList<>();
		ProgressionData.Data data = Progression.data();
		if (data != null) for (ProgressionData.Path p : data.paths()) out.add(p.id());
		return out;
	}
}
