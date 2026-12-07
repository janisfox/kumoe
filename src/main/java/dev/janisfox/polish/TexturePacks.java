package dev.janisfox.polish;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.ui.Notify;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Catalog of popular SkyBlock resource packs that can be downloaded from Modrinth and switched on from inside the mod
 * (setup screen and {@link TexturePackScreen}). Packs that need a helper mod (most need Catharsis) can only be
 * downloaded once that mod is installed. Files are checked against Modrinth's SHA-1 before they are kept.
 */
public final class TexturePacks {
	/** A helper mod a pack needs; satisfied if any of {@code modIds} is loaded. */
	public record Need(String label, String url, String... modIds) {
		public boolean met() {
			for (String id : modIds) {
				if (FabricLoader.getInstance().isModLoaded(id)) return true;
			}
			return false;
		}
	}

	public record Pack(String slug, String name, String blurb, Item icon, List<Need> needs) {
		/** The first need that is not met, or null. */
		public Need missing() {
			for (Need n : needs) {
				if (!n.met()) return n;
			}
			return null;
		}
	}

	/** Latest downloadable file of a pack. {@code forVersion} is null when it targets the running game version. */
	public record Release(String version, String fileName, String url, String sha1, long size, String forVersion) {}

	public enum State { LOADING, FAILED, READY, DOWNLOADING, INSTALLED, ENABLED }

	private static final Need CATHARSIS = new Need("Catharsis", "https://modrinth.com/mod/catharsis", "catharsis");
	private static final Need CATHARSIS_OR_FIRMAMENT = new Need("Catharsis or Firmament",
		"https://modrinth.com/mod/catharsis", "catharsis", "firmament");

	public static final List<Pack> PACKS = List.of(
		new Pack("furfsky-reborn", "FurfSky Reborn", "The most popular SkyBlock pack: textures almost every item.",
			Items.PAINTING, List.of(CATHARSIS)),
		new Pack("hypixel-plus", "Hypixel+", "Vanilla-style textures for all of SkyBlock, Bedwars and more.",
			Items.NETHER_STAR, List.of(CATHARSIS)),
		new Pack("hypixel-skyblock-legacy", "SkyBlock Legacy", "Brings back the classic SkyBlock item textures.",
			Items.CLOCK, List.of(CATHARSIS)),
		new Pack("aetherpack-x32-for-hypixel-skyblock", "AetherPack x32", "32x pack with many custom block textures. Needs more memory.",
			Items.AMETHYST_SHARD, List.of(CATHARSIS)),
		new Pack("sophies-enchants", "Sophie's Enchants", "A unique texture for every enchanted book.",
			Items.ENCHANTED_BOOK, List.of(CATHARSIS_OR_FIRMAMENT)),
		new Pack("skyblock-dark-ui", "SkyBlock Dark UI", "Dark menus and inventories. Works without extra mods.",
			Items.INK_SAC, List.of())
	);

	private static final Map<String, Release> RELEASES = new ConcurrentHashMap<>();
	private static final Map<String, String> ERRORS = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> LOADING = new ConcurrentHashMap<>();
	private static final Map<String, Boolean> DOWNLOADING = new ConcurrentHashMap<>();

	private TexturePacks() {}

	/** Fetches the latest release of every pack (cached for an hour). Safe to call repeatedly. */
	public static void refresh() {
		for (Pack p : PACKS) fetch(p);
	}

	private static void fetch(Pack pack) {
		if (RELEASES.containsKey(pack.slug()) || LOADING.putIfAbsent(pack.slug(), true) != null) return;
		ERRORS.remove(pack.slug());
		Http.getJson("https://api.modrinth.com/v2/project/" + pack.slug() + "/version", Duration.ofHours(1))
			.whenComplete((json, error) -> {
				LOADING.remove(pack.slug());
				if (error != null) {
					ERRORS.put(pack.slug(), "Modrinth is not reachable");
					Kumoe.LOGGER.debug("Texture pack lookup {} failed: {}", pack.slug(), error.toString());
					return;
				}
				try {
					Release r = pick(json);
					if (r == null) ERRORS.put(pack.slug(), "No download found");
					else RELEASES.put(pack.slug(), r);
				} catch (RuntimeException e) {
					ERRORS.put(pack.slug(), "Unexpected answer from Modrinth");
					Kumoe.LOGGER.debug("Texture pack lookup {}: bad response", pack.slug(), e);
				}
			});
	}

