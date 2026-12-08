package dev.janisfox.profile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;

import dev.janisfox.Kumoe;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Decodes Hypixel inventory blobs (base64, gzip, NBT with a list {@code i} of 1.8 item compounds
 * {@code {id: short, Count: byte, Damage: short, tag: {display: {Name, Lore}, ExtraAttributes: {...}, SkullOwner}}})
 * into display {@link ItemStack}s. The {@code ExtraAttributes} compound is stored flat as {@code custom_data}, the layout
 * {@code SkyBlockItem.attributes} reads, so SkyBlockItem and ItemValue work on the result.
 */
public final class ItemDecoder {
	private ItemDecoder() {}

	/** Decodes a base64 blob; empty slots are {@link ItemStack#EMPTY}. Returns an empty list on bad data. */
	public static List<ItemStack> decode(String base64) {
		List<ItemStack> out = new ArrayList<>();
		if (base64 == null || base64.isEmpty()) return out;
		try {
			return read(Base64.getDecoder().decode(base64));
		} catch (IOException | RuntimeException e) {
			Kumoe.LOGGER.warn("Could not decode inventory data: {}", e.toString());
		}
		return out;
	}

	/**
	 * Decodes a raw (gzipped NBT) inventory, as stored in byte array attributes of bags and backpack items. Returns
	 * null, without logging, when the bytes are not an inventory.
	 */
	public static List<ItemStack> decodeRaw(byte[] gzipped) {
		try {
			return read(gzipped);
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static List<ItemStack> read(byte[] raw) throws IOException {
		List<ItemStack> out = new ArrayList<>();
		CompoundTag root = NbtIo.readCompressed(new ByteArrayInputStream(raw), NbtAccounter.unlimitedHeap());
		ListTag list = root.getListOrEmpty("i");
		for (int i = 0; i < list.size(); i++) out.add(convert(list.getCompoundOrEmpty(i)));
		return out;
	}

	private static ItemStack convert(CompoundTag t) {
		if (t.isEmpty()) return ItemStack.EMPTY;
		int id = t.getShortOr("id", (short) 0);
		if (id == 0) return ItemStack.EMPTY;
		int damage = t.getShortOr("Damage", (short) 0);
		int count = Math.max(1, t.getByteOr("Count", (byte) 1));
		ItemStack stack = new ItemStack(LegacyItems.resolve(id, damage), count);

		CompoundTag tag = t.getCompoundOrEmpty("tag");
		CompoundTag display = tag.getCompoundOrEmpty("display");
		String name = display.getStringOr("Name", "");
		if (!name.isEmpty()) stack.set(DataComponents.CUSTOM_NAME, legacy(name));
		ListTag lore = display.getListOrEmpty("Lore");
		if (!lore.isEmpty()) {
			List<Component> lines = new ArrayList<>(lore.size());
			for (int i = 0; i < lore.size(); i++) lines.add(legacy(lore.getStringOr(i, "")));
			stack.set(DataComponents.LORE, new ItemLore(lines));
		}
		if (display.contains("color")) stack.set(DataComponents.DYED_COLOR, new DyedItemColor(display.getIntOr("color", 0)));

		CompoundTag extra = tag.getCompoundOrEmpty("ExtraAttributes");
		if (!extra.isEmpty()) stack.set(DataComponents.CUSTOM_DATA, CustomData.of(extra.copy()));
		if (tag.contains("ench") || !extra.getCompoundOrEmpty("enchantments").isEmpty()) {
			stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		}
		stack.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT
			.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true)
			.withHidden(DataComponents.DYED_COLOR, true));

		CompoundTag skull = tag.getCompoundOrEmpty("SkullOwner");
		String texture = skull.getCompoundOrEmpty("Properties").getListOrEmpty("textures").getCompoundOrEmpty(0).getStringOr("Value", "");
		if (!texture.isEmpty()) applyTexture(stack, texture, skull.getStringOr("Id", ""));
		return stack;
	}

	/** A player head showing the given base64 skin texture (as in a SkullOwner's {@code textures} property). */
	public static ItemStack head(String texture) {
		ItemStack stack = new ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
		if (texture != null && !texture.isEmpty()) applyTexture(stack, texture, "");
		return stack;
	}

	/** Shows the given base64 skin texture on a player head stack. */
	public static void applyTexture(ItemStack stack, String texture, String id) {
		try {
			UUID uuid;
			try {
				uuid = UUID.fromString(id);
			} catch (IllegalArgumentException e) {
				uuid = UUID.nameUUIDFromBytes(texture.getBytes());
			}
			PropertyMap props = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", texture)));
			stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(new GameProfile(uuid, "head", props)));
		} catch (RuntimeException e) {
			// skin not displayable: the plain head is fine
		}
	}

	/** Converts a legacy {@code §}-coded string to a component (non italic by default, unlike vanilla names/lore). */
	public static Component legacy(String s) {
		MutableComponent root = Component.empty().withStyle(Style.EMPTY.withItalic(false));
		Style style = Style.EMPTY;
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '§' && i + 1 < s.length()) {
				if (!cur.isEmpty()) {
					root.append(Component.literal(cur.toString()).setStyle(style));
					cur.setLength(0);
				}
				ChatFormatting f = ChatFormatting.getByCode(s.charAt(++i));
				if (f == null) continue;
				if (f == ChatFormatting.RESET) style = Style.EMPTY;
				else style = style.applyLegacyFormat(f);
			} else {
				cur.append(c);
			}
		}
		if (!cur.isEmpty()) root.append(Component.literal(cur.toString()).setStyle(style));
		return root;
	}
}
