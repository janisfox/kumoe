package dev.janisfox.skyblock;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Byte format of the Hypixel Mod API packets Kumoe uses (https://github.com/HypixelDev/ModAPI), without Minecraft
 * classes so it can be unit tested.
 *
 * <p>Every clientbound packet starts with a success boolean; on failure an error id (VarInt) follows instead of the
 * packet. Versioned packets then carry their version as a VarInt. Strings are a VarInt byte length plus UTF-8, optional
 * values a boolean plus the value, UUIDs two longs (most significant first).
 */
public final class ModApiWire {
	public static final String HELLO = "hypixel:hello";
	public static final String PARTY_INFO = "hypixel:party_info";
	public static final String REGISTER = "hypixel:register";
	public static final String LOCATION = "hyevent:location";

	public static final int LOCATION_VERSION = 1;
	public static final int PARTY_INFO_VERSION = 2;
	private static final int REGISTER_VERSION = 1;

	/** Where the player is, as {@code hyevent:location} reports it on every server switch. */
	public record Location(String serverName, String serverType, String lobbyName, String mode, String map) {
		public boolean isSkyBlock() {
			return "SKYBLOCK".equals(serverType);
		}
	}

	public enum Role { LEADER, MOD, MEMBER }

	/** {@code members} is empty when not in a party. */
	public record PartyInfo(boolean inParty, Map<UUID, Role> members) {}

	/** Thrown for an error response ({@code success = false}); {@link #errorId} is Hypixel's error reason id. */
	public static final class ErrorResponse extends RuntimeException {
		public final int errorId;

		ErrorResponse(int errorId) {
			super("Hypixel Mod API error " + errorId + " (1 disabled, 2 internal, 3 rate limited, 4 invalid type, 5 no data)");
			this.errorId = errorId;
		}
	}

	private ModApiWire() {}

	/** Reads a {@code hypixel:hello} body; returns the environment id (0 production, 1 beta, 2 test). */
	public static int readHello(byte[] data) {
		Reader r = new Reader(data);
		r.success();
		return r.varInt();
	}

	/** Reads a {@code hyevent:location} body; null for a version Kumoe does not know. */
	public static Location readLocation(byte[] data) {
		Reader r = new Reader(data);
		r.success();
		if (r.varInt() != LOCATION_VERSION) return null;
		String server = r.string();
		String type = r.optionalString();
		String lobby = r.optionalString();
		String mode = r.optionalString();
		String map = r.optionalString();
		return new Location(server, type, lobby, mode, map);
	}

	/** Reads a {@code hypixel:party_info} body; null for a version Kumoe does not know. */
	public static PartyInfo readPartyInfo(byte[] data) {
		Reader r = new Reader(data);
		r.success();
		if (r.varInt() != PARTY_INFO_VERSION) return null;
		if (!r.bool()) return new PartyInfo(false, Map.of());
		int count = r.varInt();
		if (count < 0 || count > 1000) throw new IllegalArgumentException("Bad party size " + count);
		Map<UUID, Role> members = new LinkedHashMap<>();
		for (int i = 0; i < count; i++) {
			UUID id = new UUID(r.longValue(), r.longValue());
			int role = r.varInt();
			members.put(id, role >= 0 && role < Role.values().length ? Role.values()[role] : Role.MEMBER);
		}
		return new PartyInfo(true, members);
	}

	/** Body of {@code hypixel:register} subscribing to {@code hyevent:location}. */
	public static byte[] registerLocation() {
		Writer w = new Writer();
		w.varInt(REGISTER_VERSION);
		w.varInt(1);
		w.string(LOCATION);
		w.varInt(LOCATION_VERSION);
		return w.bytes();
	}

	/** Body of a {@code hypixel:party_info} request. */
	public static byte[] partyInfoRequest() {
		Writer w = new Writer();
		w.varInt(PARTY_INFO_VERSION);
		return w.bytes();
	}

	// ---------------------------------------------------------------- encoding

	static final class Reader {
		private final byte[] data;
		private int pos;

		Reader(byte[] data) {
			this.data = data;
		}

		void success() {
			if (!bool()) throw new ErrorResponse(varInt());
		}

		boolean bool() {
			return u8() != 0;
		}

		int varInt() {
			int value = 0;
			for (int i = 0; i < 5; i++) {
				int b = u8();
				value |= (b & 0x7F) << (7 * i);
				if ((b & 0x80) == 0) return value;
			}
			throw new IllegalArgumentException("VarInt too big");
		}

		long longValue() {
			long v = 0;
			for (int i = 0; i < 8; i++) v = (v << 8) | u8();
			return v;
		}

		String string() {
			int len = varInt();
			if (len < 0 || len > data.length - pos) throw new IllegalArgumentException("Bad string length " + len);
			String s = new String(data, pos, len, StandardCharsets.UTF_8);
			pos += len;
			return s;
		}

		String optionalString() {
			return bool() ? string() : null;
		}

		private int u8() {
			if (pos >= data.length) throw new IllegalArgumentException("Packet ended early");
			return data[pos++] & 0xFF;
		}
	}

	static final class Writer {
		private final ByteArrayOutputStream out = new ByteArrayOutputStream();

		Writer varInt(int value) {
			while ((value & ~0x7F) != 0) {
				out.write((value & 0x7F) | 0x80);
				value >>>= 7;
			}
			out.write(value);
			return this;
		}

		Writer bool(boolean b) {
			out.write(b ? 1 : 0);
			return this;
		}

		Writer string(String s) {
			byte[] b = s.getBytes(StandardCharsets.UTF_8);
			varInt(b.length);
			out.writeBytes(b);
			return this;
		}

		Writer optionalString(String s) {
			bool(s != null);
			if (s != null) string(s);
			return this;
		}

		Writer longValue(long v) {
			for (int i = 7; i >= 0; i--) out.write((int) (v >>> (8 * i)) & 0xFF);
			return this;
		}

		byte[] bytes() {
			return out.toByteArray();
		}
	}
}
