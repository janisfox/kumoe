package dev.janisfox.sound;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import com.mojang.blaze3d.audio.SoundBuffer;

import dev.janisfox.Kumoe;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.FiniteAudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/**
 * {@code .ogg} files from {@code config/kumoe/sounds/} as playable sounds. Minecraft only loads sounds through its
 * resource manager, so a file gets a made-up sound id ({@code kumoe:custom/<name>}); the core
 * {@code SoundBufferLibraryMixin} hands the file's bytes to the sound engine when it asks for that id. Play them with
 * {@link AlertSounds}.
 */
public final class CustomSounds {
	private static final Map<Identifier, Path> FILES = new ConcurrentHashMap<>();

	private CustomSounds() {}

	public static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve(Kumoe.MOD_ID).resolve("sounds");
	}

	/** Names of the {@code .ogg} files in the sounds folder (created on first use), sorted. */
	public static List<String> list() {
		Path dir = dir();
		try {
			Files.createDirectories(dir);
			try (Stream<Path> files = Files.list(dir)) {
				List<String> out = new ArrayList<>();
				files.map(p -> p.getFileName().toString()).filter(n -> n.toLowerCase(Locale.ROOT).endsWith(".ogg")).forEach(out::add);
				out.sort(String.CASE_INSENSITIVE_ORDER);
				return out;
			}
		} catch (IOException e) {
			return List.of();
		}
	}

	/**
	 * Sound id for the file {@code fileName} of the sounds folder, or null if it is not a plain {@code .ogg} file name
	 * or does not exist.
	 */
	public static Identifier idFor(String fileName) {
		if (fileName.contains("/") || fileName.contains("\\") || !fileName.toLowerCase(Locale.ROOT).endsWith(".ogg")) return null;
		Path file = dir().resolve(fileName).normalize();
		if (!file.startsWith(dir()) || !Files.isRegularFile(file)) return null;
		String base = fileName.substring(0, fileName.length() - 4).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		Identifier id = Kumoe.id("custom/" + base);
		FILES.put(Sound.SOUND_LISTER.idToFile(id), file);
		return id;
	}

	/**
	 * Called by the sound mixin: a future with the decoded file if {@code location} (a {@code sounds/...ogg} path) is
	 * one of ours, else null so the game loads it normally.
	 */
	public static CompletableFuture<SoundBuffer> buffer(Identifier location) {
		Path file = FILES.get(location);
		if (file == null) return null;
		return CompletableFuture.supplyAsync(() -> {
			try (InputStream is = Files.newInputStream(file); FiniteAudioStream as = new JOrbisAudioStream(is)) {
				ByteBuffer data = as.readAll();
				return new SoundBuffer(data, as.getFormat());
			} catch (IOException e) {
				throw new CompletionException(e);
			}
		}, Util.nonCriticalIoPool());
	}
}
