package dev.janisfox.slayer;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Rewrites the name tag of damage indicator armor stands on the client. Called by {@code EntityRendererMixin} when a
 * name tag is extracted; results are cached per entity id and keyed by the identity of the entity's custom name, so
 * the regex only runs when the name changes. The entity itself is never modified.
 */
public final class DamageSplash {
	/** Outcome for one name tag: use {@code text}, which is null to hide the tag. */
	public record Result(Component text) {}

	private record Entry(Component source, boolean damage, Result result) {}

	// "✧12,345,678✧" (crit) or "12,345" or "12,345⚔"
	private static final Pattern DAMAGE = Pattern.compile("^(✧)?\\s*(\\d[\\d,]*)\\s*(✧|[^\\d\\s,]{0,3})?$");
	private static final Map<Integer, Entry> CACHE = new HashMap<>();
	private static int ticks;

	private DamageSplash() {}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks >= 1200 || CACHE.size() > 2000) {
				ticks = 0;
				CACHE.clear();
			}
		});
	}

	/** Returns null to leave the name tag untouched. */
	public static Result process(Entity entity) {
		if (!(entity instanceof ArmorStand) || !SlayerSettings.DAMAGE.isEnabled()) return null;
		Component name = entity.getCustomName();
		if (name == null) return null;
		Entry e = CACHE.get(entity.getId());
		if (e == null || e.source() != name) {
			e = compute(name);
			CACHE.put(entity.getId(), e);
		}
		return e.damage() ? e.result() : null;
	}

	private static Entry compute(Component name) {
		String s = name.getString();
		Matcher m = DAMAGE.matcher(dev.janisfox.util.TextUtil.strip(s).strip());
		if (!m.matches()) return new Entry(name, false, null);
		if (SlayerSettings.DAMAGE_MODE.get() == SlayerSettings.DamageMode.HIDE) return new Entry(name, true, new Result(null));
		boolean crit = m.group(1) != null;
		double v = Double.parseDouble(m.group(2).replace(",", ""));
		String suffix = m.group(3) == null ? "" : m.group(3);
		String text = (crit ? "✧" : "") + compact(v) + (crit && suffix.equals("✧") ? "" : suffix) + (crit ? "✧" : "");
		Style style = firstDigitStyle(name);
		return new Entry(name, true, new Result(Component.literal(text).withStyle(style)));
	}

	private static Style firstDigitStyle(Component name) {
		Optional<Style> found = name.visit((style, str) -> {
			for (int i = 0; i < str.length(); i++) {
				if (Character.isDigit(str.charAt(i))) return Optional.of(style);
			}
			return Optional.empty();
		}, Style.EMPTY);
		return found.orElse(Style.EMPTY);
	}

	/** {@code 950}, {@code 12.3k}, {@code 12.3M}, {@code 1.5B}, {@code 2T}. */
	static String compact(double v) {
		if (v < 1_000) return String.valueOf((long) v);
		String unit;
		double d;
		if (v < 1e6) { d = v / 1e3; unit = "k"; }
		else if (v < 1e9) { d = v / 1e6; unit = "M"; }
		else if (v < 1e12) { d = v / 1e9; unit = "B"; }
		else { d = v / 1e12; unit = "T"; }
		String s = String.format(Locale.ROOT, d >= 100 ? "%.0f" : "%.1f", d);
		if (s.endsWith(".0")) s = s.substring(0, s.length() - 2);
		return s + unit;
	}
}
