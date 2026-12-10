package de.nacedev.zombieapokalypse;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

public final class ModTags {
    private ModTags() {}

    /** Welche Zombies schlau werden. */
    public static final TagKey<EntityType<?>> SMART_ZOMBIES = TagKey.create(Registries.ENTITY_TYPE, ZombieApokalypse.id("smart_zombies"));
    /** Bloecke, die Zombies niemals abbauen. */
    public static final TagKey<Block> ZOMBIE_PROOF = TagKey.create(Registries.BLOCK, ZombieApokalypse.id("zombie_proof"));
    /** Lichtquellen, die schlaue Zombies zerstoeren. */
    public static final TagKey<Block> LIGHT_SOURCES = TagKey.create(Registries.BLOCK, ZombieApokalypse.id("light_sources"));
    /** Natuerliche Bloecke, die Zombies zum Bauen abbauen. */
    public static final TagKey<Block> NATURAL_DIGGABLE = TagKey.create(Registries.BLOCK, ZombieApokalypse.id("natural_diggable"));
    /** Bloecke, mit denen Zombies Saeulen, Treppen und Bruecken bauen. */
    public static final TagKey<Item> BUILDING_BLOCKS = TagKey.create(Registries.ITEM, ZombieApokalypse.id("building_blocks"));
    /** Was Zombies im Ofen schmelzen. */
    public static final TagKey<Item> SMELTABLES = TagKey.create(Registries.ITEM, ZombieApokalypse.id("smeltables"));
    /** Was Zombies aus Truhen mitnehmen. */
    public static final TagKey<Item> LOOT = TagKey.create(Registries.ITEM, ZombieApokalypse.id("loot"));
}
