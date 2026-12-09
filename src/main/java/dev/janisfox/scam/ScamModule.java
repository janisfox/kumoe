package dev.janisfox.scam;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import dev.janisfox.KumoeClient;
import dev.janisfox.chat.ChatHooks;
import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.IntSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.market.TradeValue;
import dev.janisfox.module.Module;
import dev.janisfox.screen.ContainerHooks;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

/**
 * Scam protection (W16): chat risk check with a rule scorer ({@link ScamScorer}), black and whitelist, trade warnings
 * and a review queue ({@link ScamData}, {@link ScamScreen}). Everything here only warns; nothing is sent to the server
 * and nobody is removed from a party for you.
 */
public final class ScamModule implements Module {
	public static final Feature CHAT = Features.register(new Feature("scam.chat", Category.SCAM, "Chat risk check")
		.description("Scores incoming player messages against scam patterns (fake trades, lending, giveaways, links, urgency) and adds a warning line with details, mark safe and blacklist actions."));
	public static final IntSetting THRESHOLD = Settings.register(
		new IntSetting("scam.threshold", Category.SCAM, "Warning threshold", 40, 10, 100)
			.step(5).description("Minimum score (0-100) before a message is flagged. Lower warns more often.").parent(CHAT));
	public static final BoolSetting HIDE = Settings.register(
		new BoolSetting("scam.mark_original", Category.SCAM, "Show matched rules in the warning", true).parent(CHAT));

	public static final Feature LISTS = Features.register(new Feature("scam.lists", Category.SCAM, "Blacklist and whitelist")
		.description("Warns when a blacklisted player messages, trades with or invites you. Whitelisted players are never flagged. Manage with /kumoe scam."));
	public static final Feature TRADE = Features.register(new Feature("scam.trade", Category.SCAM, "Trade warnings")
		.description("In the trade window, warns about blacklisted or unknown partners and about items worth far more than what you get."));
	public static final IntSetting TRADE_MIN = Settings.register(
		new IntSetting("scam.trade.min", Category.SCAM, "Warn above value", 5, 1, 1000)
			.format(v -> v + "M coins").description("Only warn about lopsided trades when you give more than this.").parent(TRADE));

	// Example: "[MVP+] Steve: hello", "Party > [VIP] Steve: hi", "From [MVP] Steve: hey", "[213] [MVP+] Steve: hi"
	private static final Pattern PLAYER_CHAT = Patterns.compile("scam.ScamModule.PLAYER_CHAT", 
		"^(?:\\[\\d{1,3}\\] )?(?:(?:Party|Guild|Officer|Co-op) > |From )?(?:\\[[A-Za-z+]+\\] )?(\\w{3,16})(?: \\[[^\\]]{1,10}\\])?: (.+)$");
	// Example: "Steve has sent you a trade request. Click here to accept!"
	private static final Pattern TRADE_REQUEST = Patterns.compile("scam.ScamModule.TRADE_REQUEST", "^(?:\\[[A-Za-z+]+\\] )?(\\w{3,16}) has sent you a trade request\\..*$");
	// Example: "[MVP+] Steve has invited you to join their party!"
	private static final Pattern PARTY_INVITE = Patterns.compile("scam.ScamModule.PARTY_INVITE", "^(?:\\[[A-Za-z+]+\\] )?(\\w{3,16}) has invited you to join their party!.*$");

	private final ScamScorer scorer = new ScamScorer();
	private String warnedTradeWith = "";