	/** Newest version made for the running game version, else the newest version overall. */
	private static Release pick(JsonElement json) {
		String mc = SharedConstants.getCurrentVersion().name();
		JsonObject newest = null, matching = null;
		for (JsonElement e : json.getAsJsonArray()) {
			JsonObject v = e.getAsJsonObject();
			if (newest == null) newest = v;
			for (JsonElement gv : v.getAsJsonArray("game_versions")) {
				if (gv.getAsString().equals(mc)) {
					matching = v;
					break;
				}
			}
			if (matching != null) break;
		}
		JsonObject v = matching != null ? matching : newest;
		if (v == null) return null;
		JsonArray files = v.getAsJsonArray("files");
		JsonObject file = null;
		for (JsonElement f : files) {
			if (f.getAsJsonObject().get("primary").getAsBoolean()) file = f.getAsJsonObject();
		}
		if (file == null && !files.isEmpty()) file = files.get(0).getAsJsonObject();
		if (file == null) return null;

		String url = file.get("url").getAsString();
		String host = URI.create(url).getHost();
		if (host == null || !host.equalsIgnoreCase("cdn.modrinth.com")) return null;
		String name = safeFileName(file.get("filename").getAsString());
		if (name == null) return null;
		String forVersion = null;
		if (matching == null) {
			JsonArray gvs = v.getAsJsonArray("game_versions");
			forVersion = gvs.isEmpty() ? "?" : gvs.get(gvs.size() - 1).getAsString();
		}
		return new Release(v.get("version_number").getAsString(), name, url,
			file.getAsJsonObject("hashes").get("sha1").getAsString().toLowerCase(Locale.ROOT),
			file.get("size").getAsLong(), forVersion);
	}

	/** A plain {@code .zip} file name without path parts, or null. */
	private static String safeFileName(String name) {
		String n = name.replace('\\', '/');
		n = n.substring(n.lastIndexOf('/') + 1).strip();
		if (n.isEmpty() || n.startsWith(".") || !n.toLowerCase(Locale.ROOT).endsWith(".zip")) return null;
		return n;
	}

	public static Release release(Pack pack) {
		return RELEASES.get(pack.slug());
	}

	public static String error(Pack pack) {
		return ERRORS.get(pack.slug());
	}

	public static State state(Pack pack) {
		if (DOWNLOADING.containsKey(pack.slug())) return State.DOWNLOADING;
		Release r = RELEASES.get(pack.slug());
		if (r == null) return ERRORS.containsKey(pack.slug()) ? State.FAILED : State.LOADING;
		if (!Files.isRegularFile(dir().resolve(r.fileName()))) return State.READY;
		return isEnabled(r) ? State.ENABLED : State.INSTALLED;
	}

	private static Path dir() {
		return Minecraft.getInstance().getResourcePackDirectory();
	}

	private static String packId(Release r) {
		return "file/" + r.fileName();
	}

	private static boolean isEnabled(Release r) {
		return Minecraft.getInstance().options.resourcePacks.contains(packId(r));
	}

	/** Downloads the pack (if needed mods are present) and switches it on. */
	public static void install(Pack pack) {
		Release r = RELEASES.get(pack.slug());
		if (r == null || pack.missing() != null || DOWNLOADING.putIfAbsent(pack.slug(), true) != null) return;
		Path target = dir().resolve(r.fileName());
		Http.download(r.url(), target).thenApply(file -> {
			if (!r.sha1().equals(sha1(file))) {
				try {
					Files.deleteIfExists(file);
				} catch (IOException ignored) {}
				throw new IllegalStateException("checksum mismatch");
			}
			return file;
		}).whenCompleteAsync((file, error) -> {
			DOWNLOADING.remove(pack.slug());
			if (error != null) {
				Kumoe.LOGGER.warn("Downloading texture pack {} failed", pack.slug(), error);
				Notify.toast("Download failed", pack.name());
				return;
			}
			Notify.toast("Texture pack installed", pack.name());
			enable(pack);
		}, Http.CLIENT_THREAD);
	}

	/** Switches an installed pack on (top of the list) and reloads resources. */
	public static void enable(Pack pack) {
		Release r = RELEASES.get(pack.slug());
		if (r == null) return;
		Minecraft mc = Minecraft.getInstance();
		PackRepository repo = mc.getResourcePackRepository();
		repo.reload();
		if (repo.addPack(packId(r))) mc.options.updateResourcePacks(repo);
	}

	/** Switches the pack off and reloads resources. The file stays in the resourcepacks folder. */
	public static void disable(Pack pack) {
		Release r = RELEASES.get(pack.slug());
		if (r == null) return;
		Minecraft mc = Minecraft.getInstance();
		PackRepository repo = mc.getResourcePackRepository();
		repo.reload();
		if (repo.removePack(packId(r))) mc.options.updateResourcePacks(repo);
	}

	private static String sha1(Path file) {
		try (InputStream in = Files.newInputStream(file)) {
			MessageDigest md = MessageDigest.getInstance("SHA-1");
			byte[] buf = new byte[65536];
			for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
			return HexFormat.of().formatHex(md.digest());
		} catch (IOException | NoSuchAlgorithmException e) {
			return "";
		}
	}

	/** "2.3 MB" */
	public static String size(long bytes) {
		return bytes >= 1 << 20 ? String.format(Locale.ROOT, "%.1f MB", bytes / 1048576.0) : (bytes >> 10) + " KB";
	}
}
