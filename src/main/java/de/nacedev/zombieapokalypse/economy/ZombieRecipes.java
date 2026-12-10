package de.nacedev.zombieapokalypse.economy;

import de.nacedev.zombieapokalypse.ai.Skill;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Was Zombies craften koennen (wie die echten Rezepte, nur ohne Crafting-Raster).
 */
public final class ZombieRecipes {
    private ZombieRecipes() {}

    /** Eine Zutat: was passt, wie viele, und welcher Gegenstand fuer die Planung stellvertretend steht. */
    public record Input(Predicate<ItemStack> test, int count, Item rep) {}

    public record Recipe(String id, Item result, int resultCount, List<Input> inputs, boolean table, Skill skill) {
        public boolean canCraft(ZombieInventory inv) {
            for (Input in : inputs) {
                if (inv.count(in.test()) < in.count()) return false;
            }
            return true;
        }

        /** Verbraucht die Zutaten und liefert das Ergebnis (vorher canCraft pruefen!). */
        public ItemStack craft(ZombieInventory inv) {
            for (Input in : inputs) inv.remove(in.test(), in.count());
            return new ItemStack(result, resultCount);
        }
    }

    public static final List<Recipe> ALL = new ArrayList<>();
    private static final Map<Item, Recipe> BY_RESULT = new HashMap<>();

    private static Input planks(int n) {
        return new Input(s -> s.is(ItemTags.PLANKS), n, Items.OAK_PLANKS);
    }

    private static Input sticks(int n) {
        return new Input(s -> s.is(Items.STICK), n, Items.STICK);
    }

    private static Input stone(int n) {
        return new Input(s -> s.is(ItemTags.STONE_TOOL_MATERIALS), n, Items.COBBLESTONE);
    }

    private static Input item(Item item, int n) {
        return new Input(s -> s.is(item), n, item);
    }

    private static void add(String id, Item result, int count, boolean table, Skill skill, Input... inputs) {
        Recipe r = new Recipe(id, result, count, List.of(inputs), table, skill);
        ALL.add(r);
        BY_RESULT.putIfAbsent(result, r);
    }

    static {
        add("planks", Items.OAK_PLANKS, 4, false, Skill.CRAFT, new Input(s -> s.is(ItemTags.LOGS), 1, Items.OAK_LOG));
        add("sticks", Items.STICK, 4, false, Skill.CRAFT, planks(2));
        add("crafting_table", Items.CRAFTING_TABLE, 1, false, Skill.CRAFT, planks(4));
        add("furnace", Items.FURNACE, 1, true, Skill.SMELT, new Input(s -> s.is(ItemTags.STONE_CRAFTING_MATERIALS), 8, Items.COBBLESTONE));

        add("wooden_pickaxe", Items.WOODEN_PICKAXE, 1, true, Skill.CRAFT, planks(3), sticks(2));
        add("wooden_sword", Items.WOODEN_SWORD, 1, true, Skill.CRAFT, planks(2), sticks(1));
        add("stone_pickaxe", Items.STONE_PICKAXE, 1, true, Skill.CRAFT, stone(3), sticks(2));
        add("stone_sword", Items.STONE_SWORD, 1, true, Skill.CRAFT, stone(2), sticks(1));
        add("stone_axe", Items.STONE_AXE, 1, true, Skill.CRAFT, stone(3), sticks(2));
        add("stone_shovel", Items.STONE_SHOVEL, 1, true, Skill.CRAFT, stone(1), sticks(2));

        add("iron_pickaxe", Items.IRON_PICKAXE, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 3), sticks(2));
        add("iron_sword", Items.IRON_SWORD, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 2), sticks(1));
        add("iron_axe", Items.IRON_AXE, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 3), sticks(2));
        add("iron_shovel", Items.IRON_SHOVEL, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 1), sticks(2));
        add("iron_helmet", Items.IRON_HELMET, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 5));
        add("iron_chestplate", Items.IRON_CHESTPLATE, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 8));
        add("iron_leggings", Items.IRON_LEGGINGS, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 7));
        add("iron_boots", Items.IRON_BOOTS, 1, true, Skill.SMELT, item(Items.IRON_INGOT, 4));
        add("shield", Items.SHIELD, 1, true, Skill.SHIELD, planks(6), item(Items.IRON_INGOT, 1));
        add("bucket", Items.BUCKET, 1, true, Skill.WATER_BUCKET, item(Items.IRON_INGOT, 3));
        add("flint_and_steel", Items.FLINT_AND_STEEL, 1, false, Skill.TNT, item(Items.IRON_INGOT, 1), item(Items.FLINT, 1));
        add("tnt", Items.TNT, 1, true, Skill.TNT, item(Items.GUNPOWDER, 5), new Input(s -> s.is(ItemTags.SAND), 4, Items.SAND));

        add("diamond_pickaxe", Items.DIAMOND_PICKAXE, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 3), sticks(2));
        add("diamond_sword", Items.DIAMOND_SWORD, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 2), sticks(1));
        add("diamond_axe", Items.DIAMOND_AXE, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 3), sticks(2));
        add("diamond_helmet", Items.DIAMOND_HELMET, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 5));
        add("diamond_chestplate", Items.DIAMOND_CHESTPLATE, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 8));
        add("diamond_leggings", Items.DIAMOND_LEGGINGS, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 7));
        add("diamond_boots", Items.DIAMOND_BOOTS, 1, true, Skill.DIAMONDS, item(Items.DIAMOND, 4));
    }

    public static Recipe forResult(Item item) {
        return BY_RESULT.get(item);
    }
}
