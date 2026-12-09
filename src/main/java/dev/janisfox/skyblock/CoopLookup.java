package dev.janisfox.skyblock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.net.Http;
import dev.janisfox.profile.ProfileApi;
import dev.janisfox.profile.ProfileModule;

/**
 * Finds the co-op members of the current profile when a Hypixel API key is set: loads your profiles, picks the one
 * with the current name, reads its member UUIDs and resolves them to names through the Mojang session server. Read
 * only; nothing happens without a key. Results go to {@link ProfileState#setCoopMembers}.
 */
final class CoopLookup {
	private CoopLookup() {}

	static void refresh(String profileName) {
		String key = ProfileModule.API_KEY.get();
		if (key == null || key.isBlank() || profileName.isEmpty()) return;
		ProfileApi.load(null)
			.thenCompose(result -> {
				for (ProfileApi.Entry e : result.profiles()) {
					if (e.name().equalsIgnoreCase(profileName)) return ProfileApi.fetch("skyblock/profile?profile=" + e.id());
				}
				return CompletableFuture.<JsonObject>completedFuture(null);
			})
			.thenCompose(root -> {
				List<CompletableFuture<String>> names = new ArrayList<>();
				if (root == null || !root.has("profile") || !root.get("profile").isJsonObject()) return all(names);
				JsonObject members = root.getAsJsonObject("profile").has("members") && root.getAsJsonObject("profile").get("members").isJsonObject()
					? root.getAsJsonObject("profile").getAsJsonObject("members") : null;
				if (members == null || members.size() < 2) return all(names);
				for (String uuid : members.keySet()) names.add(nameOf(uuid));
				return all(names);
			})
			.thenAccept(list -> {
				if (list.size() > 1 && profileName.equals(ProfileState.name())) ProfileState.setCoopMembers(list);
			})
			.exceptionally(e -> {
				Kumoe.LOGGER.debug("Co-op lookup failed: {}", e.toString());
				return null;
			});
	}

	private static CompletableFuture<List<String>> all(List<CompletableFuture<String>> names) {
		return CompletableFuture.allOf(names.toArray(new CompletableFuture[0])).thenApply(v -> {
			List<String> out = new ArrayList<>();
			for (CompletableFuture<String> f : names) {
				String n = f.join();
				if (n != null) out.add(n);
			}
			return out;
		});
	}

	/** Current name of a player UUID (with or without dashes) from Mojang, null on failure. Cached for 12 hours. */
	static CompletableFuture<String> nameOf(String uuid) {
		return Http.getJson("https://sessionserver.mojang.com/session/minecraft/profile/" + uuid.replace("-", ""), Duration.ofHours(12))
			.handle((json, e) -> {
				if (e != null || json == null || !json.isJsonObject()) return null;
				JsonElement n = ((JsonObject) json).get("name");
				return n != null && n.isJsonPrimitive() ? n.getAsString() : null;
			});
	}
}
