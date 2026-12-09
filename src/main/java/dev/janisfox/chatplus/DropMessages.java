package dev.janisfox.chatplus;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.feature.Feature;
import dev.janisfox.feature.Features;
import dev.janisfox.price.Prices;
import dev.janisfox.repo.RepoItems;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.TextUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;

/** Adds prices to rare drop messages and compacts {@code [Sacks]} change messages with their value. */
public final class DropMessages {
	// Example: "RARE DROP! Enchanted Book (+250% ✯ Magic Find)"  /  "PET DROP! Griffin (+10% ✯ Magic Find)"  /  "CRAZY RARE DROP! 2x Wither Essence"
	private static final Pattern DROP = Patterns.compile("chatplus.DropMessages.DROP", "^(?:[A-Z]+ )*(?:RARE )?DROP! (?:(\\d+)x )?(.+?)(?: \\([^)]*Magic Find\\))?$");
	// Example: "[Sacks] +24 items. (Last 5s.)"  /  "[Sacks] +1,200 items, -3 items. (Last 10s.)"
	private static final Pattern SACKS = Patterns.compile("chatplus.DropMessages.SACKS", "^\\[Sacks\\] (.*?)\\.? \\(Last (\\d+)s\\.?\\)$");
	// Example (hover line): "+12 Enchanted Coal" / "-3 Coal (Mining Sack)" / "Added 12 Coal"
	private static final Pattern SACK_LINE = Patterns.compile("chatplus.DropMessages.SACK_LINE", "^(?:([+-])\\s?|(Added|Removed) )([\\d,]+)x? (.+?)(?: \\(.*\\))?$");

	public static final Feature DROPS = Features.register(new Feature("chat.drop_price", Category.CHAT, "Price on rare drops")
		.description("Appends the value of the dropped item to rare drop messages."));
	public static final Feature SACKS_FEATURE = Features.register(new Feature("chat.sack_value", Category.CHAT, "Sack messages with value")
		.description("Shows the coin value of a [Sacks] change message and drops the \"(Last Ns)\" part."));
	public static final BoolSetting KEEP_TIME = Settings.register(new BoolSetting("chat.sack_value.keep_time", Category.CHAT, "Keep the time span", false)
		.description("Keep \"(Last 5s.)\" at the end of sack messages.").parent(SACKS_FEATURE));

	private DropMessages() {}

	/** Loads the class so its features and settings register at startup. */
	static void init() {}

	static void edits(Component message, String text, List<ChatText.Edit> out) {
		if (DROPS.isEnabled()) {
			Matcher m = DROP.matcher(text);
			if (m.matches()) {
				double each = itemValue(m.group(2));
				if (!Double.isNaN(each)) {
					int count = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
					out.add(ChatText.Edit.insert(text.length(), " (" + TextUtil.formatCoinsShort(each * count) + ")", 0xFFAA00));
				}
				return;
			}
		}
		if (SACKS_FEATURE.isEnabled()) {
			Matcher m = SACKS.matcher(text);
			if (m.matches()) {
				double total = sackValue(message);
				String value = Double.isNaN(total) ? "" : " (" + (total >= 0 ? "+" : "-") + TextUtil.formatCoinsShort(Math.abs(total)) + " coins)";
				if (value.isEmpty()) return;
				if (KEEP_TIME.get()) {
					out.add(ChatText.Edit.insert(text.length(), value, 0xFFAA00));
				} else {
					int at = text.indexOf(" (Last ");
					out.add(ChatText.Edit.replace(at, text.length(), value));
				}
			}
		}
	}

	private static double sackValue(Component message) {
		HoverEvent.ShowText[] found = new HoverEvent.ShowText[1];
		message.visit((style, s) -> {
			if (found[0] == null && style.getHoverEvent() instanceof HoverEvent.ShowText st) found[0] = st;
			return java.util.Optional.empty();
		}, Style.EMPTY);
		if (found[0] == null) return Double.NaN;
		String hover = found[0].value().getString();
		double total = 0;
		boolean any = false;
		boolean removing = false;
		for (String raw : hover.split("\n")) {
			String line = TextUtil.strip(raw).strip();
			if (line.equalsIgnoreCase("Removed") || line.startsWith("Removed items")) removing = true;
			else if (line.equalsIgnoreCase("Added") || line.startsWith("Added items")) removing = false;
			Matcher m = SACK_LINE.matcher(line);
			if (!m.matches()) continue;
			boolean negative = m.group(1) != null ? m.group(1).equals("-") : m.group(2).equals("Removed");
			if (m.group(1) == null && m.group(2) == null) negative = removing;
			double v = itemValue(m.group(4));
			if (Double.isNaN(v)) continue;
			long amount = Long.parseLong(m.group(3).replace(",", ""));
			total += (negative ? -1 : 1) * v * amount;
			any = true;
		}
		return any ? total : Double.NaN;
	}

	/** Sell value of one item by display name, NaN when unknown. */
	static double itemValue(String name) {
		RepoItems.Item item = RepoItems.byName(name.strip().toLowerCase(Locale.ROOT));
		if (item == null) return Double.NaN;
		Prices.BazaarPrice bz = Prices.bazaar(item.id());
		if (bz != null && bz.instantSell() > 0) return bz.instantSell();
		Double bin = Prices.lowestBin(item.id());
		if (bin != null) return bin;
		Double npc = Prices.npcSell(item.id());
		return npc != null ? npc : Double.NaN;
	}
}
