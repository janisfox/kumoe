package dev.janisfox.profile;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** 1.8 item ids (numeric or named, + damage) to modern items. Unknown ids fall back to paper. */
public final class LegacyItems {
	private LegacyItems() {}

	private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
		"light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
	private static final String[] DYES = {"ink_sac", "red_dye", "green_dye", "cocoa_beans", "lapis_lazuli", "purple_dye",
		"cyan_dye", "light_gray_dye", "gray_dye", "pink_dye", "lime_dye", "yellow_dye", "light_blue_dye", "magenta_dye",
		"orange_dye", "bone_meal"};
	private static final String[] WOODS = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};
	private static final String[] SKULLS = {"skeleton_skull", "wither_skeleton_skull", "zombie_head", "player_head", "creeper_head"};

	private static final Map<Integer, String> NAMES = new HashMap<>();

	private static void put(String list) {
		for (String e : list.split(",")) {
			String[] kv = e.trim().split("=");
			NAMES.put(Integer.parseInt(kv[0]), kv[1]);
		}
	}

	static {
		put("1=stone,2=grass_block,3=dirt,4=cobblestone,6=oak_sapling,7=bedrock,12=sand,13=gravel,14=gold_ore,15=iron_ore,"
			+ "16=coal_ore,18=oak_leaves,19=sponge,20=glass,21=lapis_ore,22=lapis_block,23=dispenser,24=sandstone,25=note_block,"
			+ "27=powered_rail,28=detector_rail,29=sticky_piston,32=dead_bush,33=piston,37=dandelion,38=poppy,39=brown_mushroom,"
			+ "40=red_mushroom,41=gold_block,42=iron_block,44=stone_slab,45=bricks,46=tnt,47=bookshelf,48=mossy_cobblestone,"
			+ "49=obsidian,50=torch,52=spawner,53=oak_stairs,54=chest,56=diamond_ore,57=diamond_block,58=crafting_table,"
			+ "61=furnace,65=ladder,66=rail,69=lever,70=stone_pressure_plate,73=redstone_ore,76=redstone_torch,77=stone_button,"
			+ "79=ice,80=snow_block,81=cactus,82=clay,84=jukebox,85=oak_fence,86=pumpkin,87=netherrack,88=soul_sand,89=glowstone,"
			+ "91=jack_o_lantern,96=oak_trapdoor,98=stone_bricks,103=melon,106=vine,107=oak_fence_gate,109=stone_brick_stairs,"
			+ "111=lily_pad,112=nether_bricks,116=enchanting_table,121=end_stone,123=redstone_lamp,126=oak_slab,130=ender_chest,"
			+ "131=tripwire_hook,133=emerald_block,138=beacon,143=oak_button,145=anvil,146=trapped_chest,151=daylight_detector,"
			+ "152=redstone_block,153=nether_quartz_ore,154=hopper,155=quartz_block,157=activator_rail,158=dropper,166=barrier,"
			+ "168=prismarine,169=sea_lantern,170=hay_block,173=coal_block,174=packed_ice,175=sunflower");
		put("256=iron_shovel,257=iron_pickaxe,258=iron_axe,259=flint_and_steel,260=apple,261=bow,262=arrow,263=coal,264=diamond,"
			+ "265=iron_ingot,266=gold_ingot,267=iron_sword,268=wooden_sword,269=wooden_shovel,270=wooden_pickaxe,271=wooden_axe,"
			+ "272=stone_sword,273=stone_shovel,274=stone_pickaxe,275=stone_axe,276=diamond_sword,277=diamond_shovel,"
			+ "278=diamond_pickaxe,279=diamond_axe,280=stick,281=bowl,282=mushroom_stew,283=golden_sword,284=golden_shovel,"
			+ "285=golden_pickaxe,286=golden_axe,287=string,288=feather,289=gunpowder,290=wooden_hoe,291=stone_hoe,292=iron_hoe,"
			+ "293=diamond_hoe,294=golden_hoe,295=wheat_seeds,296=wheat,297=bread,298=leather_helmet,299=leather_chestplate,"
			+ "300=leather_leggings,301=leather_boots,302=chainmail_helmet,303=chainmail_chestplate,304=chainmail_leggings,"
			+ "305=chainmail_boots,306=iron_helmet,307=iron_chestplate,308=iron_leggings,309=iron_boots,310=diamond_helmet,"
			+ "311=diamond_chestplate,312=diamond_leggings,313=diamond_boots,314=golden_helmet,315=golden_chestplate,"
			+ "316=golden_leggings,317=golden_boots,318=flint,319=porkchop,320=cooked_porkchop,321=painting,322=golden_apple,"
			+ "323=oak_sign,324=oak_door,325=bucket,326=water_bucket,327=lava_bucket,328=minecart,329=saddle,330=iron_door,"
			+ "331=redstone,332=snowball,333=oak_boat,334=leather,335=milk_bucket,336=brick,337=clay_ball,338=sugar_cane,339=paper,"
			+ "340=book,341=slime_ball,342=chest_minecart,343=furnace_minecart,344=egg,345=compass,346=fishing_rod,347=clock,"
			+ "348=glowstone_dust,352=bone,353=sugar,354=cake,355=red_bed,356=repeater,357=cookie,358=filled_map,359=shears,"
			+ "360=melon_slice,361=pumpkin_seeds,362=melon_seeds,363=beef,364=cooked_beef,365=chicken,366=cooked_chicken,"
			+ "367=rotten_flesh,368=ender_pearl,369=blaze_rod,370=ghast_tear,371=gold_nugget,372=nether_wart,373=potion,"
			+ "374=glass_bottle,375=spider_eye,376=fermented_spider_eye,377=blaze_powder,378=magma_cream,379=brewing_stand,"
			+ "380=cauldron,381=ender_eye,382=glistering_melon_slice,383=pig_spawn_egg,384=experience_bottle,385=fire_charge,"
			+ "386=writable_book,387=written_book,388=emerald,389=item_frame,390=flower_pot,391=carrot,392=potato,393=baked_potato,"
			+ "394=poisonous_potato,395=map,396=golden_carrot,398=carrot_on_a_stick,399=nether_star,400=pumpkin_pie,"
			+ "401=firework_rocket,402=firework_star,403=enchanted_book,404=comparator,405=nether_brick,406=quartz,"
			+ "407=tnt_minecart,408=hopper_minecart,417=iron_horse_armor,418=golden_horse_armor,419=diamond_horse_armor,"
			+ "420=lead,421=name_tag");
	}

	static Item resolve(int id, int damage) {
		String name = switch (id) {
			case 5 -> WOODS[Math.floorMod(damage, 6)] + "_planks";
			case 17 -> WOODS[Math.floorMod(damage, 4)] + "_log";
			case 162 -> WOODS[4 + Math.floorMod(damage, 2)] + "_log";
			case 35 -> color(damage) + "_wool";
			case 95 -> color(damage) + "_stained_glass";
			case 160 -> color(damage) + "_stained_glass_pane";
			case 159 -> color(damage) + "_terracotta";
			case 171 -> color(damage) + "_carpet";
			case 351 -> DYES[Math.floorMod(damage, 16)];
			case 397 -> SKULLS[Math.floorMod(damage, 5)];
			case 349 -> new String[] {"cod", "salmon", "tropical_fish", "pufferfish"}[Math.floorMod(damage, 4)];
			case 350 -> damage == 1 ? "cooked_salmon" : "cooked_cod";
			case 263 -> damage == 1 ? "charcoal" : "coal";
			default -> NAMES.get(id);
		};
		if (name == null) return Items.PAPER;
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name));
		return item == null || item == Items.AIR ? Items.PAPER : item;
	}

	/**
	 * Modern item for a 1.8 item name as written in the NEU repo ({@code minecraft:skull}, damage 3) or a modern name.
	 * Unknown names fall back to paper.
	 */
	public static Item resolveNamed(String legacy, int damage) {
		if (legacy == null || legacy.isEmpty()) return Items.PAPER;
		String path = legacy.startsWith("minecraft:") ? legacy.substring(10) : legacy;
		String name = switch (path) {
			case "skull" -> SKULLS[Math.floorMod(damage, 5)];
			case "wool" -> color(damage) + "_wool";
			case "stained_glass" -> color(damage) + "_stained_glass";
			case "stained_glass_pane" -> color(damage) + "_stained_glass_pane";
			case "stained_hardened_clay" -> color(damage) + "_terracotta";
			case "carpet" -> color(damage) + "_carpet";
			case "banner" -> COLORS[15 - Math.floorMod(damage, 16)] + "_banner";
			case "dye" -> DYES[Math.floorMod(damage, 16)];
			case "planks" -> WOODS[Math.floorMod(damage, 6)] + "_planks";
			case "log" -> WOODS[Math.floorMod(damage, 4)] + "_log";
			case "log2" -> WOODS[4 + Math.floorMod(damage, 2)] + "_log";
			case "leaves" -> WOODS[Math.floorMod(damage, 4)] + "_leaves";
			case "leaves2" -> WOODS[4 + Math.floorMod(damage, 2)] + "_leaves";
			case "sapling" -> WOODS[Math.floorMod(damage, 6)] + "_sapling";
			case "fish" -> new String[] {"cod", "salmon", "tropical_fish", "pufferfish"}[Math.floorMod(damage, 4)];
			case "cooked_fish" -> damage == 1 ? "cooked_salmon" : "cooked_cod";
			case "coal" -> damage == 1 ? "charcoal" : "coal";
			case "golden_apple" -> damage == 1 ? "enchanted_golden_apple" : "golden_apple";
			case "red_flower" -> new String[] {"poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip",
				"white_tulip", "pink_tulip", "oxeye_daisy"}[Math.floorMod(damage, 9)];
			case "double_plant" -> new String[] {"sunflower", "lilac", "tall_grass", "large_fern", "rose_bush", "peony"}[Math.floorMod(damage, 6)];
			case "stone" -> new String[] {"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite",
				"polished_andesite"}[Math.floorMod(damage, 7)];
			case "sand" -> damage == 1 ? "red_sand" : "sand";
			case "dirt" -> damage == 2 ? "podzol" : damage == 1 ? "coarse_dirt" : "dirt";
			case "sponge" -> damage == 1 ? "wet_sponge" : "sponge";
			case "prismarine" -> new String[] {"prismarine", "prismarine_bricks", "dark_prismarine"}[Math.floorMod(damage, 3)];
			case "quartz_block" -> damage == 1 ? "chiseled_quartz_block" : damage == 2 ? "quartz_pillar" : "quartz_block";
			case "stonebrick" -> new String[] {"stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks", "chiseled_stone_bricks"}[Math.floorMod(damage, 4)];
			case "sandstone" -> new String[] {"sandstone", "chiseled_sandstone", "cut_sandstone"}[Math.floorMod(damage, 3)];
			case "tallgrass" -> damage == 2 ? "fern" : "short_grass";
			case "monster_egg" -> "zombie_spawn_egg";
			case "spawn_egg" -> "zombie_spawn_egg";
			case "filled_map" -> "filled_map";
			case "reeds" -> "sugar_cane";
			case "speckled_melon" -> "glistering_melon_slice";
			case "golden_rail" -> "powered_rail";
			case "netherbrick" -> "nether_brick";
			case "nether_brick" -> "nether_bricks";
			case "sign" -> "oak_sign";
			case "boat" -> "oak_boat";
			case "wooden_door" -> "oak_door";
			case "fence" -> "oak_fence";
			case "fence_gate" -> "oak_fence_gate";
			case "trapdoor" -> "oak_trapdoor";
			case "wooden_button" -> "oak_button";
			case "wooden_pressure_plate" -> "oak_pressure_plate";
			case "wooden_slab" -> WOODS[Math.floorMod(damage, 6)] + "_slab";
			case "stone_slab" -> "stone_slab";
			case "melon_block" -> "melon";
			case "melon" -> "melon_slice";
			case "mob_spawner" -> "spawner";
			case "waterlily" -> "lily_pad";
			case "yellow_flower" -> "dandelion";
			case "hardened_clay" -> "terracotta";
			case "web" -> "cobweb";
			case "snow_layer" -> "snow";
			case "lit_pumpkin" -> "jack_o_lantern";
			case "fireworks" -> "firework_rocket";
			case "firework_charge" -> "firework_star";
			case "ender_portal_frame" -> "end_portal_frame";
			case "end_bricks" -> "end_stone_bricks";
			case "red_mushroom_block" -> "red_mushroom_block";
			case "silver_shulker_box" -> "light_gray_shulker_box";
			case "redstone_lamp", "lit_redstone_lamp" -> "redstone_lamp";
			case "noteblock" -> "note_block";
			case "brick_block" -> "bricks";
			case "deadbush" -> "dead_bush";
			case "slime" -> "slime_block";
			case "grass" -> "grass_block";
			case "chorus_fruit_popped" -> "popped_chorus_fruit";
			case "record_13" -> "music_disc_13";
			case "record_cat" -> "music_disc_cat";
			case "experience_bottle" -> "experience_bottle";
			case "boat_oak" -> "oak_boat";
			case "magma" -> "magma_block";
			case "nether_wart_block" -> "nether_wart_block";
			default -> path;
		};
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name));
		return item == null || item == Items.AIR ? Items.PAPER : item;
	}

	private static String color(int damage) {
		return COLORS[Math.floorMod(damage, 16)];
	}
}
