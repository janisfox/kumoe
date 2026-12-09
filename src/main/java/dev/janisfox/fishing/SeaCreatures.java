package dev.janisfox.fishing;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

import dev.janisfox.chat.ChatHooks;
import dev.janisfox.skyblock.SkyBlock;
import dev.janisfox.ui.Notify;
import dev.janisfox.ui.Theme;
import dev.janisfox.ui.hud.TextHud;
import dev.janisfox.util.DataStore;
import dev.janisfox.util.Patterns;
import dev.janisfox.util.RateTracker;
import net.minecraft.network.chat.Component;

/**
 * Sea creature catch tracker. Hypixel announces most catches with a creature specific chat line; those lines are
 * looked up in {@link #LINES}. Counts are kept per session and in total, plus a "since last" counter per rare.
 *
 * <p>The chat lines are written from memory. Lines marked {@code guess} may be slightly off and are the first thing
 * to check in game ({@code /kumoe fishing unknown} is not provided; simply compare with chat). Lookup ignores case
 * and surrounding whitespace.
 */
final class SeaCreatures {
	enum Rarity { COMMON, UNCOMMON, RARE, EPIC, LEGENDARY }

	record Creature(String name, Rarity rarity) {}

	static final class Data {
		Map<String, Integer> total = new TreeMap<>();
		/** Catches since the last catch of each rare creature. */
		Map<String, Integer> since = new TreeMap<>();
		int catches;
		int doubleHooks;
	}

	/** Chat: {@code "It's a Double Hook! Woot woot!"} (the next catch counts twice). */
	private static final Pattern DOUBLE_HOOK = Patterns.compile("fishing.SeaCreatures.DOUBLE_HOOK", "^It's a Double Hook!.*$");

	private static final Map<String, Creature> LINES = new HashMap<>();

	private static void add(String line, String name, Rarity rarity) {
		LINES.put(line.toLowerCase(Locale.ROOT), new Creature(name, rarity));
	}

	static {
		// Water. Lines marked "guess" are reconstructed from memory and may differ slightly on Hypixel.
		add("A Squid appeared.", "Squid", Rarity.COMMON);
		add("You caught a Sea Walker.", "Sea Walker", Rarity.COMMON); // guess
		add("Pitch darkness reveals a Night Squid.", "Night Squid", Rarity.COMMON);
		add("You've discovered a Sea Guardian.", "Sea Guardian", Rarity.COMMON); // guess
		add("It looks like you've disrupted the Sea Witch's brewing session. Watch out, she's furious!", "Sea Witch", Rarity.UNCOMMON);
		add("You reeled in a Sea Archer.", "Sea Archer", Rarity.UNCOMMON); // guess
		add("The Monster of the Deep emerges from the water.", "Monster of the Deep", Rarity.UNCOMMON); // guess
		add("Huh? A Catfish!", "Catfish", Rarity.RARE);
		add("Is this even a fish? It's the Carrot King!", "Carrot King", Rarity.RARE);
		add("Gross! A Sea Leech!", "Sea Leech", Rarity.RARE);
		add("You've forced the Guardian Defender out of hiding!", "Guardian Defender", Rarity.EPIC); // guess
		add("You have awoken the Deep Sea Protector!", "Deep Sea Protector", Rarity.EPIC); // guess
		add("The Water Hydra has come to test your strength.", "Water Hydra", Rarity.LEGENDARY);
		add("The Sea Emperor arises from the depths.", "Sea Emperor", Rarity.LEGENDARY);
		add("The Loch Emperor arises from the depths.", "The Loch Emperor", Rarity.LEGENDARY); // guess
		add("What is this creature!?", "Yeti", Rarity.LEGENDARY);
		add("A Great White Shark has emerged.", "Great White Shark", Rarity.LEGENDARY); // guess
		add("A tiny fin emerges from the water, you've caught a Nurse Shark.", "Nurse Shark", Rarity.UNCOMMON);
		add("You spot a fin as you reel in a Blue Shark.", "Blue Shark", Rarity.RARE);
		add("A striped beast emerges from the water, it's a Tiger Shark!", "Tiger Shark", Rarity.EPIC);
		add("The spirit of a long lost Phantom Fisher has come to haunt you.", "Phantom Fisher", Rarity.LEGENDARY);
		add("This can't be! The manifestation of death himself!", "Grim Reaper", Rarity.LEGENDARY);
		add("A Water Worm surfaces!", "Water Worm", Rarity.UNCOMMON); // guess
		add("A Poisoned Water Worm surfaces!", "Poisoned Water Worm", Rarity.UNCOMMON); // guess
		add("A Zombie Miner surfaces!", "Zombie Miner", Rarity.UNCOMMON); // guess
		add("An Abyssal Miner breaks out of the water!", "Abyssal Miner", Rarity.LEGENDARY);
		// Fishing festival / winter
		add("It's a snowman! It looks harmless.", "Frosty the Snowman", Rarity.COMMON);
		add("Frozen Steve fell into the pond long ago, never to resurface...until now!", "Frozen Steve", Rarity.UNCOMMON);
		add("The Grinch stole Jerry's presents!", "Grinch", Rarity.LEGENDARY); // guess
		add("Phew! It's only a Scarecrow.", "Scarecrow", Rarity.COMMON);
		add("You hear the howl of a Werewolf.", "Werewolf", Rarity.EPIC); // guess
		add("This is the part of the story where the Nightmare begins.", "Nightmare", Rarity.EPIC); // guess
		add("The Reindrake forms from the depths.", "Reindrake", Rarity.LEGENDARY); // guess
		// Crimson Isle (lava)
		add("A Flaming Worm surfaces!", "Flaming Worm", Rarity.UNCOMMON); // guess
		add("A Lava Blaze has appeared.", "Lava Blaze", Rarity.RARE); // guess
		add("A Lava Pigman emerges from the lava.", "Lava Pigman", Rarity.RARE); // guess
		add("From beneath the lava appears a Magma Slug.", "Magma Slug", Rarity.UNCOMMON); // guess
		add("You hear a faint Moo from the lava... A Moogma appears.", "Moogma", Rarity.UNCOMMON); // guess
		add("A Lava Leech emerges!", "Lava Leech", Rarity.UNCOMMON); // guess
		add("You feel the heat radiating as a Pyroclastic Worm surfaces.", "Pyroclastic Worm", Rarity.EPIC); // guess
		add("A Lava Flame flies out from beneath the lava.", "Lava Flame", Rarity.EPIC); // guess
		add("A Fire Eel slithers out from the depths.", "Fire Eel", Rarity.EPIC); // guess
		add("Taurus and his steed emerge.", "Taurus", Rarity.EPIC); // guess
		add("WOAH! A Plhlegblast appeared!", "Plhlegblast", Rarity.LEGENDARY);
		add("You hear a massive rumble as Thunder emerges.", "Thunder", Rarity.LEGENDARY);
		add("You have angered a legendary creature... Lord Jawbus has arrived.", "Lord Jawbus", Rarity.LEGENDARY);
		add("A Vanquisher is spawning nearby!", "Vanquisher", Rarity.LEGENDARY);
		add("A massive Titanoboa surfaces. Its body stretches as far as the eye can see.", "Titanoboa", Rarity.LEGENDARY); // guess
	}

