package dev.janisfox.chatplus;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.config.EnumSetting;
import dev.janisfox.config.Named;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.input.KeybindSetting;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.util.CommandSender;
import dev.janisfox.util.TextUtil;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** {@code /kumoe calc}, {@code /kumoe sendcoords} (and its key) and {@code /kumoe mark}. */
final class ChatCommands {
	/** Where shared coordinates go. */
	enum Channel implements Named {
		ALL("Public chat", ""), PARTY("Party chat", "/pc "), GUILD("Guild chat", "/gc ");

		final String label;
		final String prefix;

		Channel(String label, String prefix) {
			this.label = label;
			this.prefix = prefix;
		}

		@Override
		public String displayName() { return label; }
	}

	static final EnumSetting<Channel> COORD_CHANNEL = Settings.register(
		new EnumSetting<>("chat.sendcoords.channel", Category.CHAT, "Share coordinates in", Channel.class, Channel.PARTY)
			.description("Chat that /kumoe sendcoords and its key post to."));
	static final KeybindSetting COORD_KEY = Settings.register(new KeybindSetting("send_coords", "Share coordinates", InputConstants.UNKNOWN.getValue())
		.description("Posts your coordinates to the chat chosen in the Chat settings (one message per press)."));

	private ChatCommands() {}

	static void init() {
		COORD_KEY.onPress(ChatCommands::sendCoords);
		KumoeCommands.sub(() -> ClientCommands.literal("sendcoords").executes(CommandSender.command(ctx -> {
			sendCoords();
			return Command.SINGLE_SUCCESS;
		})));
		KumoeCommands.sub(() -> ClientCommands.literal("calc")
			.then(ClientCommands.argument("expression", StringArgumentType.greedyString()).executes(ctx -> {
				String expr = StringArgumentType.getString(ctx, "expression");
				try {
					double v = Calc.eval(expr);
					ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7" + expr.strip() + " = §f" + format(v)
						+ (Math.abs(v) >= 1e6 ? " §7(" + TextUtil.formatCoins(v) + ")" : "")));
					return Command.SINGLE_SUCCESS;
				} catch (IllegalArgumentException e) {
					ctx.getSource().sendError(Component.literal("[Kumoe] " + e.getMessage()));
					return 0;
				}
			})));
		KumoeCommands.sub(() -> ClientCommands.literal("mark")
			.then(ClientCommands.argument("player", StringArgumentType.word()).executes(ctx -> {
				String name = StringArgumentType.getString(ctx, "player");
				boolean on = MarkedPlayers.toggle(name);
				ctx.getSource().sendFeedback(Component.literal("§d[Kumoe] §7" + name + (on ? " marked." : " no longer marked.")
					+ (MarkedPlayers.FEATURE.isEnabled() ? "" : " §8(Mark players is off in the settings.)")));
				return Command.SINGLE_SUCCESS;
			})));
	}

	private static String format(double v) {
		if (v == Math.rint(v) && Math.abs(v) < 1e15) return String.format("%,.0f", v);
		return TextUtil.formatCoinsShort(v);
	}

	private static void sendCoords() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		String where = SkyBlock.inSkyBlock() && !SkyBlock.area().isEmpty() ? " (" + SkyBlock.area() + ")" : "";
		String text = String.format("x: %d, y: %d, z: %d%s", (int) Math.floor(mc.player.getX()), (int) Math.floor(mc.player.getY()),
			(int) Math.floor(mc.player.getZ()), where);
		CommandSender.send(COORD_CHANNEL.get().prefix + text);
	}
}
