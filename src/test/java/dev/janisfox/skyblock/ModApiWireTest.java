package dev.janisfox.skyblock;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Byte layouts follow HypixelDev/ModAPI (ClientboundLocationPacket v1, ClientboundPartyInfoPacket v2). */
class ModApiWireTest {
	@Test
	void readsSkyBlockLocation() {
		byte[] data = new ModApiWire.Writer().bool(true).varInt(1)
			.string("mini123A").optionalString("SKYBLOCK").optionalString(null).optionalString("mining_3").optionalString(null)
			.bytes();
		ModApiWire.Location loc = ModApiWire.readLocation(data);
		assertEquals("mini123A", loc.serverName());
		assertTrue(loc.isSkyBlock());
		assertNull(loc.lobbyName());
		assertEquals("mining_3", loc.mode());
		assertNull(loc.map());
		assertEquals(Island.DWARVEN_MINES, Island.fromMode(loc.mode()));
	}

	@Test
	void readsLobbyLocation() {
		byte[] data = new ModApiWire.Writer().bool(true).varInt(1)
			.string("lobby4").optionalString("BEDWARS").optionalString("bedwarslobby4").optionalString(null).optionalString(null)
			.bytes();
		ModApiWire.Location loc = ModApiWire.readLocation(data);
		assertFalse(loc.isSkyBlock());
		assertEquals("bedwarslobby4", loc.lobbyName());
	}

	@Test
	void unknownVersionIsIgnored() {
		byte[] data = new ModApiWire.Writer().bool(true).varInt(2).string("x").bytes();
		assertNull(ModApiWire.readLocation(data));
	}

	@Test
	void errorResponseThrows() {
		byte[] data = new ModApiWire.Writer().bool(false).varInt(3).bytes();
		ModApiWire.ErrorResponse e = assertThrows(ModApiWire.ErrorResponse.class, () -> ModApiWire.readPartyInfo(data));
		assertEquals(3, e.errorId);
	}

	@Test
	void readsParty() {
		UUID leader = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
		UUID member = UUID.fromString("853c80ef-3c37-49fd-aa49-938b674adae6");
		byte[] data = new ModApiWire.Writer().bool(true).varInt(2).bool(true).varInt(2)
			.longValue(leader.getMostSignificantBits()).longValue(leader.getLeastSignificantBits()).varInt(0)
			.longValue(member.getMostSignificantBits()).longValue(member.getLeastSignificantBits()).varInt(2)
			.bytes();
		ModApiWire.PartyInfo info = ModApiWire.readPartyInfo(data);
		assertTrue(info.inParty());
		assertEquals(List.of(leader, member), List.copyOf(info.members().keySet()));
		assertEquals(ModApiWire.Role.LEADER, info.members().get(leader));
		assertEquals(ModApiWire.Role.MEMBER, info.members().get(member));
	}

	@Test
	void readsNoParty() {
		byte[] data = new ModApiWire.Writer().bool(true).varInt(2).bool(false).bytes();
		assertFalse(ModApiWire.readPartyInfo(data).inParty());
	}

	@Test
	void writesRegisterAndPartyRequest() {
		// version 1, one event, "hyevent:location" (16 bytes), event version 1
		byte[] expected = new byte[3 + 16 + 1];
		expected[0] = 1;
		expected[1] = 1;
		expected[2] = 16;
		System.arraycopy("hyevent:location".getBytes(), 0, expected, 3, 16);
		expected[19] = 1;
		assertArrayEquals(expected, ModApiWire.registerLocation());
		assertArrayEquals(new byte[] {2}, ModApiWire.partyInfoRequest());
	}

	@Test
	void varIntRoundTrip() {
		for (int v : new int[] {0, 1, 127, 128, 300, 2_097_151, Integer.MAX_VALUE, -1}) {
			byte[] b = new ModApiWire.Writer().varInt(v).bytes();
			assertEquals(v, new ModApiWire.Reader(b).varInt());
		}
	}

	@Test
	void everyIslandModeIsUnique() {
		assertEquals(Island.PRIVATE_ISLAND, Island.fromMode("dynamic"));
		assertEquals(Island.UNKNOWN, Island.fromMode("something_new"));
		assertEquals(Island.UNKNOWN, Island.fromMode(null));
	}
}
