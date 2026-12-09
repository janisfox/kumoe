package dev.janisfox.ui.hud;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import dev.janisfox.skyblock.Island;
import dev.janisfox.ui.Theme;
import dev.janisfox.util.Safe;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Registry for {@link HudWidget}s. Call {@link #init()} once from the client initializer, then {@link #register}
 * widgets. The player's changes are persisted to {@code config/kumoe/hud.json}; only widgets that differ from their
 * defaults are written, so improvements to the {@link HudDefaults default layout} reach everyone who didn't move them.
 *
 * <p>File format (version 2): one object per widget id ({@code anchor}, {@code order}, {@code x}, {@code y},
 * {@code scale}, {@code enabled}, {@code islands}) plus {@code _meta} ({@code version}, {@code seen}: ids of widgets
 * that have been on screen at least once, which the editor shows first). Version 1 files (no {@code _meta}) stored
 * every widget's free position; widgets still at their old default position are moved into the new lists.
 */
public final class HudManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int VERSION = 2;
	private static final String META = "_meta";
	private static final Map<String, HudWidget> WIDGETS = new LinkedHashMap<>();
	private static final Set<String> SEEN = new LinkedHashSet<>();
	private static JsonObject saved = new JsonObject();
	private static int savedVersion = VERSION;
	private static boolean initialized, dirty;
	private static final List<HudWidget> FRAME = new ArrayList<>();

	public static final BoolSetting EQUAL_WIDTHS = Settings.register(new BoolSetting("hud.equal_widths", Category.HUD,
		"Equal widths in lists", true)
		.description("Widgets stacked in the same HUD list share one width, so their edges line up."));

	private HudManager() {}

	public static void init() {
		if (initialized) return;
		initialized = true;
		load();
		// Before chat: chat and the tab list each start a new GUI stratum, so both draw above the widgets (like the
		// vanilla sidebar) instead of the widgets covering an open chat or the held tab list. Not addLast: that
		// attaches to the subtitles layer, which vanilla defers while an in-game screen is open and draws from
		// Screen#extractBackground, i.e. above the inventory dim instead of under it.
		HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, Kumoe.id("hud_widgets"), (g, deltaTracker) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.gui.screen() instanceof HudEditorScreen) return; // the editor draws them itself
			float delta = deltaTracker.getGameTimeDeltaPartialTick(false);
			FRAME.clear();
			// A widget that throws (an unexpected scoreboard or tab line, ...) is skipped this frame instead of
			// crashing the game; Safe logs it once.
			for (HudWidget w : WIDGETS.values()) {
				Safe.run("HUD widget " + w.getId(), () -> {
					if (!w.shouldShow()) return;
					w.layout();
					FRAME.add(w);
				});
			}
			Theme prev = Theme.beginHud();
			try {
				if (!Safe.run("HUD layout", () -> HudLayout.arrange(FRAME, g.guiWidth(), g.guiHeight(), EQUAL_WIDTHS.get()))) return;
				long now = System.currentTimeMillis();
				for (HudWidget w : FRAME) {
					boolean ok = Safe.run("HUD widget " + w.getId(),
						() -> w.render(g, g.guiWidth(), g.guiHeight(), Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, delta));
					if (ok && w.scaledHeight() > 0) {
						w.lastShown = now;
						if (SEEN.add(w.getId())) dirty = true;
					}
				}
			} finally {
				Theme.endHud(prev);
			}
		});
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			if (dirty) save();
		});
	}

	/**
	 * Distance from the bottom edge to where the bottom list starts, or -1 for the default (room for the vanilla
	 * hotbar, health rows and action bar). Used by the custom status HUD, which hides the vanilla rows.
	 */
	public static void setBottomReserve(java.util.function.IntSupplier reserve) {
		HudLayout.bottomOverride = reserve;
	}

	public static HudWidget register(HudWidget widget) {
		if (WIDGETS.putIfAbsent(widget.getId(), widget) != null) {
			throw new IllegalArgumentException("Duplicate HUD widget id: " + widget.getId());
		}
		HudDefaults.apply(widget);
		apply(widget);
		return widget;
	}

	public static Collection<HudWidget> widgets() {
		return Collections.unmodifiableCollection(WIDGETS.values());
	}

	public static HudWidget get(String id) {
		return WIDGETS.get(id);
	}

	/** True if the widget has been on screen at least once (for this install). */
	public static boolean seen(HudWidget w) {
		return SEEN.contains(w.getId());
	}

	/** Order that puts a widget at the end of the list. */
	static int nextOrder(HudAnchor anchor) {
		int max = 0;
		for (HudWidget w : WIDGETS.values()) if (w.anchor == anchor) max = Math.max(max, w.order);
		return max + 10;
	}

	/** Resets every widget to the default layout (positions, scale, visibility and islands). */
	public static void resetAll() {
		for (HudWidget w : WIDGETS.values()) w.reset();
		save();
	}

	/** How much the setup puts on screen. */
	public enum Density {
		CLEAN("Clean", "Only the widgets of what you play."),
		BALANCED("Balanced", "Plus pet, skill XP, purse and other everyday info."),
		DETAILED("Detailed", "Plus calendar, networth, effects and other extras.");

		public final String label;
		public final String blurb;

		Density(String label, String blurb) {
			this.label = label;
			this.blurb = blurb;
		}
	}

	/** Groups shown at every density as long as their features are on (scoreboard, status bars, custom text). */
	private static final Set<String> ALWAYS = Set.of("scoreboard.custom", "hud.statusbars", "hud.statusbars.action", "hud.custom_text");
	/** Groups that aren't an activity: shown from {@link Density#BALANCED} up. */
	private static final Set<String> EVERYDAY = Set.of("general", "events", "misc");

	/**
	 * Applies the setup's choices: resets the layout, shows the widgets of the activity groups in {@code groups} and,
	 * depending on {@code density}, the everyday and extra widgets. Everything else is hidden (and can be turned on in
	 * the HUD editor later).
	 */
	public static void applyPreset(Set<String> groups, Density density) {
		for (HudWidget w : WIDGETS.values()) {
			w.reset();
			if (!w.anchor.isList() || ALWAYS.contains(w.getId())) continue;
			boolean everyday = EVERYDAY.contains(w.group);
			boolean wanted = groups.contains(w.group) || (everyday && density != Density.CLEAN);
			if (!wanted) w.enabled = false;
			else if (density == Density.DETAILED) w.enabled = true;
		}
		save();
	}

	// ---------------------------------------------------------------- persistence

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("hud.json");
	}

	private static void load() {
		Path file = file();
		if (!Files.exists(file)) return;
		try (Reader r = Files.newBufferedReader(file)) {
			JsonObject obj = GSON.fromJson(r, JsonObject.class);
			if (obj != null) saved = obj;
		} catch (Exception e) {
			Kumoe.LOGGER.error("Failed to load HUD layout from {}", file, e);
		}
		JsonObject meta = saved.has(META) && saved.get(META).isJsonObject() ? saved.getAsJsonObject(META) : null;
		savedVersion = meta == null ? 1 : meta.has("version") ? meta.get("version").getAsInt() : 1;
		if (meta != null && meta.get("seen") instanceof JsonArray arr) {
			for (JsonElement e : arr) SEEN.add(e.getAsString());
		}
	}

	private static void apply(HudWidget w) {
		if (!saved.has(w.getId()) || !saved.get(w.getId()).isJsonObject()) return;
		JsonObject o = saved.getAsJsonObject(w.getId());
		try {
			if (savedVersion < 2) {
				applyV1(w, o);
				return;
			}
			if (o.has("anchor")) w.anchor = HudAnchor.valueOf(o.get("anchor").getAsString());
			if (o.has("order")) w.order = o.get("order").getAsInt();
			if (o.has("x")) w.posX = Math.clamp(o.get("x").getAsFloat(), 0f, 1f);
			if (o.has("y")) w.posY = Math.clamp(o.get("y").getAsFloat(), 0f, 1f);
			if (o.has("scale")) w.scale = Math.clamp(o.get("scale").getAsFloat(), HudEditorScreen.MIN_SCALE, HudEditorScreen.MAX_SCALE);
			if (o.has("enabled")) w.enabled = o.get("enabled").getAsBoolean();
			if (o.has("islands")) w.islands = readIslands(o.get("islands"));
		} catch (RuntimeException e) {
			Kumoe.LOGGER.warn("Ignoring malformed HUD settings for {}", w.getId(), e);
		}
	}

	/** Version 1 stored every widget; only positions the player actually changed are kept (as free widgets). */
	private static void applyV1(HudWidget w, JsonObject o) {
		float x = o.has("x") ? o.get("x").getAsFloat() : w.defaultX, y = o.has("y") ? o.get("y").getAsFloat() : w.defaultY;
		boolean moved = Math.abs(x - w.defaultX) > 0.003f || Math.abs(y - w.defaultY) > 0.003f;
		if (moved) {
			w.anchor = HudAnchor.FREE;
			w.posX = Math.clamp(x, 0f, 1f);
			w.posY = Math.clamp(y, 0f, 1f);
		}
		if (o.has("scale")) w.scale = Math.clamp(o.get("scale").getAsFloat(), HudEditorScreen.MIN_SCALE, HudEditorScreen.MAX_SCALE);
		if (o.has("enabled") && !o.get("enabled").getAsBoolean()) w.enabled = false;
		dirty = true;
	}

	private static Set<Island> readIslands(JsonElement e) {
		if (!(e instanceof JsonArray arr) || arr.isEmpty()) return null;
		Set<Island> out = EnumSet.noneOf(Island.class);
		for (JsonElement el : arr) {
			try {
				out.add(Island.valueOf(el.getAsString()));
			} catch (IllegalArgumentException ignored) {
				// island removed from the enum
			}
		}
		return out.isEmpty() ? null : out;
	}

	private static boolean isDefault(HudWidget w) {
		return w.anchor == w.defaultAnchor && w.order == w.defaultOrder && w.scale == 1f && w.enabled == w.defaultEnabled
			&& Objects.equals(w.islands, w.defaultIslands)
			&& (w.anchor.isList() || (w.posX == w.defaultX && w.posY == w.defaultY));
	}

	public static void save() {
		dirty = false;
		for (HudWidget w : WIDGETS.values()) {
			if (isDefault(w)) {
				saved.remove(w.getId());
				continue;
			}
			JsonObject o = new JsonObject();
			o.addProperty("anchor", w.anchor.name());
			o.addProperty("order", w.order);
			o.addProperty("x", w.posX);
			o.addProperty("y", w.posY);
			o.addProperty("scale", w.scale);
			o.addProperty("enabled", w.enabled);
			if (w.islands != null) {
				JsonArray arr = new JsonArray();
				for (Island i : w.islands) arr.add(i.name());
				o.add("islands", arr);
			}
			saved.add(w.getId(), o); // entries of unregistered widgets are kept
		}
		if (savedVersion < 2) {
			// v1 entries of widgets that aren't registered in this build can't be migrated; drop them
			for (String k : new ArrayList<>(saved.keySet())) if (!WIDGETS.containsKey(k) && !k.equals(META)) saved.remove(k);
			savedVersion = VERSION;
		}
		JsonObject meta = new JsonObject();
		meta.addProperty("version", VERSION);
		JsonArray seen = new JsonArray();
		for (String s : SEEN) seen.add(s);
		meta.add("seen", seen);
		saved.add(META, meta);
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			try (Writer wr = Files.newBufferedWriter(file)) {
				GSON.toJson(saved, wr);
			}
		} catch (IOException e) {
			Kumoe.LOGGER.error("Failed to save HUD layout to {}", file, e);
		}
	}
}
