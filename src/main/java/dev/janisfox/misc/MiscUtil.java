package dev.janisfox.misc;

import java.util.ArrayList;
import java.util.List;

import dev.janisfox.util.TextUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Small helpers shared by the misc features. */
final class MiscUtil {
	private MiscUtil() {}

	/** The open container screen, or null. */
	static AbstractContainerScreen<?> container() {
		return Minecraft.getInstance().gui.screen() instanceof AbstractContainerScreen<?> c ? c : null;
	}

	static String title(AbstractContainerScreen<?> screen) {
		return TextUtil.strip(screen.getTitle().getString()).trim();
	}

	static String name(ItemStack stack) {
		return TextUtil.strip(stack.getHoverName().getString()).trim();
	}

	/** Registry path, e.g. {@code red_stained_glass_pane}. */
	static String path(ItemStack stack) {
		return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
	}

	static boolean isPane(ItemStack stack) {
		return path(stack).endsWith("glass_pane");
	}

	static List<String> lore(ItemStack stack) {
		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore == null) return List.of();
		List<String> out = new ArrayList<>(lore.lines().size());
		for (var line : lore.lines()) out.add(TextUtil.strip(line.getString()));
		return out;
	}
}
