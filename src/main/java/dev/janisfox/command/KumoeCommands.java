package dev.janisfox.command;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;

import dev.janisfox.Kumoe;
import dev.janisfox.KumoeClient;
import dev.janisfox.chat.ChatHooks;
import dev.janisfox.chat.LineCapture;
import dev.janisfox.config.CoreSettings;
import dev.janisfox.item.SkyBlockItem;
import dev.janisfox.net.ServiceStatus;
import dev.janisfox.polish.BugReportScreen;
import dev.janisfox.price.PriceKeys;
import dev.janisfox.price.Prices;
import dev.janisfox.price.Recipes;
import dev.janisfox.screen.MenuScreen;
import dev.janisfox.screen.settings.SettingsScreen;
import dev.janisfox.screen.ShowcaseScreen;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.hud.HudEditorScreen;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.world.item.ItemStack;

/**
 * {@code /kumoe} (alias {@code /km}):
 * <ul>
 *   <li>{@code /kumoe} – main menu</li>
 *   <li>{@code /kumoe help} – every subcommand with its arguments, click one to put it in the chat box</li>
 *   <li>{@code /kumoe config} / {@code settings} – settings</li>
 *   <li>{@code /kumoe hud} – HUD editor</li>
 *   <li>{@code /kumoe bugreport} – copy report data and open a GitHub issue</li>
 *   <li>{@code /kumoe showcase} – UI widget showcase (Debug mode only)</li>
 *   <li>{@code /kumoe debug location} – detected Hypixel / SkyBlock location</li>
 *   <li>{@code /kumoe debug item} – SkyBlock data of the held item</li>
 *   <li>{@code /kumoe debug slayer} – parsed slayer quest, tracker state and recent slayer events</li>
 *   <li>{@code /kumoe debug boss} – "Spawned by" tags nearby and which entity was picked as the boss</li>
 *   <li>{@code /kumoe debug patterns} – chat and action bar hooks that have not fired yet</li>
 *   <li>{@code /kumoe debug capture start|stop} – record the session's game text lines to {@code config/kumoe/debug/}</li>
 *   <li>{@code /kumoe <module command>} – subcommands added with {@link #sub}</li>
 *   <li>{@code /kumoe prices} – price data status; {@code /kumoe prices refresh} fetches now</li>
 * </ul>
 */
public final class KumoeCommands {
	private static final String[] NAMES = {"kumoe", "km"};

	private static final List<Supplier<LiteralArgumentBuilder<FabricClientCommandSource>>> SUBCOMMANDS = new ArrayList<>();
	private static boolean registered;

	private KumoeCommands() {}

