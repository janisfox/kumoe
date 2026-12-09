package dev.janisfox.resources;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

/** Catches broken resource files before the game does: mixin configs, lang files, the mod manifest. */
class ResourceFilesTest {
	private static JsonObject read(String path) throws IOException {
		try (InputStream in = ResourceFilesTest.class.getClassLoader().getResourceAsStream(path)) {
			assertNotNull(in, "missing resource " + path);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
	}

	private static boolean classExists(String name) {
		return ResourceFilesTest.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null;
	}

	@Test
	void everyMixinConfigAndClassExists() throws IOException {
		JsonObject mod = read("fabric.mod.json");
		List<String> missing = new ArrayList<>();
		int count = 0;
		for (JsonElement config : mod.getAsJsonArray("mixins")) {
			String file = config.isJsonObject() ? config.getAsJsonObject().get("config").getAsString() : config.getAsString();
			JsonObject mixins = read(file);
			String pkg = mixins.get("package").getAsString();
			for (String side : new String[] {"mixins", "client", "server"}) {
				if (!mixins.has(side)) continue;
				for (JsonElement m : mixins.getAsJsonArray(side)) {
					count++;
					String cls = pkg + "." + m.getAsString();
					if (!classExists(cls)) missing.add(file + ": " + cls);
				}
			}
		}
		assertTrue(count > 0, "no mixins found");
		assertEquals(List.of(), missing, "mixins listed but not compiled");
	}

	@Test
	void clientEntrypointExists() throws IOException {
		JsonObject mod = read("fabric.mod.json");
		for (JsonElement e : mod.getAsJsonObject("entrypoints").getAsJsonArray("client")) {
			assertTrue(classExists(e.getAsString()), "missing entrypoint " + e.getAsString());
		}
	}

	@Test
	void translationsOnlyUseKnownKeys() throws IOException {
		JsonObject en = read("assets/kumoe/lang/en_us.json");
		JsonObject de = read("assets/kumoe/lang/de_de.json");
		assertFalse(en.isEmpty());
		Set<String> unknown = new TreeSet<>(de.keySet());
		unknown.removeAll(en.keySet());
		assertEquals(Set.of(), unknown, "de_de.json has keys that en_us.json does not");
		for (var e : en.entrySet()) {
			assertTrue(e.getValue().isJsonPrimitive() && !e.getValue().getAsString().isBlank(), "empty translation " + e.getKey());
		}
	}
}