	private static DataStore<Data> store;
	private static final Map<String, Integer> SESSION = new LinkedHashMap<>();
	private static int sessionCatches;
	private static final RateTracker RATE = new RateTracker(Duration.ofMinutes(3));
	private static long doubleHookAt;

	private SeaCreatures() {}

	static void init() {
		store = DataStore.of("fishing_catches", Data.class, Data::new);
		ChatHooks.onChat(DOUBLE_HOOK, m -> {
			if (!FishingModule.CREATURES.isEnabled()) return;
			doubleHookAt = System.currentTimeMillis();
			store.edit(d -> d.doubleHooks++);
		});
		ChatHooks.onChat("^.{4,160}$", m -> {
			if (!FishingModule.CREATURES.isEnabled()) return;
			Creature c = LINES.get(m.group().trim().toLowerCase(Locale.ROOT));
			if (c != null) record(c);
		});
		TextHud.of("fishing.creatures", "Sea creatures", SeaCreatures::lines)
			.title("Sea creatures")
			.refreshTicks(20)
			.minWidth(110)
			.at(0.01f, 0.4f)
			.showWhen(() -> FishingModule.CREATURES.isEnabled() && SkyBlock.inSkyBlock())
			.register();
	}

	static void resetSession() {
		SESSION.clear();
		sessionCatches = 0;
		RATE.reset();
	}

	/** True if {@code name} is a creature this tracker knows (used to pick sea creatures out of all mobs). */
	static boolean isCreature(String name) {
		for (Creature c : LINES.values()) if (c.name().equalsIgnoreCase(name)) return true;
		return false;
	}

	static boolean isRare(String name) {
		for (String r : FishingModule.RARES.get()) if (r.equalsIgnoreCase(name)) return true;
		return false;
	}

	private static void record(Creature c) {
		boolean dbl = System.currentTimeMillis() - doubleHookAt < 15_000;
		if (dbl) doubleHookAt = 0;
		int n = dbl ? 2 : 1;
		Data d = store.get();
		int gap = d.since.getOrDefault(c.name(), 0);
		boolean rare = isRare(c.name());

		d.catches += n;
		d.total.merge(c.name(), n, Integer::sum);
		for (String r : FishingModule.RARES.get()) {
			if (r.equalsIgnoreCase(c.name())) d.since.put(c.name(), 0);
			else d.since.merge(r, n, Integer::sum);
		}
		store.markDirty();
		SESSION.merge(c.name(), n, Integer::sum);
		sessionCatches += n;
		RATE.add(n);
		FishingProfit.onCatch(c.name(), n);

		if (rare && FishingModule.RARE_ALERT.get()) {
			Notify.title(c.name(), "Rare catch! " + gap + " catches since last", FishingModule.ALERT_SOUND.get());
			Notify.chat("Caught " + c.name() + " after " + gap + " catches (" + d.total.get(c.name()) + " total).");
		}
	}

	private static List<Component> lines() {
		if (sessionCatches == 0) return List.of();
		Theme t = Theme.current;
		Data d = store.get();
		List<Component> out = new ArrayList<>();
		String rate = RATE.total() >= 2 ? String.format(Locale.ROOT, " (%.0f/h)", RATE.perHour()) : "";
		out.add(Component.literal("Catches: " + sessionCatches + rate).withColor(t.text()));
		SESSION.entrySet().stream()
			.sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
			.limit(3)
			.forEach(e -> out.add(Component.literal(e.getKey() + " ").withColor(t.textMuted())
				.append(Component.literal("x" + e.getValue()).withColor(t.text()))));
		d.since.entrySet().stream()
			.filter(e -> d.total.containsKey(e.getKey()) && isRare(e.getKey()))
			.sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
			.limit(3)
			.forEach(e -> out.add(Component.literal("Since " + e.getKey() + ": ").withColor(t.textMuted())
				.append(Component.literal(String.valueOf(e.getValue())).withColor(t.accent()))));
		return out;
	}
}