	/**
	 * Adds a subcommand {@code /kumoe <name> ...} (and {@code /km <name> ...}). Call from {@code Module.init()}; the
	 * supplier is invoked once per alias, so it must build a fresh builder each time (a lambda does).
	 *
	 * <pre>{@code
	 * KumoeCommands.sub(() -> ClientCommands.literal("remind")
	 *     .then(ClientCommands.argument("text", StringArgumentType.greedyString())
	 *         .executes(ctx -> {
	 *             ctx.getSource().sendFeedback(Component.literal("ok"));
	 *             return Command.SINGLE_SUCCESS;
	 *         })));
	 * }</pre>
	 *
	 * Use {@code ClientCommands.literal/argument} from {@code net.fabricmc.fabric.api.client.command.v2}. Name
	 * clashes with built-in subcommands (config, hud, prices, debug, ...) are not checked.
	 */
	public static void sub(Supplier<LiteralArgumentBuilder<FabricClientCommandSource>> subcommand) {
		if (registered) Kumoe.LOGGER.warn("KumoeCommands.sub() called after the command tree was built; the subcommand is ignored.");
		SUBCOMMANDS.add(subcommand);
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> {
			registered = true;
			// Brigadier redirects don't work for argument-less nodes, so build the full tree per alias.
			for (String name : NAMES) dispatcher.register(tree(name));
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> tree(String name) {
		LiteralArgumentBuilder<FabricClientCommandSource> root = literal(name)
			.executes(open(() -> new MenuScreen(null)))
			.then(literal("config").executes(open(() -> new SettingsScreen(null))))
			.then(literal("settings").executes(open(() -> new SettingsScreen(null))))
			.then(literal("hud").executes(open(() -> new HudEditorScreen(null))))
			.then(literal("help").executes(KumoeCommands::help))
			.then(literal("bugreport").executes(open(() -> new BugReportScreen(null))))
			.then(literal("showcase").requires(src -> CoreSettings.DEBUG_MODE.get()).executes(open(() -> new ShowcaseScreen(null))))
			.then(literal("prices")
				.executes(KumoeCommands::priceStatus)
				.then(literal("refresh").executes(KumoeCommands::priceRefresh)))
			.then(literal("debug").requires(src -> CoreSettings.DEBUG_MODE.get())
				.then(literal("location").executes(KumoeCommands::debugLocation))
				.then(literal("item").executes(KumoeCommands::debugItem))
				.then(literal("actionbar").executes(KumoeCommands::debugActionBar))
				.then(literal("sidebar").executes(KumoeCommands::debugSidebar))
				.then(literal("slayer").executes(KumoeCommands::debugSlayer))
				.then(literal("boss").executes(ctx -> dump(ctx, "Slayer boss", dev.janisfox.slayer.OwnBoss.debugDump())))
				.then(literal("patterns").executes(KumoeCommands::debugPatterns))
				.then(literal("capture")
					.executes(KumoeCommands::debugCaptureStatus)
					.then(literal("start").executes(KumoeCommands::debugCaptureStart))
					.then(literal("stop").executes(KumoeCommands::debugCaptureStop))));
		for (Supplier<LiteralArgumentBuilder<FabricClientCommandSource>> sub : SUBCOMMANDS) root.then(sub.get());
		return root;
	}

	/** Lists the subcommands the player can use (debug ones only in debug mode), each clickable to fill the chat box. */
	private static int help(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		String alias = ctx.getNodes().getFirst().getNode().getName();
		CommandNode<FabricClientCommandSource> root = ctx.getRootNode().getChild(alias);
		if (root == null) return 0;
		List<String> usages = new ArrayList<>();
		for (CommandNode<FabricClientCommandSource> child : root.getChildren()) {
			if (!child.canUse(src) || child.getName().equals("help")) continue;
			String args = usage(child, src, 2);
			String usage = args.isEmpty() ? child.getName() : child.getName() + " " + args;
			usages.add(usage);
		}
		usages.sort(String.CASE_INSENSITIVE_ORDER);
		src.sendFeedback(Component.literal("§d[Kumoe] §7Commands §8(/" + alias + " opens the menu, click a line to use it)"));
		for (String usage : usages) {
			String command = "/" + alias + " " + usage.split(" ", 2)[0] + " ";
			src.sendFeedback(Component.literal("§8 • §f/" + alias + " " + usage)
				.withStyle(st -> st.withClickEvent(new ClickEvent.SuggestCommand(command))
					.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to type " + command.trim())))));
		}
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * Arguments below {@code node}, e.g. {@code [craft|forge|npc]} or {@code above|below <price> <item>}: optional
	 * parts (the node runs on its own) in brackets, alternatives split by {@code |}, {@code ...} past {@code depth}.
	 */
	static <S> String usage(CommandNode<S> node, S src, int depth) {
		List<String> parts = new ArrayList<>();
		for (CommandNode<S> child : node.getChildren()) {
			if (!child.canUse(src)) continue;
			String token = child instanceof LiteralCommandNode<S> ? child.getName() : "<" + child.getName() + ">";
			String rest = child.getChildren().isEmpty() ? "" : depth <= 1 ? "..." : usage(child, src, depth - 1);
			parts.add(rest.isEmpty() ? token : token + " " + rest);
		}
		if (parts.isEmpty()) return "";
		String inner = String.join("|", parts);
		if (node.getCommand() != null) return "[" + inner + "]";
		return parts.size() > 1 && parts.stream().anyMatch(p -> p.contains(" ")) ? "(" + inner + ")" : inner;
	}

	private static int debugLocation(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		src.sendFeedback(Component.literal("§d[Kumoe] §7Location"));
		line(src, "Hypixel", SkyBlock.onHypixel());
		line(src, "SkyBlock", SkyBlock.inSkyBlock());
		line(src, "Island", SkyBlock.island() + (SkyBlock.islandName().isEmpty() ? "" : " (\"" + SkyBlock.islandName() + "\")"));
		line(src, "Area", SkyBlock.area().isEmpty() ? "-" : SkyBlock.area());
		line(src, "Sidebar", SkyBlock.scoreboardTitle().isEmpty() ? "-" : SkyBlock.scoreboardTitle());
		return Command.SINGLE_SUCCESS;
	}

	/**
	 * Every sidebar line as Kumoe reads it, then its raw parts (team prefix | player name | team suffix) with odd
	 * characters escaped. Also written to the log; click to copy.
	 */
	private static int debugSidebar(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.level == null) return 0;
		net.minecraft.world.scores.Scoreboard sb = mc.level.getScoreboard();
		net.minecraft.world.scores.Objective obj = sb.getDisplayObjective(net.minecraft.world.scores.DisplaySlot.SIDEBAR);
		if (obj == null) {
			src.sendError(Component.literal("[Kumoe] No sidebar shown."));
			return 0;
		}
		java.util.List<String> lines = new java.util.ArrayList<>();
		sb.listPlayerScores(obj).stream().filter(e -> !e.isHidden())
			.sorted(java.util.Comparator.comparing(net.minecraft.world.scores.PlayerScoreEntry::value).reversed())
			.limit(15)
			.forEach(e -> {
				net.minecraft.world.scores.PlayerTeam team = sb.getPlayersTeam(e.owner());
				String prefix = team == null ? "" : team.getPlayerPrefix().getString();
				String suffix = team == null ? "" : team.getPlayerSuffix().getString();
				String full = net.minecraft.world.scores.PlayerTeam.formatNameForTeam(team, e.ownerName()).getString();
				lines.add(dev.janisfox.util.TextUtil.clean(full) + "   <=   " + escape(prefix) + " | " + escape(e.ownerName().getString())
					+ " | " + escape(suffix));
			});
		String all = String.join("\n", lines);
		dev.janisfox.Kumoe.LOGGER.info("Sidebar debug:\n{}", all);
		src.sendFeedback(Component.literal("§d[Kumoe] §7Sidebar §8(read   <=   prefix | name | suffix; click to copy, also in latest.log)")
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		for (String l : lines) src.sendFeedback(Component.literal("§7" + l.replace("§", "&"))
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		return Command.SINGLE_SUCCESS;
	}

	/** {@code §} as {@code &}, everything outside printable ASCII as {@code \\uXXXX}. */
	private static String escape(String s) {
		StringBuilder out = new StringBuilder(s.length() + 16);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§') out.append('&');
			else if (c >= 32 && c < 127) out.append(c);
			else out.append(String.format(java.util.Locale.ROOT, "\\u%04X", (int) c));
		}
		return out.toString();
	}

	/** Recent raw action bars and what the status HUD read from them; also written to the log, click to copy. */
	private static int debugActionBar(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		java.util.List<String> lines = dev.janisfox.hudwidgets.StatusBars.debugDump();
		String all = String.join("\n", lines);
		dev.janisfox.Kumoe.LOGGER.info("Action bar debug:\n{}", all);
		src.sendFeedback(Component.literal("§d[Kumoe] §7Action bar §8(click to copy, also in latest.log)")
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		for (String l : lines) src.sendFeedback(Component.literal("§7" + l.replace("§", "&"))
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		return Command.SINGLE_SUCCESS;
	}

	/** Slayer quest parse result, internal state and recent slayer events; also written to the log, click to copy. */
	private static int debugSlayer(CommandContext<FabricClientCommandSource> ctx) {
		return dump(ctx, "Slayer quest", dev.janisfox.slayer.SlayerQuest.debugDump());
	}

	/** Chat and action bar hooks that haven't fired since the last reset (game start or capture start), by class. */
	private static int debugPatterns(CommandContext<FabricClientCommandSource> ctx) {
		java.util.List<ChatHooks.Handler> all = ChatHooks.handlers();
		java.util.Map<String, java.util.List<String>> idle = new java.util.TreeMap<>();
		int fired = 0, overridden = 0;
		for (ChatHooks.Handler h : all) {
			if (h.isOverridden()) overridden++;
			if (h.hits() > 0) fired++;
			else idle.computeIfAbsent(h.owner(), k -> new java.util.ArrayList<>()).add(h.kind() + " " + h.regex());
		}
		java.util.List<String> lines = new java.util.ArrayList<>();
		lines.add(all.size() + " hooks, " + fired + " fired" + (overridden > 0 ? ", " + overridden + " replaced by the data repo" : "")
			+ ". Not fired yet (normal for activities you haven't done):");
		idle.forEach((owner, regexes) -> {
			lines.add(owner + " (" + regexes.size() + ")");
			for (String r : regexes) lines.add("   " + r);
		});
		lines.add("Record what Hypixel sends with /kumoe debug capture start.");
		return dump(ctx, "Chat hooks", lines);
	}

	private static int debugCaptureStatus(CommandContext<FabricClientCommandSource> ctx) {
		if (!LineCapture.running()) {
			ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Not capturing. §f/kumoe debug capture start §7records chat, action bar, sidebar and tab lines (not other players' chat) until §f/kumoe debug capture stop§7."));
		} else {
			ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Capturing: " + LineCapture.counts() + ". §f/kumoe debug capture stop §7writes the file."));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static int debugCaptureStart(CommandContext<FabricClientCommandSource> ctx) {
		LineCapture.start();
		ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Capture started. Play normally, then §f/kumoe debug capture stop§7."));
		return Command.SINGLE_SUCCESS;
	}

	private static int debugCaptureStop(CommandContext<FabricClientCommandSource> ctx) {
		if (!LineCapture.running()) return debugCaptureStatus(ctx);
		try {
			java.nio.file.Path file = LineCapture.stop();
			String path = file.toAbsolutePath().toString();
			ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Capture saved: §f" + file.getFileName() + " §8(click to open)")
				.withStyle(st -> st.withClickEvent(new ClickEvent.OpenFile(path))));
		} catch (java.io.IOException e) {
			Kumoe.LOGGER.error("Writing line capture failed", e);
			ctx.getSource().sendError(Component.literal("[Kumoe] Couldn't write the capture: " + e.getMessage()));
		}
		return Command.SINGLE_SUCCESS;
	}

	/** Prints debug lines to chat (click to copy) and the log. */
	private static int dump(CommandContext<FabricClientCommandSource> ctx, String title, java.util.List<String> lines) {
		FabricClientCommandSource src = ctx.getSource();
		String all = String.join("\n", lines);
		dev.janisfox.Kumoe.LOGGER.info("{} debug:\n{}", title, all);
		src.sendFeedback(Component.literal("§d[Kumoe] §7" + title + " §8(click to copy, also in latest.log)")
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		for (String l : lines) src.sendFeedback(Component.literal("§7" + l.replace("§", "&"))
			.withStyle(st -> st.withClickEvent(new net.minecraft.network.chat.ClickEvent.CopyToClipboard(all))));
		return Command.SINGLE_SUCCESS;
	}

	private static int debugItem(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		SkyBlockItem item = SkyBlockItem.of(src.getPlayer().getMainHandItem());
		if (item == null) {
			src.sendError(Component.literal("[Kumoe] Not holding a SkyBlock item."));
			return 0;
		}
		src.sendFeedback(Component.literal("§d[Kumoe] §7Held item"));
		line(src, "ID", item.id());
		line(src, "Rarity", item.rarity().displayName() + (item.recombobulated() ? " (recombobulated)" : ""));
		line(src, "Reforge", item.hasReforge() ? item.reforge() : "-");
		line(src, "Stars", item.stars());
		line(src, "Potato books", item.hotPotatoBooks());
		line(src, "Enchants", item.enchants().isEmpty() ? "-" : item.enchants().toString());
		return Command.SINGLE_SUCCESS;
	}

	private static int priceStatus(CommandContext<FabricClientCommandSource> ctx) {
		FabricClientCommandSource src = ctx.getSource();
		src.sendFeedback(Component.literal("§d[Kumoe] §7Prices"));
		line(src, "Bazaar", priceSource(Prices.bazaarCount(), Prices.bazaarAge()));
		line(src, "Lowest BIN", priceSource(Prices.lowestBinCount(), Prices.lowestBinAge()));
		line(src, "NPC", priceSource(Prices.npcCount(), Prices.npcAge()));
		line(src, "Recipes", Recipes.loading() ? "loading..."
			: Recipes.count() == 0 ? "not loaded"
			: Recipes.count() + " items, NEU " + Recipes.commit().substring(0, Math.min(7, Recipes.commit().length())));
		line(src, "Refresh", CoreSettings.PRICE_REFRESH_MINUTES.get() + " min");
		String error = Prices.lastError();
		if (!error.isEmpty()) line(src, "Last error", "§c" + error);
		if (Recipes.error() != null) line(src, "Recipe error", "§c" + Recipes.error());
		for (ServiceStatus.Outage o : ServiceStatus.outages()) {
			line(src, o.service(), "§eunreachable (" + o.error() + "), data "
				+ (o.dataAge() == null ? "never loaded" : TextUtil.formatAge(o.dataAge()) + " old"));
		}
		ItemStack held = src.getPlayer().getMainHandItem();
		PriceKeys keys = PriceKeys.of(held);
		if (keys != null) {
			line(src, "Held item keys", keys.bazaar() + " / " + keys.auction());
			Double craft = Recipes.craftCost(keys.auction());
			line(src, "Craft cost", craft == null ? "-" : TextUtil.formatCoins(craft));
		}
		return Command.SINGLE_SUCCESS;
	}

	private static String priceSource(int count, Duration age) {
		return age == null ? "not loaded" : count + " items, updated " + TextUtil.formatAge(age) + " ago";
	}

	private static int priceRefresh(CommandContext<FabricClientCommandSource> ctx) {
		Prices.refresh(true);
		ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7Refreshing prices..."));
		return Command.SINGLE_SUCCESS;
	}

	private static void line(FabricClientCommandSource src, String key, Object value) {
		src.sendFeedback(Component.literal("§8 • §7" + key + ": §f" + value));
	}

	private static Command<FabricClientCommandSource> open(Supplier<Screen> screen) {
		return ctx -> {
			KumoeClient.openScreen(screen.get());
			return Command.SINGLE_SUCCESS;
		};
	}
}
