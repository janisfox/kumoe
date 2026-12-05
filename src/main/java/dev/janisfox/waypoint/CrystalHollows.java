package dev.janisfox.waypoint;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import dev.janisfox.skyblock.Island;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/**
 * Crystal Hollows support. Locations shared in chat get their proper name, entering a named area adds a waypoint, and
 * lobby waypoints are dropped when a new lobby is joined (the map differs per lobby) unless pinned.
 * Waypoints created here have {@link Waypoint#lobby} set and live in the normal Crystal Hollows set.
 */
final class CrystalHollows {
	/** Canonical name -> aliases (lower case) that may appear in chat. */
	private static final Map<String, String[]> LOCATIONS = new LinkedHashMap<>();
	private static final Map<String, Pattern> ALIAS = new LinkedHashMap<>();

	static {
		LOCATIONS.put("Jungle Temple", new String[] {"jungle temple", "temple"});
		LOCATIONS.put("Mines of Divan", new String[] {"mines of divan", "divan"});
		LOCATIONS.put("Goblin Queen's Den", new String[] {"goblin queen's den", "goblin queens den", "goblin queen", "queen's den", "gqd"});
		LOCATIONS.put("Lost Precursor City", new String[] {"lost precursor city", "precursor city", "lost precursor", "lpc"});
		LOCATIONS.put("Khazad-dûm", new String[] {"khazad-dûm", "khazad-dum", "khazad dum", "khazad"});
		LOCATIONS.put("Fairy Grotto", new String[] {"fairy grotto", "grotto"});
		LOCATIONS.put("Corleone", new String[] {"corleone"});
		LOCATIONS.put("King Yolkar", new String[] {"king yolkar", "yolkar"});
		LOCATIONS.put("Odawa", new String[] {"odawa"});
		LOCATIONS.put("Crystal Nucleus", new String[] {"crystal nucleus", "nucleus"});
		LOCATIONS.put("Dragon's Lair", new String[] {"dragon's lair", "dragons lair"});
		LOCATIONS.put("Goblin Holdout", new String[] {"goblin holdout"});
		LOCATIONS.put("Precursor Remnants", new String[] {"precursor remnants"});
		LOCATIONS.put("Magma Fields", new String[] {"magma fields"});
		LOCATIONS.put("Mithril Deposits", new String[] {"mithril deposits"});
		for (Map.Entry<String, String[]> e : LOCATIONS.entrySet()) {
			StringBuilder sb = new StringBuilder("(?<![\\p{L}\\d])(?:");
			for (int i = 0; i < e.getValue().length; i++) sb.append(i == 0 ? "" : "|").append(Pattern.quote(e.getValue()[i]));
			ALIAS.put(e.getKey(), Pattern.compile(sb.append(")(?![\\p{L}\\d])").toString()));
		}
	}

	private static String lastArea = "";
	/** The client level we were last in the Hollows with; a different one on entry means a different lobby. */
	private static Object lastLevel;
	private static int ticks;

	private CrystalHollows() {}

	static void init() {
		SkyBlock.onIslandChange(CrystalHollows::onIslandChange);
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (++ticks < 20) return;
			ticks = 0;
			Waypoints.purgeExpired();
			checkArea(mc);
		});
	}

	/** Canonical location named in {@code text}, or null. Only the Crystal Hollows names; checked in table order. */
	static String locationIn(String text) {
		String lower = text.toLowerCase(Locale.ROOT);
		for (Map.Entry<String, Pattern> e : ALIAS.entrySet()) {
			if (e.getValue().matcher(lower).find()) return e.getKey();
		}
		return null;
	}

	private static String ascii(String s) {
		return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
	}

	private static void onIslandChange(Island island) {
		if (island == Island.CRYSTAL_HOLLOWS && Minecraft.getInstance().level != lastLevel) {
			// A new client level (server transfer) means a new lobby; a mere tab list hiccup keeps the same level.
			List<Waypoint> list = Waypoints.list(Island.CRYSTAL_HOLLOWS.name());
			if (list.removeIf(w -> w.lobby && !w.pinned)) Waypoints.changed();
		}
		lastArea = "";
	}

	private static void checkArea(Minecraft mc) {
		if (!SkyBlock.isOn(Island.CRYSTAL_HOLLOWS) || mc.player == null) return;
		lastLevel = mc.level;
		String area = SkyBlock.area();
		if (area.equals(lastArea)) return;
		lastArea = area;
		if (!WaypointSettings.CRYSTAL_HOLLOWS.isEnabled() || !WaypointSettings.CH_AUTO.get() || area.isEmpty()) return;

		String canonical = null;
		String normArea = ascii(area);
		for (String name : LOCATIONS.keySet()) {
			if (ascii(name).equals(normArea)) canonical = name;
		}
		if (canonical == null) return;

		String key = Island.CRYSTAL_HOLLOWS.name();
		BlockPos p = mc.player.blockPosition();
		for (Waypoint w : Waypoints.list(key)) {
			if (ascii(w.name).equals(ascii(canonical)) && Math.abs(w.x - p.getX()) + Math.abs(w.z - p.getZ()) < 150) return;
		}
		Waypoint w = new Waypoint(canonical, p.getX(), p.getY(), p.getZ(), WaypointSettings.DEFAULT_COLOR.get());
		w.lobby = true;
		Waypoints.add(key, w);
		Notify.chat("Added Crystal Hollows waypoint §f" + canonical + "§7.");
	}
}
