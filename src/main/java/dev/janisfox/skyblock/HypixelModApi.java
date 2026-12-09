package dev.janisfox.skyblock;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import dev.janisfox.Kumoe;
import dev.janisfox.config.BoolSetting;
import dev.janisfox.config.Settings;
import dev.janisfox.feature.Category;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Hypixel's official Mod API (https://github.com/HypixelDev/ModAPI): the server tells the client where it is
 * ({@code hyevent:location}, sent on every server switch) and who is in the party ({@code hypixel:party_info}, on
 * request). Both are more reliable than reading the scoreboard, the tab list or {@code /p list} output, which
 * {@link SkyBlock} and {@link Party} keep as the fallback.
 *
 * <p>If the official {@code hypixel-mod-api} mod is installed, Kumoe uses it (through reflection, so it is not a
 * dependency): two mods registering the same channels would clash. Otherwise Kumoe speaks the protocol itself, see
 * {@link ModApiWire}. Everything below is called on the client thread.
 */
public final class HypixelModApi {
	public static final BoolSetting ENABLED = Settings.register(
		new BoolSetting("general.hypixel_mod_api", Category.GENERAL, "Use Hypixel's Mod API", true)
			.description("Asks Hypixel which server, island and party you are in through its official mod channel, "
				+ "instead of only reading the scoreboard, tab list and party chat. Turn off if location detection "
				+ "acts up; Kumoe then falls back to the old way."));

	private static final String OFFICIAL_MOD = "hypixel-mod-api";
	private static final long PARTY_REQUEST_GAP_MS = 10_000;

	private static final List<Consumer<ModApiWire.Location>> LOCATION_LISTENERS = new CopyOnWriteArrayList<>();
	private static final List<Consumer<ModApiWire.PartyInfo>> PARTY_LISTENERS = new CopyOnWriteArrayList<>();

	private static boolean connected;
	private static ModApiWire.Location location;
	private static long lastPartyRequest;
	private static Bridge bridge;

	private HypixelModApi() {}

