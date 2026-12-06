package dev.janisfox.renderqol;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;

import dev.janisfox.command.KumoeCommands;
import dev.janisfox.ui.Notify;
import dev.janisfox.util.DataStore;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

/**
 * Client-side name, dye color, glint and armor trim for your own SkyBlock items, stored by item UUID. Nothing is sent
 * to the server; the changes are layered over the stack's components when this client reads them.
 */
public final class ItemCustomizer {
	/** One customized item. Null fields are left as the item has them. */
	public static final class Entry {
		String name;
		Integer dye;
		Boolean glint;
		String trimPattern, trimMaterial;
		private transient DataComponentMap overrides;
		private transient DataComponentMap lastBase, lastResult;

		boolean isEmpty() {
			return name == null && dye == null && glint == null && trimPattern == null;
		}
	}

	public static final class Store {
		public Map<String, Entry> items = new HashMap<>();
	}

	private static final DataStore<Store> STORE = DataStore.of("item_customization", Store.class, Store::new);
	private static volatile boolean active;

	private ItemCustomizer() {}

	static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(mc -> refresh());
		KumoeCommands.sub(() -> ClientCommands.literal("customize")
			.then(ClientCommands.literal("name").then(ClientCommands.argument("text", StringArgumentType.greedyString())
				.executes(ctx -> edit(e -> e.name = StringArgumentType.getString(ctx, "text").replace('&', '§')))))
			.then(ClientCommands.literal("dye").then(ClientCommands.argument("hex", StringArgumentType.word())
				.executes(ctx -> dye(StringArgumentType.getString(ctx, "hex")))))
			.then(ClientCommands.literal("glint").then(ClientCommands.argument("on", BoolArgumentType.bool())
				.executes(ctx -> {
					boolean on = BoolArgumentType.getBool(ctx, "on");
					return edit(e -> e.glint = on);
				})))
			.then(ClientCommands.literal("trim")
				.then(ClientCommands.argument("pattern", StringArgumentType.word())
					.then(ClientCommands.argument("material", StringArgumentType.word()).executes(ctx -> {
						String pattern = StringArgumentType.getString(ctx, "pattern").toLowerCase(Locale.ROOT);
						String material = StringArgumentType.getString(ctx, "material").toLowerCase(Locale.ROOT);
						if (trim(pattern, material) == null) {
							Notify.chat("Unknown trim pattern or material.");
							return 0;
						}
						return edit(e -> {
							e.trimPattern = pattern;
							e.trimMaterial = material;
						});
					}))))
			.then(ClientCommands.literal("clear").executes(ctx -> {
				String uuid = heldUuid();
				if (uuid.isEmpty()) return noItem();
				STORE.edit(s -> s.items.remove(uuid));
				refresh();
				Notify.chat("Customization removed from the held item.");
				return Command.SINGLE_SUCCESS;
			})));
	}

	private static void refresh() {
		active = RenderModule.ITEM_CUSTOM.isEnabled() && !STORE.get().items.isEmpty();
	}

	/** True if any customization may apply; the cheap check the mixin does first. */
	public static boolean active() {
		return active;
	}

	/** Returns {@code base} with the customization of its item layered over it, or {@code base} itself. */
	public static DataComponentMap apply(DataComponentMap base) {
		CustomData data = base.get(DataComponents.CUSTOM_DATA);
		if (data == null) return base;
		String uuid = ((ItemUuid) (Object) data).kumoe$uuid();
		if (uuid.isEmpty()) return base;
		Entry e = STORE.get().items.get(uuid);
		if (e == null) return base;
		if (e.lastBase == base) return e.lastResult;
		DataComponentMap overrides = overrides(e);
		DataComponentMap result = DataComponentMap.composite(base, overrides);
		e.lastBase = base;
		e.lastResult = result;
		return result;
	}

	private static DataComponentMap overrides(Entry e) {
		if (e.overrides != null) return e.overrides;
		DataComponentMap.Builder b = DataComponentMap.builder();
		if (e.name != null) b.set(DataComponents.CUSTOM_NAME, Component.literal(e.name));
		if (e.dye != null) b.set(DataComponents.DYED_COLOR, new DyedItemColor(e.dye));
		if (e.glint != null) b.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, e.glint);
		boolean complete = true;
		if (e.trimPattern != null) {
			ArmorTrim trim = trim(e.trimPattern, e.trimMaterial);
			if (trim != null) b.set(DataComponents.TRIM, trim);
			else complete = false; // registries not available yet, try again next time
		}
		DataComponentMap built = b.build();
		if (complete) e.overrides = built;
		return built;
	}

	private static ArmorTrim trim(String pattern, String material) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return null;
		var access = mc.level.registryAccess();
		Optional<Holder.Reference<TrimPattern>> p = access.lookupOrThrow(Registries.TRIM_PATTERN)
			.get(ResourceKey.create(Registries.TRIM_PATTERN, Identifier.withDefaultNamespace(pattern)));
		Optional<Holder.Reference<TrimMaterial>> m = access.lookupOrThrow(Registries.TRIM_MATERIAL)
			.get(ResourceKey.create(Registries.TRIM_MATERIAL, Identifier.withDefaultNamespace(material)));
		return p.isPresent() && m.isPresent() ? new ArmorTrim(m.get(), p.get()) : null;
	}

	private static String heldUuid() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return "";
		ItemStack held = mc.player.getMainHandItem();
		if (held.isEmpty()) return "";
		CustomData data = held.getComponents().get(DataComponents.CUSTOM_DATA);
		return data == null ? "" : ((ItemUuid) (Object) data).kumoe$uuid();
	}

	private static int noItem() {
		Notify.chat("Hold one of your SkyBlock items first.");
		return 0;
	}

	private static int edit(java.util.function.Consumer<Entry> change) {
		String uuid = heldUuid();
		if (uuid.isEmpty()) return noItem();
		STORE.edit(s -> {
			Entry e = s.items.computeIfAbsent(uuid, k -> new Entry());
			change.accept(e);
			e.overrides = null;
			e.lastBase = null;
			e.lastResult = null;
			if (e.isEmpty()) s.items.remove(uuid);
		});
		refresh();
		Notify.chat("Held item customized (only you see it).");
		return Command.SINGLE_SUCCESS;
	}

	private static int dye(String hex) {
		try {
			int rgb = Integer.parseInt(hex.startsWith("#") ? hex.substring(1) : hex, 16) & 0xFFFFFF;
			return edit(e -> e.dye = rgb);
		} catch (NumberFormatException ex) {
			Notify.chat("Use a hex color like ff8800.");
			return 0;
		}
	}
}
