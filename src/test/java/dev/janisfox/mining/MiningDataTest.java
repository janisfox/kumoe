package dev.janisfox.mining;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class MiningDataTest {
	private static List<MiningData.Block> blocks() throws IOException {
		return MiningData.parseBlocks(JsonParser.parseString(Files.readString(Path.of("data/mining/block_strength.json"), StandardCharsets.UTF_8)));
	}

	@Test
	void fetchurRestartsEveryMonth() throws IOException {
		List<MiningData.FetchurItem> items = MiningData.parseFetchur(JsonParser.parseString(Files.readString(Path.of("data/mining/fetchur.json"), StandardCharsets.UTF_8)));
		assertEquals("20x Yellow Stained Glass", MiningData.fetchurOn(items, LocalDate.of(2026, 12, 1)).label());
		assertEquals("50x Red Wool", MiningData.fetchurOn(items, LocalDate.of(2026, 12, 12)).label());
		assertEquals("20x Yellow Stained Glass", MiningData.fetchurOn(items, LocalDate.of(2026, 12, 13)).label());
		assertEquals("1x Compass", MiningData.fetchurOn(items, LocalDate.of(2026, 12, 26)).label());
		assertEquals("1x Firework Rocket", MiningData.fetchurOn(items, LocalDate.of(2026, 12, 4)).label());
	}

	@Test
	void cyanTerracottaDependsOnTheIsland() throws IOException {
		assertEquals(List.of("Gray Mithril"), names(MiningData.lookup(blocks(), "minecraft:cyan_terracotta", "DWARVEN_MINES")));
		assertEquals(List.of("Hard Stone"), names(MiningData.lookup(blocks(), "minecraft:cyan_terracotta", "CRYSTAL_HOLLOWS")));
		assertEquals(List.of("Sapphire"), names(MiningData.lookup(blocks(), "minecraft:blue_stained_glass", "CRYSTAL_HOLLOWS")));
		assertEquals(List.of("Sapphire", "Aquamarine"), names(MiningData.lookup(blocks(), "minecraft:blue_stained_glass_pane", "DWARVEN_MINES")));
		assertEquals(List.of(), MiningData.lookup(blocks(), "minecraft:dirt", "DWARVEN_MINES"));
	}

	@Test
	void breakTimes() throws IOException {
		MiningData.Block blue = MiningData.lookup(blocks(), "minecraft:light_blue_wool", "DWARVEN_MINES").getFirst();
		assertEquals(1500, blue.strength());
		assertEquals(10_000, blue.softcapSpeed());
		assertEquals(90_000, blue.instantSpeed()); // ore: 60x
		assertEquals(9, blue.ticks(5_000)); // 1500 * 30 / 5000
		assertEquals(4, blue.ticks(20_000)); // softcap
		assertEquals(1, blue.ticks(90_000));
		MiningData.Block hardStone = MiningData.lookup(blocks(), "minecraft:stone", "CRYSTAL_HOLLOWS").getFirst();
		assertEquals(1_500, hardStone.instantSpeed()); // not an ore: 30x
	}

	private static List<String> names(List<MiningData.Block> blocks) {
		return blocks.stream().map(MiningData.Block::name).toList();
	}
}
