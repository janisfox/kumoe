package dev.janisfox.waypoint;

import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import dev.janisfox.KumoeClient;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * {@code /kumoe wp} (alias {@code waypoint}): manager screen; {@code add <name...>}, {@code add <x> <y> <z> <name...>},
 * {@code remove <name>}, {@code list}, {@code clear}, {@code export}, {@code import}. All act on the current island.
 */
final class WaypointCommands {
	private WaypointCommands() {}

	static void init() {
		KumoeCommands.sub(() -> tree("wp"));
		KumoeCommands.sub(() -> tree("waypoint"));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> tree(String name) {
		return ClientCommands.literal(name)
			.executes(ctx -> {
				KumoeClient.openScreen(new WaypointScreen(null));
				return Command.SINGLE_SUCCESS;
			})
			.then(ClientCommands.literal("add")
				// The coordinate branch is registered first so "add 1 2 3 Name" wins over a name starting with digits.
				.then(ClientCommands.argument("x", DoubleArgumentType.doubleArg())
					.then(ClientCommands.argument("y", DoubleArgumentType.doubleArg())
						.then(ClientCommands.argument("z", DoubleArgumentType.doubleArg())
							.executes(ctx -> addAt(ctx, ""))
							.then(ClientCommands.argument("name", StringArgumentType.greedyString())
								.executes(ctx -> addAt(ctx, StringArgumentType.getString(ctx, "name")))))))
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
					.executes(ctx -> {
						WaypointActions.addHere(StringArgumentType.getString(ctx, "name"));
						return Command.SINGLE_SUCCESS;
					}))
				.executes(ctx -> {
					WaypointActions.addHere("");
					return Command.SINGLE_SUCCESS;
				}))
			.then(ClientCommands.literal("remove")
				.then(ClientCommands.argument("name", StringArgumentType.greedyString())
					.suggests((ctx, b) -> SharedSuggestionProvider.suggest(
						Waypoints.current().stream().map(w -> w.name).toList(), b))
					.executes(WaypointCommands::remove)))
			.then(ClientCommands.literal("list").executes(WaypointCommands::list))
			.then(RouteControls.routeTree())
			.then(RouteControls.groupTree())
			.then(ClientCommands.literal("clear").executes(ctx -> {
				String key = Waypoints.currentKey();
				if (key == null) return noIsland();
				int n = Waypoints.clear(key);
				Notify.chat("Removed §f" + n + "§7 waypoint" + (n == 1 ? "" : "s") + ".");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("export").executes(ctx -> {
				String key = Waypoints.currentKey();
				if (key == null) return noIsland();
				WaypointActions.exportToClipboard(key);
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("import").executes(ctx -> {
				String key = Waypoints.currentKey();
				if (key == null) return noIsland();
				WaypointActions.importFromClipboard(key);
				return Command.SINGLE_SUCCESS;
			}));
	}

	private static int noIsland() {
		Notify.chat("§cJoin a SkyBlock island first.");
		return 0;
	}

	private static int addAt(CommandContext<FabricClientCommandSource> ctx, String name) {
		String key = Waypoints.currentKey();
		if (key == null) return noIsland();
		WaypointActions.add(key, name,
			(int) Math.floor(DoubleArgumentType.getDouble(ctx, "x")),
			(int) Math.floor(DoubleArgumentType.getDouble(ctx, "y")),
			(int) Math.floor(DoubleArgumentType.getDouble(ctx, "z")));
		return Command.SINGLE_SUCCESS;
	}

	private static int remove(CommandContext<FabricClientCommandSource> ctx) {
		String key = Waypoints.currentKey();
		if (key == null) return noIsland();
		String name = StringArgumentType.getString(ctx, "name");
		Waypoint w = Waypoints.find(key, name);
		if (w == null) {
			Notify.chat("§cNo waypoint named §f" + name + "§c on this island.");
			return 0;
		}
		Waypoints.remove(key, w);
		Notify.chat("Removed waypoint §f" + w.name + "§7.");
		return Command.SINGLE_SUCCESS;
	}

	private static int list(CommandContext<FabricClientCommandSource> ctx) {
		String key = Waypoints.currentKey();
		if (key == null) return noIsland();
		List<Waypoint> list = Waypoints.list(key);
		if (list.isEmpty()) {
			Notify.chat("No waypoints on " + Waypoints.displayName(key) + ".");
			return Command.SINGLE_SUCCESS;
		}
		Notify.chat("Waypoints on §f" + Waypoints.displayName(key) + "§7 (" + list.size() + ")");
		for (Waypoint w : list) {
			String flags = (w.visible ? "" : " §8(hidden)") + (w.expiresAt != 0 ? " §8(temporary)" : "") + (w.pinned ? " §8(pinned)" : "");
			ctx.getSource().sendFeedback(net.minecraft.network.chat.Component.literal("§8 • §f" + w.name + " §7" + w.x + " " + w.y + " " + w.z + flags));
		}
		return Command.SINGLE_SUCCESS;
	}
}
