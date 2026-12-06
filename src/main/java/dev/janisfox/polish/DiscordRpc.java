package dev.janisfox.polish;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.google.gson.JsonObject;

import dev.janisfox.Kumoe;
import dev.janisfox.skyblock.SkyBlock;
import net.minecraft.client.Minecraft;

/**
 * Discord Rich Presence over Discord's local IPC, written by hand (no library). The client talks to the Discord
 * desktop app through a Unix domain socket ({@code discord-ipc-0..9} in the runtime / temp dir) or, on Windows, the
 * named pipe {@code \\.\pipe\discord-ipc-N}. Frames are {@code int32 opcode, int32 length (both little endian),
 * UTF-8 JSON}; opcode 0 is the handshake, opcode 1 a command.
 *
 * <p>All I/O runs on one daemon thread. Connection failures are silent and retried every 30 s.
 */
final class DiscordRpc {
	private static final int OP_HANDSHAKE = 0;
	private static final int OP_FRAME = 1;
	private static final long RETRY_MS = 30_000;
	private static final long UPDATE_TICKS = 100;

	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Kumoe-DiscordRPC");
		t.setDaemon(true);
		return t;
	});

	private static final long SESSION_START = System.currentTimeMillis() / 1000;

	// Accessed only from the IO thread.
	private static Connection connection;
	private static String connectedId = "";
	private static long nextTry;
	private static String sentDetails;
	private static String sentState;

	// Client thread.
	private static long tickCounter;
	private static boolean wasActive;

	private DiscordRpc() {}

	/** Called every client tick while the module is initialized. */
	static void tick(Minecraft mc) {
		boolean active = PolishModule.DISCORD.isEnabled() && !PolishModule.DISCORD_CLIENT_ID.get().isBlank();
		if (!active) {
			if (wasActive) {
				wasActive = false;
				IO.execute(DiscordRpc::disconnect);
			}
			return;
		}
		if (wasActive && ++tickCounter % UPDATE_TICKS != 0) return;
		wasActive = true;
		String id = PolishModule.DISCORD_CLIENT_ID.get().trim();
		String details;
		String state;
		if (mc.player == null) {
			details = "In the main menu";
			state = "";
		} else if (SkyBlock.inSkyBlock()) {
			details = "Playing Hypixel SkyBlock";
			state = PolishModule.DISCORD_SHOW_LOCATION.get() ? location() : "";
		} else if (SkyBlock.onHypixel()) {
			details = "On Hypixel";
			state = "";
		} else {
			details = "Playing Minecraft";
			state = "";
		}
		IO.execute(() -> update(id, details, state));
	}

	private static String location() {
		String island = SkyBlock.island().displayName;
		if (SkyBlock.island() == dev.janisfox.skyblock.Island.UNKNOWN && !SkyBlock.islandName().isEmpty()) island = SkyBlock.islandName();
		String area = SkyBlock.area();
		return area.isEmpty() || area.equals(island) ? island : island + " - " + area;
	}

	private static void update(String clientId, String details, String state) {
		try {
			if (connection != null && !clientId.equals(connectedId)) disconnect();
			if (connection == null) {
				if (System.currentTimeMillis() < nextTry) return;
				connection = open(clientId);
				if (connection == null) {
					nextTry = System.currentTimeMillis() + RETRY_MS;
					return;
				}
				connectedId = clientId;
				sentDetails = null;
				sentState = null;
			}
			if (details.equals(sentDetails) && state.equals(sentState)) return;
			setActivity(details, state);
			sentDetails = details;
			sentState = state;
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.debug("Discord RPC dropped: {}", e.toString());
			disconnect();
			nextTry = System.currentTimeMillis() + RETRY_MS;
		}
	}

	private static void setActivity(String details, String state) throws IOException {
		JsonObject activity = new JsonObject();
		activity.addProperty("details", details);
		if (!state.isEmpty()) activity.addProperty("state", state);
		JsonObject timestamps = new JsonObject();
		timestamps.addProperty("start", SESSION_START);
		activity.add("timestamps", timestamps);
		JsonObject args = new JsonObject();
		args.addProperty("pid", ProcessHandle.current().pid());
		args.add("activity", activity);
		JsonObject cmd = new JsonObject();
		cmd.addProperty("cmd", "SET_ACTIVITY");
		cmd.add("args", args);
		cmd.addProperty("nonce", UUID.randomUUID().toString());
		connection.write(OP_FRAME, cmd.toString());
		connection.read();
	}

	private static void disconnect() {
		if (connection != null) {
			try {
				// Clearing the activity: SET_ACTIVITY without an activity object.
				JsonObject args = new JsonObject();
				args.addProperty("pid", ProcessHandle.current().pid());
				JsonObject cmd = new JsonObject();
				cmd.addProperty("cmd", "SET_ACTIVITY");
				cmd.add("args", args);
				cmd.addProperty("nonce", UUID.randomUUID().toString());
				connection.write(OP_FRAME, cmd.toString());
			} catch (IOException | RuntimeException ignored) {
				// already gone
			}
			connection.close();
			connection = null;
		}
	}

	// ---------------------------------------------------------------- transport

	/** Tries ipc 0..9 and returns a handshaken connection, or null. */
	private static Connection open(String clientId) {
		for (int i = 0; i < 10; i++) {
			Connection c = null;
			try {
				c = connect(i);
				if (c == null) continue;
				JsonObject hello = new JsonObject();
				hello.addProperty("v", 1);
				hello.addProperty("client_id", clientId);
				c.write(OP_HANDSHAKE, hello.toString());
				c.read();
				return c;
			} catch (IOException | RuntimeException e) {
				if (c != null) c.close();
			}
		}
		return null;
	}

	private static Connection connect(int index) throws IOException {
		String name = "discord-ipc-" + index;
		if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) {
			Path pipe = Path.of("\\\\.\\pipe\\" + name);
			RandomAccessFile file;
			try {
				file = new RandomAccessFile(pipe.toString(), "rw");
			} catch (IOException e) {
				return null;
			}
			return new Connection(new InputStream() {
				@Override
				public int read() throws IOException {
					return file.read();
				}

				@Override
				public int read(byte[] b, int off, int len) throws IOException {
					return file.read(b, off, len);
				}
			}, new OutputStream() {
				@Override
				public void write(int b) throws IOException {
					file.write(b);
				}

				@Override
				public void write(byte[] b, int off, int len) throws IOException {
					file.write(b, off, len);
				}
			}, file);
		}
		for (Path dir : socketDirs()) {
			Path socket = dir.resolve(name);
			if (!Files.exists(socket)) continue;
			SocketChannel ch = null;
			try {
				ch = SocketChannel.open(StandardProtocolFamily.UNIX);
				ch.connect(UnixDomainSocketAddress.of(socket));
				return new Connection(Channels.newInputStream(ch), Channels.newOutputStream(ch), ch);
			} catch (IOException e) {
				if (ch != null) ch.close();
			}
		}
		return null;
	}

	private static java.util.List<Path> socketDirs() {
		java.util.List<Path> dirs = new java.util.ArrayList<>();
		for (String var : new String[] {"XDG_RUNTIME_DIR", "TMPDIR", "TMP", "TEMP"}) {
			String v = System.getenv(var);
			if (v == null || v.isBlank()) continue;
			Path p = Path.of(v);
			dirs.add(p);
			if (var.equals("XDG_RUNTIME_DIR")) {
				dirs.add(p.resolve("app/com.discordapp.Discord"));
				dirs.add(p.resolve("snap.discord"));
			}
		}
		dirs.add(Path.of("/tmp"));
		return dirs;
	}

	private static final class Connection implements Closeable {
		private final DataInputStream in;
		private final OutputStream out;
		private final Closeable handle;

		Connection(InputStream in, OutputStream out, Closeable handle) {
			this.in = new DataInputStream(in);
			this.out = out;
			this.handle = handle;
		}

		void write(int opcode, String json) throws IOException {
			byte[] body = json.getBytes(StandardCharsets.UTF_8);
			ByteBuffer buf = ByteBuffer.allocate(8 + body.length).order(ByteOrder.LITTLE_ENDIAN);
			buf.putInt(opcode).putInt(body.length).put(body);
			out.write(buf.array());
			out.flush();
		}

		/** Reads and returns one frame's JSON text (the reply to the last command). */
		String read() throws IOException {
			byte[] header = new byte[8];
			in.readFully(header);
			ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
			h.getInt(); // opcode
			int length = h.getInt();
			if (length < 0 || length > 1 << 20) throw new IOException("bad frame length " + length);
			byte[] body = new byte[length];
			in.readFully(body);
			return new String(body, StandardCharsets.UTF_8);
		}

		@Override
		public void close() {
			try {
				handle.close();
			} catch (IOException ignored) {
				// nothing to do
			}
		}
	}
}