	@Override
	public void init() {
		ScamData.init();
		ChatHooks.onChat(PLAYER_CHAT, this::onChat);
		ChatHooks.onChat(TRADE_REQUEST, m -> listedWarning(m.group(1), "sent you a trade request"));
		ChatHooks.onChat(PARTY_INVITE, m -> listedWarning(m.group(1), "invited you to a party"));
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!TRADE.isEnabled()) return;
			TradeValue.Sides s = TradeValue.read(screen);
			if (s == null) {
				warnedTradeWith = "";
				return;
			}
			if (s.partner().equalsIgnoreCase(warnedTradeWith)) return;
			warnedTradeWith = s.partner();
			if (ScamData.isBlack(s.partner())) Notify.chat(Component.literal("§cTrading with blacklisted player " + s.partner() + "!"), true);
			else if (!ScamData.isWhite(s.partner())) Notify.chat(Component.literal("§7Trade partner " + s.partner() + " is not on your whitelist."));
		});
		registerTradeLopsidedCheck();

		KumoeCommands.sub(() -> literal("scam")
			.executes(CommandSender.command(ctx -> {
				KumoeClient.openScreen(new ScamScreen(null));
				return Command.SINGLE_SUCCESS;
			}))
			.then(nameCmd("black", n -> {
				ScamData.blacklist(n);
				return "§7Blacklisted §f" + n;
			}))
			.then(nameCmd("white", n -> {
				ScamData.whitelist(n);
				return "§7Whitelisted §f" + n;
			}))
			.then(nameCmd("remove", n -> ScamData.unlist(n) ? "§7Removed §f" + n : "§7" + n + " was not listed"))
			.then(literal("list").executes(CommandSender.command(ctx -> {
				Notify.chat(Component.literal("§7Blacklist: §f" + String.join(", ", ScamData.black())));
				Notify.chat(Component.literal("§7Whitelist: §f" + String.join(", ", ScamData.white())));
				return Command.SINGLE_SUCCESS;
			})))
			.then(idCmd("details", f -> {
				Notify.chat(Component.literal("§e" + f.player + " §7(score " + f.score + "): §f" + f.message));
				Notify.chat(Component.literal("§7Matched: §f" + String.join(", ", f.reasons)));
			}))
			.then(idCmd("safe", f -> {
				ScamData.verdict(f, "safe");
				ScamData.whitelist(f.player);
				Notify.chat(Component.literal("§7Marked §f" + f.player + " §7as safe."));
			}))
			.then(idCmd("scam", f -> {
				ScamData.verdict(f, "scam");
				ScamData.blacklist(f.player);
				Notify.chat(Component.literal("§7Blacklisted §f" + f.player + "§7."));
			})));
	}

	private void registerTradeLopsidedCheck() {
		ContainerHooks.onRender((screen, g, mx, my) -> {
			if (!TRADE.isEnabled()) return;
			TradeValue.Sides s = TradeValue.read(screen);
			if (s == null || ScamData.isWhite(s.partner())) return;
			if (s.mine() < TRADE_MIN.get() * 1_000_000.0 || s.mine() <= s.theirs() * 1.5) return;
			var t = dev.janisfox.ui.Theme.current;
			var font = Minecraft.getInstance().font;
			int x = ContainerHooks.left(screen), y = ContainerHooks.top(screen) - 14;
			g.text(font, "Scam check: you give " + TextUtil.formatCoinsShort(s.mine()) + " and get " + TextUtil.formatCoinsShort(s.theirs()), x, y, t.danger(), false);
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> nameCmd(String lit, java.util.function.Function<String, String> action) {
		return literal(lit).then(argument("player", StringArgumentType.word()).executes(CommandSender.command(ctx -> {
			Notify.chat(Component.literal(action.apply(StringArgumentType.getString(ctx, "player"))));
			return Command.SINGLE_SUCCESS;
		})));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> idCmd(String lit, java.util.function.Consumer<ScamData.Flag> action) {
		return literal(lit).then(argument("id", IntegerArgumentType.integer(1)).executes(CommandSender.command(ctx -> {
			ScamData.Flag f = ScamData.flag(IntegerArgumentType.getInteger(ctx, "id"));
			if (f == null) Notify.chat("That flagged message is no longer in the review queue.");
			else action.accept(f);
			return Command.SINGLE_SUCCESS;
		})));
	}

	private void onChat(Matcher m) {
		String player = m.group(1), text = m.group(2);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null && player.equalsIgnoreCase(mc.player.getName().getString())) return;
		if (LISTS.isEnabled() && ScamData.isBlack(player)) listedWarning(player, "wrote in chat");
		if (!CHAT.isEnabled() || (LISTS.isEnabled() && ScamData.isWhite(player))) return;
		ScamScorer.Hit hit = scorer.score(player, text);
		if (hit.score() < THRESHOLD.get()) return;
		ScamData.Flag f = ScamData.add(player, text, hit.score(), hit.reasons());
		MutableComponent line = Component.literal("Possible scam from " + player + " (risk " + hit.score() + "/100)")
			.withStyle(ChatFormatting.RED);
		if (HIDE.get()) line.append(Component.literal(" " + String.join(", ", hit.reasons())).withStyle(ChatFormatting.GRAY));
		line.append(action(" [details]", "kumoe scam details " + f.id, "Show the flagged message", ChatFormatting.YELLOW));
		line.append(action(" [safe]", "kumoe scam safe " + f.id, "Mark " + player + " as safe", ChatFormatting.GREEN));
		line.append(action(" [blacklist]", "kumoe scam scam " + f.id, "Blacklist " + player, ChatFormatting.RED));
		Notify.chat(line, true);
	}

	private static MutableComponent action(String label, String command, String hover, ChatFormatting color) {
		return Component.literal(label).withStyle(s -> s.withColor(color)
			.withClickEvent(new ClickEvent.RunCommand(command))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	private static void listedWarning(String player, String what) {
		if (!LISTS.isEnabled() || !ScamData.isBlack(player)) return;
		Notify.chat(Component.literal("§cBlacklisted player " + player + " " + what + "!"), true);
	}
}
