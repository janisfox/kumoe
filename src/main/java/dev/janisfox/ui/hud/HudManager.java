package dev.janisfox.ui.hud;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Registry for {@link HudWidget}s. Call {@link #init()} once from the client initializer, then
 * {@link #register} widgets. Positions are persisted to {@code config/kumoe/hud.json}.
 */
public final class HudManager {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Map<String, HudWidget> WIDGETS = new LinkedHashMap<>();
	private static JsonObject saved = new JsonObject();
	private static boolean initialized;

	private HudManager() {}

	public static void init() {
		if (initialized) return;
		initialized = true;
		load();
		HudElementRegistry.addLast(Kumoe.id("hud_widgets"), (g, deltaTracker) -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.gui.screen() instanceof HudEditorScreen) return; // the editor draws them itself
			float delta = deltaTracker.getGameTimeDeltaPartialTick(false);
			for (HudWidget w : WIDGETS.values()) {
				if (w.shouldShow()) w.render(g, g.guiWidth(), g.guiHeight(), Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, delta);
			}
		});
	}

	public static HudWidget register(HudWidget widget) {
		if (WIDGETS.putIfAbsent(widget.getId(), widget) != null) {
			throw new IllegalArgumentException("Duplicate HUD widget id: " + widget.getId());
		}
		apply(widget);
		return widget;
	}

	public static Collection<HudWidget> widgets() {
		return Collections.unmodifiableCollection(WIDGETS.values());
	}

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
	}

	private static void apply(HudWidget w) {
		if (!saved.has(w.getId()) || !saved.get(w.getId()).isJsonObject()) return;
		JsonObject o = saved.getAsJsonObject(w.getId());
		try {
			if (o.has("x")) w.posX = Math.clamp(o.get("x").getAsFloat(), 0f, 1f);
			if (o.has("y")) w.posY = Math.clamp(o.get("y").getAsFloat(), 0f, 1f);
			if (o.has("scale")) w.scale = Math.clamp(o.get("scale").getAsFloat(), HudEditorScreen.MIN_SCALE, HudEditorScreen.MAX_SCALE);
			if (o.has("enabled")) w.enabled = o.get("enabled").getAsBoolean();
		} catch (RuntimeException e) {
			Kumoe.LOGGER.warn("Ignoring malformed HUD settings for {}", w.getId(), e);
		}
	}

	public static void save() {
		for (HudWidget w : WIDGETS.values()) {
			JsonObject o = new JsonObject();
			o.addProperty("x", w.posX);
			o.addProperty("y", w.posY);
			o.addProperty("scale", w.scale);
			o.addProperty("enabled", w.enabled);
			saved.add(w.getId(), o); // entries of unregistered widgets are kept
		}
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
