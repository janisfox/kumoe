package dev.janisfox.util;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import dev.janisfox.Kumoe;

/**
 * Crash-safe writes for files the player would hate to lose (config, HUD layout, tracked data).
 *
 * <p>{@link #write} goes through a temp file and a rename, so a crash or power cut mid-save leaves either the old or
 * the new file, never a truncated one. {@link #keepBroken} moves a file that failed to load aside, so the next save
 * doesn't silently replace it with defaults and the player (or a bug report) can still recover it.
 */
public final class SafeFiles {
	private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
	/** Files moved aside by {@link #keepBroken} that the player hasn't been told about yet. */
	private static final List<Kept> UNREPORTED = new CopyOnWriteArrayList<>();

	/** A file that could not be read ({@code name}) and the name it was moved to. */
	public record Kept(String name, String keptAs) {}

	@FunctionalInterface
	public interface WriterAction {
		void write(Writer w) throws IOException;
	}

	private SafeFiles() {}

	/** Writes {@code file} atomically: to {@code <name>.tmp} first, then renamed over the old file. */
	public static void write(Path file, WriterAction action) throws IOException {
		Files.createDirectories(file.getParent());
		Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
		try (Writer w = Files.newBufferedWriter(tmp)) {
			action.write(w);
		}
		try {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	/**
	 * Renames a file that could not be read to {@code <name>.broken-<time>} and returns the new path (null if that
	 * failed too). Call it from the load error path, before anything saves over the file.
	 */
	public static Path keepBroken(Path file) {
		try {
			if (!Files.exists(file)) return null;
			Path target = file.resolveSibling(file.getFileName() + ".broken-" + LocalDateTime.now().format(STAMP));
			Files.move(file, target, StandardCopyOption.REPLACE_EXISTING);
			Kumoe.LOGGER.warn("Kept the unreadable {} as {}", file.getFileName(), target.getFileName());
			UNREPORTED.add(new Kept(file.getFileName().toString(), target.getFileName().toString()));
			return target;
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.error("Could not move the unreadable {} aside", file, e);
			return null;
		}
	}

	/** Returns and forgets the files moved aside since the last call. */
	public static List<Kept> drainUnreported() {
		if (UNREPORTED.isEmpty()) return List.of();
		List<Kept> out = List.copyOf(UNREPORTED);
		UNREPORTED.removeAll(out);
		return out;
	}
}