	public static void init() {
		try {
			bridge = FabricLoader.getInstance().isModLoaded(OFFICIAL_MOD) ? new OfficialBridge() : new OwnBridge();
			bridge.init();
			Kumoe.LOGGER.info("Hypixel Mod API: {}", bridge instanceof OfficialBridge ? "using the hypixel-mod-api mod" : "built in");
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			Kumoe.LOGGER.warn("Hypixel Mod API unavailable, using scoreboard and chat only", e);
			bridge = null;
		}
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			connected = false;
			location = null;
			lastPartyRequest = 0;
		});
	}

	// ---------------------------------------------------------------- queries

	/** The last location Hypixel sent since joining, or null (not on Hypixel, API off, or nothing received yet). */
	public static ModApiWire.Location location() {
		return ENABLED.get() ? location : null;
	}

	/** True once Hypixel has greeted the client on this connection (only for the built-in implementation). */
	public static boolean connected() {
		return connected;
	}

	public static void onLocation(Consumer<ModApiWire.Location> listener) {
		LOCATION_LISTENERS.add(listener);
	}

	public static void onPartyInfo(Consumer<ModApiWire.PartyInfo> listener) {
		PARTY_LISTENERS.add(listener);
	}

	/** Asks Hypixel for the party; the answer arrives through {@link #onPartyInfo}. At most once per 10 seconds. */
	public static void requestPartyInfo() {
		if (bridge == null || !ENABLED.get()) return;
		long now = System.currentTimeMillis();
		if (now - lastPartyRequest < PARTY_REQUEST_GAP_MS) return;
		lastPartyRequest = now;
		try {
			bridge.requestParty();
		} catch (ReflectiveOperationException | RuntimeException e) {
			Kumoe.LOGGER.debug("Party info request failed: {}", e.toString());
		}
	}

	// ---------------------------------------------------------------- incoming

	static void handleLocation(ModApiWire.Location loc) {
		if (loc == null) return;
		location = loc;
		if (!ENABLED.get()) return;
		for (Consumer<ModApiWire.Location> l : LOCATION_LISTENERS) {
			try {
				l.accept(loc);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Location listener failed", e);
			}
		}
		requestPartyInfo();
	}

	static void handleParty(ModApiWire.PartyInfo info) {
		if (info == null || !ENABLED.get()) return;
		for (Consumer<ModApiWire.PartyInfo> l : PARTY_LISTENERS) {
			try {
				l.accept(info);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.error("Party info listener failed", e);
			}
		}
	}

	private interface Bridge {
		void init() throws ReflectiveOperationException;

		void requestParty() throws ReflectiveOperationException;
	}

	// ---------------------------------------------------------------- built in

	/** A Hypixel packet body as raw bytes; {@link ModApiWire} reads and writes the content. */
	record RawPayload(Type<RawPayload> type, byte[] data) implements CustomPacketPayload {
	}

	private static final class OwnBridge implements Bridge {
		private static final Map<String, CustomPacketPayload.Type<RawPayload>> TYPES = new LinkedHashMap<>();

		private static CustomPacketPayload.Type<RawPayload> type(String id) {
			return TYPES.computeIfAbsent(id, k -> new CustomPacketPayload.Type<>(Identifier.parse(k)));
		}

		private static StreamCodec<ByteBuf, RawPayload> codec(CustomPacketPayload.Type<RawPayload> type) {
			return CustomPacketPayload.codec((payload, buf) -> buf.writeBytes(payload.data()), buf -> {
				byte[] data = new byte[buf.readableBytes()];
				buf.readBytes(data);
				return new RawPayload(type, data);
			});
		}

		@Override
		public void init() {
			for (String id : List.of(ModApiWire.HELLO, ModApiWire.LOCATION, ModApiWire.PARTY_INFO)) {
				CustomPacketPayload.Type<RawPayload> type = type(id);
				StreamCodec<ByteBuf, RawPayload> codec = codec(type);
				PayloadTypeRegistry.clientboundPlay().register(type, codec);
				PayloadTypeRegistry.clientboundConfiguration().register(type, codec);
				ClientPlayNetworking.registerGlobalReceiver(type, (payload, ctx) -> receive(id, payload.data(), false));
				ClientConfigurationNetworking.registerGlobalReceiver(type, (payload, ctx) -> receive(id, payload.data(), true));
			}
			for (String id : List.of(ModApiWire.REGISTER, ModApiWire.PARTY_INFO)) {
				CustomPacketPayload.Type<RawPayload> type = type(id);
				StreamCodec<ByteBuf, RawPayload> codec = codec(type);
				PayloadTypeRegistry.serverboundPlay().register(type, codec);
				PayloadTypeRegistry.serverboundConfiguration().register(type, codec);
			}
		}

		private static void receive(String id, byte[] data, boolean configuration) {
			try {
				switch (id) {
					case ModApiWire.HELLO -> {
						ModApiWire.readHello(data);
						connected = true;
						if (ENABLED.get()) send(ModApiWire.REGISTER, ModApiWire.registerLocation(), configuration);
					}
					case ModApiWire.LOCATION -> handleLocation(ModApiWire.readLocation(data));
					case ModApiWire.PARTY_INFO -> handleParty(ModApiWire.readPartyInfo(data));
					default -> { }
				}
			} catch (ModApiWire.ErrorResponse e) {
				Kumoe.LOGGER.debug("Hypixel Mod API answered {} with error {}", id, e.errorId);
			} catch (RuntimeException e) {
				Kumoe.LOGGER.warn("Could not read Hypixel Mod API packet {}: {}", id, e.toString());
			}
		}

		private static void send(String id, byte[] data, boolean configuration) {
			RawPayload payload = new RawPayload(type(id), data);
			if (!configuration && Minecraft.getInstance().getConnection() != null) ClientPlayNetworking.send(payload);
			else ClientConfigurationNetworking.send(payload);
		}

		@Override
		public void requestParty() {
			if (!connected || Minecraft.getInstance().getConnection() == null) return;
			send(ModApiWire.PARTY_INFO, ModApiWire.partyInfoRequest(), false);
		}
	}

	// ---------------------------------------------------------------- official mod

	/** Talks to {@code net.hypixel.modapi.HypixelModAPI} by reflection, so Kumoe neither needs nor ships it. */
	private static final class OfficialBridge implements Bridge {
		private Object api;
		private Method sendPacket;
		private Class<?> partyRequest;

		@Override
		public void init() throws ReflectiveOperationException {
			ClassLoader loader = HypixelModApi.class.getClassLoader();
			Class<?> apiClass = Class.forName("net.hypixel.modapi.HypixelModAPI", true, loader);
			api = apiClass.getMethod("getInstance").invoke(null);
			Class<?> handlerType = Class.forName("net.hypixel.modapi.handler.ClientboundPacketHandler", true, loader);
			Class<?> locationPacket = Class.forName("net.hypixel.modapi.packet.impl.clientbound.event.ClientboundLocationPacket", true, loader);
			Class<?> partyPacket = Class.forName("net.hypixel.modapi.packet.impl.clientbound.ClientboundPartyInfoPacket", true, loader);
			partyRequest = Class.forName("net.hypixel.modapi.packet.impl.serverbound.ServerboundPartyInfoPacket", true, loader);
			sendPacket = apiClass.getMethod("sendPacket", Class.forName("net.hypixel.modapi.packet.HypixelPacket", true, loader));
			Method createHandler = apiClass.getMethod("createHandler", Class.class, handlerType);
			apiClass.getMethod("subscribeToEventPacket", Class.class).invoke(api, locationPacket);
			createHandler.invoke(api, locationPacket, handler(handlerType, p -> handleLocation(readLocation(p))));
			createHandler.invoke(api, partyPacket, handler(handlerType, p -> handleParty(readParty(p))));
		}

		private static Object handler(Class<?> type, Consumer<Object> action) {
			return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName()) {
				case "handle" -> {
					try {
						action.accept(args[0]);
					} catch (RuntimeException e) {
						Kumoe.LOGGER.warn("Reading a Hypixel Mod API packet failed: {}", e.toString());
					}
					yield null;
				}
				case "hashCode" -> System.identityHashCode(proxy);
				case "equals" -> proxy == args[0];
				case "toString" -> "Kumoe Hypixel Mod API handler";
				default -> null;
			});
		}

		private static ModApiWire.Location readLocation(Object p) {
			try {
				String server = (String) call(p, "getServerName");
				Object type = ((Optional<?>) call(p, "getServerType")).orElse(null);
				String typeName = type == null ? null : (String) call(type, "name");
				return new ModApiWire.Location(server, typeName, opt(p, "getLobbyName"), opt(p, "getMode"), opt(p, "getMap"));
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}

		private static ModApiWire.PartyInfo readParty(Object p) {
			try {
				if (!(Boolean) call(p, "isInParty")) return new ModApiWire.PartyInfo(false, Map.of());
				Map<UUID, ModApiWire.Role> members = new LinkedHashMap<>();
				for (Map.Entry<?, ?> e : ((Map<?, ?>) call(p, "getMemberMap")).entrySet()) {
					String role = String.valueOf(call(e.getValue(), "getRole"));
					ModApiWire.Role r = switch (role) {
						case "LEADER" -> ModApiWire.Role.LEADER;
						case "MOD" -> ModApiWire.Role.MOD;
						default -> ModApiWire.Role.MEMBER;
					};
					members.put((UUID) e.getKey(), r);
				}
				return new ModApiWire.PartyInfo(true, members);
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}

		private static String opt(Object p, String getter) throws ReflectiveOperationException {
			Object o = ((Optional<?>) call(p, getter)).orElse(null);
			return o == null ? null : o.toString();
		}

		private static Object call(Object target, String method) throws ReflectiveOperationException {
			Method m = target.getClass().getMethod(method);
			m.setAccessible(true);
			return m.invoke(target);
		}

		@Override
		public void requestParty() throws ReflectiveOperationException {
			sendPacket.invoke(api, partyRequest.getConstructor().newInstance());
		}
	}
}
