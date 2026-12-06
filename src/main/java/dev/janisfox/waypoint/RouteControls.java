package dev.janisfox.waypoint;

import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * Route and group controls: the {@code /kumoe wp route ...} and {@code /kumoe wp group ...} command trees, the route
 * keybinds and the tick that advances the displayed route target.
 *
 * <p>Route: {@code record [name]}, {@code point}, {@code undo}, {@code stop}, {@code cancel}, {@code follow <name>},
 * {@code unfollow}, {@code next}, {@code back}, {@code loop <name>}, {@code list}, {@code delete <name>},
 * {@code export <name>}, {@code import [name]}. Group: {@code list}, {@code toggle <name>}, {@code set <waypoint> <group>},
 * {@code clear <waypoint>}.
 */
final class RouteControls {
	private static int ticks;

	private RouteControls() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 5) return;
			ticks = 0;
			Routes.tick(mc);
			long now = System.currentTimeMillis();
			for (WaypointGroup g : WaypointGroup.all()) g.list().removeIf(w -> w.expired(now));
		});
		WaypointSettings.ROUTE_NEXT_KEY.onPress(Routes::advance);
		WaypointSettings.ROUTE_PREV_KEY.onPress(Routes::back);
		WaypointSettings.ROUTE_RECORD_KEY.onPress(() -> {
			if (!Routes.recording()) return;
			Waypoint w = Routes.recordPoint();
			if (w != null) Notify.chat("Recorded point §f" + w.name + "§7 at " + w.x + " " + w.y + " " + w.z + ".");
		});
	}

	// ---------------------------------------------------------------- routes

	static LiteralArgumentBuilder<FabricClientCommandSource> routeTree() {
		return ClientCommands.literal("route")
			.then(ClientCommands.literal("record")
				.executes(ctx -> record(""))
				.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> record(StringArgumentType.getString(ctx, "name")))))
			.then(ClientCommands.literal("point").executes(ctx -> {
				if (!Routes.recording()) return fail("Not recording. Start with §f/kumoe wp route record§c.");
				Waypoint w = Routes.recordPoint();
				Notify.chat("Recorded point §f" + w.name + "§7 at " + w.x + " " + w.y + " " + w.z + ".");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("undo").executes(ctx -> {
				if (!Routes.undoPoint()) return fail("Nothing to undo.");
				Notify.chat("Removed the last recorded point.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("stop").executes(ctx -> {
				if (!Routes.recording()) return fail("Not recording.");
				Routes.Route r = Routes.stopRecording();
				if (r == null) return fail("No points recorded, route discarded.");
				Notify.chat("Saved route §f" + r.name + "§7 with " + r.points.size() + " points. Follow it with §f/kumoe wp route follow " + r.name + "§7.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("cancel").executes(ctx -> {
				Routes.cancelRecording();
				Notify.chat("Recording discarded.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("follow")
				.then(routeArg().executes(RouteControls::follow)))
			.then(ClientCommands.literal("unfollow").executes(ctx -> {
				Routes.stop();
				Notify.chat("Stopped following the route.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("next").executes(ctx -> Routes.advance() ? Command.SINGLE_SUCCESS : fail("No route is being followed.")))
			.then(ClientCommands.literal("back").executes(ctx -> Routes.back() ? Command.SINGLE_SUCCESS : fail("No earlier point.")))
			.then(ClientCommands.literal("loop").then(routeArg().executes(ctx -> {
				Routes.Route r = route(ctx);
				if (r == null) return 0;
				r.loop = !r.loop;
				Routes.changed();
				Notify.chat("Route §f" + r.name + "§7 " + (r.loop ? "now loops." : "no longer loops."));
				return Command.SINGLE_SUCCESS;
			})))
			.then(ClientCommands.literal("list").executes(ctx -> {
				String key = Waypoints.currentKey();
				if (key == null) return fail("Join a SkyBlock island first.");
				List<Routes.Route> list = Routes.forIsland(key);
				if (list.isEmpty()) {
					Notify.chat("No routes on " + Waypoints.displayName(key) + ".");
					return Command.SINGLE_SUCCESS;
				}
				Notify.chat("Routes on §f" + Waypoints.displayName(key) + "§7 (" + list.size() + ")");
				for (Routes.Route r : list) {
					ctx.getSource().sendFeedback(net.minecraft.network.chat.Component.literal("§8 • §f" + r.name + " §7" + r.points.size() + " points"
						+ (r.loop ? " §8(loop)" : "") + (r == Routes.active() ? " §8(following)" : "")));
				}
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("delete").then(routeArg().executes(ctx -> {
				Routes.Route r = route(ctx);
				if (r == null) return 0;
				Routes.delete(r);
				Notify.chat("Deleted route §f" + r.name + "§7.");
				return Command.SINGLE_SUCCESS;
			})))
			.then(ClientCommands.literal("export").then(routeArg().executes(ctx -> {
				Routes.Route r = route(ctx);
				if (r == null) return 0;
				Minecraft.getInstance().keyboardHandler.setClipboard(Routes.export(r));
				Notify.chat("Copied route §f" + r.name + "§7 (" + r.points.size() + " points) to the clipboard.");
				return Command.SINGLE_SUCCESS;
			})))
			.then(ClientCommands.literal("import")
				.executes(ctx -> importRoute(""))
				.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> importRoute(StringArgumentType.getString(ctx, "name")))));
	}

	private static com.mojang.brigadier.builder.RequiredArgumentBuilder<FabricClientCommandSource, String> routeArg() {
		return ClientCommands.argument("name", StringArgumentType.greedyString())
			.suggests((ctx, b) -> {
				String key = Waypoints.currentKey();
				return key == null ? b.buildFuture() : SharedSuggestionProvider.suggest(Routes.forIsland(key).stream().map(r -> r.name).toList(), b);
			});
	}

	private static Routes.Route route(CommandContext<FabricClientCommandSource> ctx) {
		String key = Waypoints.currentKey();
		if (key == null) {
			fail("Join a SkyBlock island first.");
			return null;
		}
		String name = StringArgumentType.getString(ctx, "name");
		Routes.Route r = Routes.find(key, name);
		if (r == null) fail("No route named §f" + name + "§c on this island.");
		return r;
	}

	private static int record(String name) {
		if (!Routes.startRecording(name)) return fail("Join a SkyBlock island first.");
		Notify.chat("Recording route §f" + Routes.recordingRoute().name + "§7. Walk and use §f/kumoe wp route point§7 (or the route key), then §f/kumoe wp route stop§7.");
		return Command.SINGLE_SUCCESS;
	}

	private static int follow(CommandContext<FabricClientCommandSource> ctx) {
		Routes.Route r = route(ctx);
		if (r == null) return 0;
		Minecraft mc = Minecraft.getInstance();
		int start = mc.player == null ? 0 : Routes.nearest(r, mc.player.getX(), mc.player.getY(), mc.player.getZ());
		Routes.follow(r, start);
		Notify.chat("Following route §f" + r.name + "§7 from point " + (start + 1) + "/" + r.points.size() + ".");
		return Command.SINGLE_SUCCESS;
	}

	private static int importRoute(String name) {
		String key = Waypoints.currentKey();
		if (key == null) return fail("Join a SkyBlock island first.");
		Routes.Route parsed = Routes.parse(Minecraft.getInstance().keyboardHandler.getClipboard(), name.isBlank() ? null : name, key);
		if (parsed == null) return fail("Nothing to import: the clipboard has no coordinates.");
		Routes.Route r = Routes.create(parsed.name, key, parsed.points);
		r.loop = parsed.loop;
		Routes.changed();
		Notify.chat("Imported route §f" + r.name + "§7 with " + r.points.size() + " points.");
		return Command.SINGLE_SUCCESS;
	}

	// ---------------------------------------------------------------- groups

	static LiteralArgumentBuilder<FabricClientCommandSource> groupTree() {
		return ClientCommands.literal("group")
			.then(ClientCommands.literal("list").executes(ctx -> {
				String key = Waypoints.currentKey();
				boolean any = false;
				if (key != null) {
					for (String g : Waypoints.groups(key)) {
						any = true;
						ctx.getSource().sendFeedback(net.minecraft.network.chat.Component.literal("§8 • §f" + g + (Waypoints.groupVisible(g) ? " §7shown" : " §8hidden")));
					}
				}
				for (WaypointGroup g : WaypointGroup.all()) {
					any = true;
					ctx.getSource().sendFeedback(net.minecraft.network.chat.Component.literal("§8 • §f" + g.name() + " §8(" + g.list().size() + ") " + (g.visible() ? "§7shown" : "§8hidden")));
				}
				if (!any) Notify.chat("No waypoint groups yet. Use §f/kumoe wp group set <waypoint> <group>§7.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("toggle").then(ClientCommands.argument("group", StringArgumentType.greedyString())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(groupNames(), b))
				.executes(ctx -> {
					String name = StringArgumentType.getString(ctx, "group").trim();
					String key = name;
					for (WaypointGroup g : WaypointGroup.all()) if (g.name().equalsIgnoreCase(name) || g.id().equalsIgnoreCase(name)) key = g.key();
					boolean now = !Waypoints.groupVisible(key);
					Waypoints.setGroupVisible(key, now);
					Notify.chat("Group §f" + name + "§7 " + (now ? "shown." : "hidden."));
					return Command.SINGLE_SUCCESS;
				})))
			.then(ClientCommands.literal("set").then(ClientCommands.argument("waypoint", StringArgumentType.string())
				.suggests((ctx, b) -> SharedSuggestionProvider.suggest(Waypoints.current().stream().map(w -> '"' + w.name + '"').toList(), b))
				.then(ClientCommands.argument("group", StringArgumentType.greedyString()).executes(ctx -> setGroup(
					StringArgumentType.getString(ctx, "waypoint"), StringArgumentType.getString(ctx, "group").trim())))))
			.then(ClientCommands.literal("clear").then(ClientCommands.argument("waypoint", StringArgumentType.greedyString())
				.executes(ctx -> setGroup(StringArgumentType.getString(ctx, "waypoint"), ""))));
	}

	private static List<String> groupNames() {
		java.util.ArrayList<String> out = new java.util.ArrayList<>();
		String key = Waypoints.currentKey();
		if (key != null) out.addAll(Waypoints.groups(key));
		for (WaypointGroup g : WaypointGroup.all()) out.add(g.name());
		return out;
	}

	private static int setGroup(String waypoint, String group) {
		String key = Waypoints.currentKey();
		if (key == null) return fail("Join a SkyBlock island first.");
		Waypoint w = Waypoints.find(key, waypoint);
		if (w == null) return fail("No waypoint named §f" + waypoint + "§c on this island.");
		w.group = group;
		Waypoints.changed();
		Notify.chat(group.isEmpty() ? "Waypoint §f" + w.name + "§7 left its group." : "Waypoint §f" + w.name + "§7 is now in group §f" + group + "§7.");
		return Command.SINGLE_SUCCESS;
	}

	private static int fail(String message) {
		Notify.chat("§c" + message);
		return 0;
	}
}
