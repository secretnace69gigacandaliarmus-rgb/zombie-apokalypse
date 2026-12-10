package de.nacedev.zombieapokalypse.gametest;

import de.nacedev.zombieapokalypse.ZombieApokalypse;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.core.SmartZombies;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Automatische Tests, die auf GitHub in einer echten Minecraft-Welt laufen.
 */
@GameTestHolder(ZombieApokalypse.MODID)
@PrefixGameTestTemplate(false)
public final class ZombieGameTests {
    private ZombieGameTests() {}

    private static ZombieBrain brainOf(GameTestHelper helper, Zombie z) {
        ZombieBrain b = SmartZombies.brain(z);
        if (b == null) {
            helper.fail("Zombie hat kein Gehirn");
            throw new IllegalStateException("kein Gehirn");
        }
        b.levelOverride = 10;
        b.allowEconomy = false;
        b.role = Role.HUNTER;
        return b;
    }

    private static String info(Zombie z, ZombieBrain b) {
        return " | Zombie bei " + z.blockPosition() + " Absicht=" + b.intent() + " Aufgabe=" + b.currentTaskKind()
                + " Nav=" + b.nav.lastStatus() + " Fehler=" + ZombieBrain.ERRORS;
    }

    private static void reachVillager(GameTestHelper helper, Zombie z, ZombieBrain b, Villager v) {
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            boolean near = z.isAlive() && v.isAlive() && z.distanceTo(v) < 2.7;
            boolean hurt = !v.isAlive() || v.getHealth() < v.getMaxHealth();
            helper.assertTrue(near || hurt, "Zombie ist noch nicht beim Dorfbewohner" + info(z, b));
        });
    }

    /** Der Zombie bekommt ein Gehirn und laeuft ohne Fehler. */
    @GameTest(template = "flat", timeoutTicks = 200, batch = "smoke")
    public static void brainWorks(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        ZombieBrain b = brainOf(helper, z);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(b.isActive(), "Gehirn nicht aktiv");
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler" + info(z, b));
            helper.succeed();
        });
    }

    /** Senkrecht nach unten graben zu einem Ziel in einer Hoehle. */
    @GameTest(template = "dig", timeoutTicks = 1200, batch = "dig")
    public static void digsDownToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(3, 2, 3));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(3, 11, 3));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_PICKAXE));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v);
    }

    /** Ohne Klettern: eine Saeule bauen, um auf einen Turm zu kommen. */
    @GameTest(template = "pillar", timeoutTicks = 1400, batch = "pillar")
    public static void pillarsUpToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 6, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 5));
        ZombieBrain b = brainOf(helper, z);
        b.allowClimb = false;
        b.allowDig = false;
        b.inv.add(new ItemStack(Items.COBBLESTONE, 32));
        b.forceTarget(v);
        reachVillager(helper, z, b, v);
    }

    /** Ohne Bloecke: die Wand hochklettern. */
    @GameTest(template = "pillar", timeoutTicks = 1400, batch = "climb")
    public static void climbsUpToTarget(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(5, 6, 5));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 5));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowDig = false;
        b.allowClimb = true;
        b.forceTarget(v);
        reachVillager(helper, z, b, v);
    }

    /** Sich durch eine Steinmauer zu einem eingeschlossenen Ziel graben. */
    @GameTest(template = "box", timeoutTicks = 1400, batch = "tunnel")
    public static void tunnelsThroughWall(GameTestHelper helper) {
        Villager v = helper.spawn(EntityType.VILLAGER, new BlockPos(6, 1, 4));
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 1, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_PICKAXE));
        ZombieBrain b = brainOf(helper, z);
        b.allowBuild = false;
        b.allowClimb = false;
        b.forceTarget(v);
        reachVillager(helper, z, b, v);
    }

    /** Selbst ausruesten: Holz -> Werkbank -> Werkzeug -> Stein abbauen -> Ofen -> Eisen schmelzen -> Eisenschwert. */
    @GameTest(template = "flat", timeoutTicks = 4000, batch = "economy")
    public static void craftsIronSword(GameTestHelper helper) {
        Zombie z = helper.spawn(EntityType.ZOMBIE, new BlockPos(4, 2, 4));
        z.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        ZombieBrain b = brainOf(helper, z);
        b.allowEconomy = true;
        b.inv.add(new ItemStack(Items.OAK_LOG, 3));
        b.inv.add(new ItemStack(Items.COBBLESTONE, 6));
        b.inv.add(new ItemStack(Items.RAW_IRON, 3));
        b.inv.add(new ItemStack(Items.COAL, 2));
        helper.succeedWhen(() -> {
            helper.assertTrue(ZombieBrain.ERRORS == 0, "KI-Fehler aufgetreten" + info(z, b));
            boolean has = z.getMainHandItem().is(Items.IRON_SWORD) || b.inv.has(Items.IRON_SWORD);
            helper.assertTrue(has, "Noch kein Eisenschwert. Rucksack: " + b.inv.nonEmpty() + " Hand: " + z.getMainHandItem()
                    + " Waffe-Stufe: " + Gear.bestTier(b, Gear.Slot.WEAPON) + info(z, b));
        });
    }
}
