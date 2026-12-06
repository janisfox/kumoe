package dev.janisfox.dungeons.secrets;

import java.util.Arrays;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.dungeons.map.RoomNames;
import dev.janisfox.dungeons.map.Rooms;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.SharedSuggestionProvider;

/**
 * {@code /kumoe secrets}: {@code info}, {@code add <type> [note]}, {@code remove}, {@code list}, {@code name <text>},
 * {@code clear}, {@code export}, {@code import}, and {@code route start|point|undo|stop|cancel|use|list}.
 */
final class SecretCommands {
	private static final Gson GSON = new Gson();

	private SecretCommands() {}

	static void init() {
		KumoeCommands.sub(SecretCommands::tree);
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> tree() {
		return ClientCommands.literal("secrets")
			.executes(ctx -> info())
			.then(ClientCommands.literal("info").executes(ctx -> info()))
			.then(ClientCommands.literal("add")
				.then(ClientCommands.argument("text", StringArgumentType.greedyString())
					.suggests((c, b) -> SharedSuggestionProvider.suggest(Arrays.asList(Secrets.TYPES), b))
					.executes(ctx -> {
						String text = StringArgumentType.getString(ctx, "text").trim();
						int sp = text.indexOf(' ');
						String type = sp < 0 ? text : text.substring(0, sp);
						String note = sp < 0 ? "" : text.substring(sp + 1).trim();
						String known = null;
						for (String t : Secrets.TYPES) if (t.equalsIgnoreCase(type)) known = t;
						if (known == null) {
							known = "Other";
							note = text;
						}
						Secrets.addSecret(known, note);
						return Command.SINGLE_SUCCESS;
					})))
			.then(ClientCommands.literal("remove").executes(ctx -> {
				Notify.chat(Secrets.removeNearest() ? "Removed the nearest secret." : "§cNo secret within 6 blocks.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("list").executes(ctx -> list()))
			.then(ClientCommands.literal("name")
				.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
					Rooms.Room room = Rooms.current();
					if (room == null) return notInRoom();
					RoomNames.set(room.id(), StringArgumentType.getString(ctx, "name"));
					Notify.chat("Room named §f" + StringArgumentType.getString(ctx, "name") + "§7.");
					return Command.SINGLE_SUCCESS;
				})))
			.then(ClientCommands.literal("clear").executes(ctx -> {
				Rooms.Room room = Rooms.current();
				if (room == null) return notInRoom();
				SecretStore.remove(room.id());
				Notify.chat("Cleared everything recorded for this room.");
				return Command.SINGLE_SUCCESS;
			}))
			.then(ClientCommands.literal("export").executes(ctx -> export()))
			.then(ClientCommands.literal("import").executes(ctx -> importRoom()))
			.then(ClientCommands.literal("route")
				.then(ClientCommands.literal("start")
					.executes(ctx -> {
						Secrets.startRoute("");
						return Command.SINGLE_SUCCESS;
					})
					.then(ClientCommands.argument("name", StringArgumentType.greedyString()).executes(ctx -> {
						Secrets.startRoute(StringArgumentType.getString(ctx, "name"));
						return Command.SINGLE_SUCCESS;
					})))
				.then(ClientCommands.literal("point").executes(ctx -> {
					Secrets.recordPoint();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("undo").executes(ctx -> {
					Secrets.undoPoint();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("stop").executes(ctx -> {
					Secrets.stopRoute();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("cancel").executes(ctx -> {
					Secrets.cancelRoute();
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("use")
					.then(ClientCommands.argument("name", StringArgumentType.greedyString())
						.suggests((c, b) -> SharedSuggestionProvider.suggest(Secrets.routeNames(), b))
						.executes(ctx -> {
							String n = StringArgumentType.getString(ctx, "name");
							Notify.chat(Secrets.useRoute(n) ? "Showing route §f" + n + "§7." : "§cNo route of that name in this room.");
							return Command.SINGLE_SUCCESS;
						})))
				.then(ClientCommands.literal("hide").executes(ctx -> {
					Secrets.useRoute("-");
					Notify.chat("Routes hidden. Pick one with §f/kumoe secrets route use <name>§7.");
					return Command.SINGLE_SUCCESS;
				}))
				.then(ClientCommands.literal("list").executes(ctx -> {
					var names = Secrets.routeNames();
					Notify.chat(names.isEmpty() ? "No routes recorded for this room." : "Routes: §f" + String.join("§7, §f", names));
					return Command.SINGLE_SUCCESS;
				})));
	}

	private static int notInRoom() {
		Notify.chat("§cRoom not recognised (not in a dungeon, or not loaded yet).");
		return 0;
	}

	private static int info() {
		Rooms.Room room = Rooms.current();
		if (room == null) return notInRoom();
		SecretStore.Entry e = SecretStore.get(room.id());
		String name = RoomNames.get(room.id());
		Notify.chat("Room §f" + (name == null ? room.type() : name) + "§7 (" + room.cells().length + " cell"
			+ (room.cells().length == 1 ? "" : "s") + ", id §f" + room.id() + "§7)");
		if (e == null) Notify.chat("Nothing recorded yet. §f/kumoe secrets add <type>§7 adds a secret where you look.");
		else Notify.chat(e.secrets.size() + " secrets, " + e.routes.size() + " routes"
			+ (room.rotationFrom(e.signature) < 0 ? " §c(this room's turn doesn't match the recording)" : "") + ". "
			+ SecretStore.roomCount() + " rooms recorded in total.");
		return Command.SINGLE_SUCCESS;
	}

	private static int list() {
		Rooms.Room room = Rooms.current();
		if (room == null) return notInRoom();
		SecretStore.Entry e = SecretStore.get(room.id());
		if (e == null || e.secrets.isEmpty()) {
			Notify.chat("No secrets recorded for this room.");
			return Command.SINGLE_SUCCESS;
		}
		for (int i = 0; i < e.secrets.size(); i++) {
			SecretStore.Spot s = e.secrets.get(i);
			Notify.chat((i + 1) + ". §f" + s.type + (s.name.isEmpty() ? "" : " " + s.name));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int export() {
		Rooms.Room room = Rooms.current();
		if (room == null) return notInRoom();
		SecretStore.Entry e = SecretStore.get(room.id());
		if (e == null) {
			Notify.chat("§cNothing recorded for this room.");
			return 0;
		}
		JsonObject o = new JsonObject();
		o.addProperty("id", room.id());
		o.add("entry", GSON.toJsonTree(e));
		Minecraft.getInstance().keyboardHandler.setClipboard(GSON.toJson(o));
		Notify.chat("Copied this room's secrets and routes to the clipboard.");
		return Command.SINGLE_SUCCESS;
	}

	private static int importRoom() {
		String text = Minecraft.getInstance().keyboardHandler.getClipboard();
		try {
			JsonObject o = GSON.fromJson(text, JsonObject.class);
			String id = o.get("id").getAsString();
			SecretStore.Entry e = GSON.fromJson(o.get("entry"), SecretStore.Entry.class);
			if (id.isEmpty() || e == null || e.signature == null || e.signature.length != 4) throw new IllegalArgumentException();
			SecretStore.put(id, e);
			Notify.chat("Imported §f" + e.secrets.size() + "§7 secrets and §f" + e.routes.size() + "§7 routes.");
			return Command.SINGLE_SUCCESS;
		} catch (RuntimeException ex) {
			Notify.chat("§cThe clipboard doesn't hold exported room data.");
			return 0;
		}
	}
}
