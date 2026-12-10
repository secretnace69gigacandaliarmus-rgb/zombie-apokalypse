package de.nacedev.zombieapokalypse.economy;

import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Role;
import de.nacedev.zombieapokalypse.ai.Skill;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.task.CraftTask;
import de.nacedev.zombieapokalypse.ai.task.GatherBlocksTask;
import de.nacedev.zombieapokalypse.ai.task.GatherTask;
import de.nacedev.zombieapokalypse.ai.task.SmeltTask;
import de.nacedev.zombieapokalypse.ai.task.Task;
import de.nacedev.zombieapokalypse.world.Adapt;
import de.nacedev.zombieapokalypse.world.OreMemory;
import de.nacedev.zombieapokalypse.world.Squad;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.common.ForgeHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;

/**
 * Plant, wie ein Zombie an bessere Ausruestung kommt: Wunschliste -> was fehlt -> sammeln/schmelzen/craften.
 * Wie ein echter Spieler: Holz -> Werkbank -> Holzspitzhacke -> Stein -> Eisen -> Diamant.
 */
public final class EconomyPlanner {
    private EconomyPlanner() {}

    public enum Res { LOG, STONE, IRON, COAL, DIAMOND, SAND, GRAVEL, OBSIDIAN, GUNPOWDER, BLOCKS, WATER }

    public sealed interface Step permits Done, Craft, Smelt, Gather {}

    public record Done() implements Step {}

    public record Craft(ZombieRecipes.Recipe recipe) implements Step {}

    public record Smelt() implements Step {}

    public record Gather(Res res, int count) implements Step {}

    private static final Done DONE = new Done();

    public record Wish(Item item, int count, boolean blocks) {
        public Wish(Item item, int count) {
            this(item, count, false);
        }
    }

    /** Naechste Wirtschafts-Aufgabe oder null. */
    @Nullable
    public static Task next(ZombieBrain b) {
        if (!b.has(Skill.CRAFT)) return null;
        Gear.equipBest(b);
        for (Wish w : wishes(b)) {
            Step s;
            if (w.blocks()) {
                int missing = w.count() - b.inv.buildingBlocks();
                if (missing <= 0) continue;
                s = new Gather(Res.BLOCKS, missing);
            } else {
                int missing = w.count() - b.inv.count(w.item());
                if (missing <= 0) continue;
                s = resolve(b, w.item(), missing, 0);
            }
            if (s == null || s instanceof Done) continue;
            Task t = toTask(b, s);
            if (t != null) return t;
            if (b.hasTarget()) return null;
        }
        return null;
    }

    /** Aufgabe, um gezielt etwas zu besorgen (z.B. Obsidian und Feuerzeug fuer ein Portal). */
    @Nullable
    public static Task taskFor(ZombieBrain b, Item item, int missing) {
        Step s = resolve(b, item, missing, 0);
        if (s == null || s instanceof Done) return null;
        return toTask(b, s);
    }

    /** Was als Naechstes direkt gecraftet werden kann (fuer Ketten an der Werkbank). */
    @Nullable
    public static ZombieRecipes.Recipe nextImmediateCraft(ZombieBrain b) {
        for (Wish w : wishes(b)) {
            if (w.blocks()) {
                if (b.inv.buildingBlocks() < w.count()) return null;
                continue;
            }
            int missing = w.count() - b.inv.count(w.item());
            if (missing <= 0) continue;
            Step s = resolve(b, w.item(), missing, 0);
            if (s instanceof Craft c && c.recipe().canCraft(b.inv)) return c.recipe();
            if (s != null && !(s instanceof Done)) return null;
        }
        return null;
    }

    // ------------------------------------------------------------------ Wunschliste

    public static List<Wish> wishes(ZombieBrain b) {
        List<Wish> out = new ArrayList<>();
        int mat = b.has(Skill.DIAMONDS) || b.armsRace() ? 4 : (b.has(Skill.SMELT) ? 3 : 2);
        int weapon = Gear.bestTier(b, Gear.Slot.WEAPON);
        int pick = Gear.bestTier(b, Gear.Slot.PICKAXE);

        Item nextPick = null;
        if (pick < 1) nextPick = Items.WOODEN_PICKAXE;
        else if (pick < 2) nextPick = Items.STONE_PICKAXE;
        else if (pick < 3 && mat >= 3) nextPick = Items.IRON_PICKAXE;
        else if (pick < 4 && mat >= 4) nextPick = Items.DIAMOND_PICKAXE;

        Item nextWeapon = null;
        if (weapon < 2) nextWeapon = Items.STONE_SWORD;
        else if (weapon < 3 && mat >= 3) nextWeapon = Items.IRON_SWORD;
        else if (weapon < 4 && mat >= 4) nextWeapon = Items.DIAMOND_SWORD;

        List<Item> armor = new ArrayList<>();
        if (mat >= 3) {
            Gear.Slot[] order = {Gear.Slot.CHEST, Gear.Slot.HEAD, Gear.Slot.LEGS, Gear.Slot.FEET};
            for (Gear.Slot s : order) {
                int t = Gear.bestTier(b, s);
                if (t < 3) armor.add(armorItem(s, 3));
                else if (t < 4 && mat >= 4) armor.add(armorItem(s, 4));
            }
        }

        Item shield = b.has(Skill.SHIELD) && Gear.bestTier(b, Gear.Slot.SHIELD) == 0 ? Items.SHIELD : null;

        // Axt gegen Spieler, die mit dem Schild blocken
        Item axe = null;
        if (b.has(Skill.SHIELD_BREAKER) && !Gear.hasAxe(b)
                && (b.adapt(Adapt.SHIELD) > 0.2 || b.role == Role.GUARD || b.level() >= 8)) {
            axe = mat >= 4 && Gear.bestTier(b, Gear.Slot.PICKAXE) >= 3 ? Items.DIAMOND_AXE : (mat >= 3 ? Items.IRON_AXE : Items.STONE_AXE);
        }

        int tntTarget = 0;
        if (b.has(Skill.TNT)) {
            double base = b.adapt(Adapt.BASE);
            if (b.role == Role.DEMOLISHER) tntTarget = 2 + (int) Math.round(base * 3);
            else if (base > 0.4) tntTarget = 1;
        }
        int blockTarget = 0;
        if (b.has(Skill.BUILD)) {
            blockTarget = b.role == Role.BUILDER ? 48 + (int) (64 * b.adapt(Adapt.HEIGHT)) : 16 + (int) (24 * b.adapt(Adapt.HEIGHT));
        }
        boolean wantBucket = b.has(Skill.WATER_BUCKET) && !b.inv.has(Items.WATER_BUCKET)
                && (b.role == Role.BUILDER || b.role == Role.HUNTER || b.adapt(Adapt.TRAPS) > 0.3 || b.level() >= 8);
        boolean wantFlint = b.has(Skill.BUILD_PORTALS) && !b.inv.has(Items.FLINT_AND_STEEL)
                && (b.role == Role.BUILDER || b.role == Role.DEMOLISHER || b.adapt(Adapt.NETHER) > 0.25);
        boolean wantObsidian = b.has(Skill.BUILD_PORTALS) && b.role == Role.BUILDER && b.adapt(Adapt.NETHER) > 0.35 && pick >= 4;

        // Truppbedarf (Schmied ruestet die Kameraden aus)
        List<Item> teamWishes = new ArrayList<>();
        if (b.role == Role.SMITH && b.has(Skill.TEAM_GEAR)) teamWishes = teamWishes(b, mat);

        Role role = b.role == null ? Role.HUNTER : b.role;
        switch (role) {
            case MINER -> {
                addW(out, nextPick, 1);
                addW(out, nextWeapon, 1);
                armor.forEach(a -> addW(out, a, 1));
                addW(out, shield, 1);
            }
            case GUARD -> {
                addW(out, shield, 1);
                armor.forEach(a -> addW(out, a, 1));
                addW(out, nextWeapon, 1);
                addW(out, nextPick, 1);
            }
            case SMITH -> {
                addW(out, nextPick, 1);
                addW(out, nextWeapon, 1);
                armor.forEach(a -> addW(out, a, 1));
                for (Item t : teamWishes) addW(out, t, b.inv.count(t) + 1);
                addW(out, shield, 1);
            }
            case DEMOLISHER -> {
                addW(out, nextPick, 1);
                addW(out, nextWeapon, 1);
                if (tntTarget > 0) addW(out, Items.TNT, tntTarget);
                armor.forEach(a -> addW(out, a, 1));
            }
            case BUILDER -> {
                addW(out, nextPick, 1);
                addW(out, nextWeapon, 1);
                if (blockTarget > 0 && b.inv.buildingBlocks() < blockTarget / 2) out.add(new Wish(Items.COBBLESTONE, blockTarget, true));
                armor.forEach(a -> addW(out, a, 1));
            }
            default -> {
                addW(out, nextWeapon, 1);
                addW(out, nextPick, 1);
                armor.forEach(a -> addW(out, a, 1));
                addW(out, shield, 1);
            }
        }
        if (axe != null) addW(out, axe, 1);
        if (tntTarget > 0 && role != Role.DEMOLISHER) addW(out, Items.TNT, tntTarget);
        if (wantFlint) addW(out, Items.FLINT_AND_STEEL, 1);
        if (wantBucket) addW(out, Items.WATER_BUCKET, 1);
        if (wantObsidian) addW(out, Items.OBSIDIAN, 10);
        if (blockTarget > 0 && role != Role.BUILDER && b.inv.buildingBlocks() < blockTarget / 2) out.add(new Wish(Items.COBBLESTONE, blockTarget, true));
        return out;
    }

    private static void addW(List<Wish> out, @Nullable Item item, int count) {
        if (item != null && count > 0) out.add(new Wish(item, count));
    }

    private static Item armorItem(Gear.Slot s, int tier) {
        boolean dia = tier >= 4;
        return switch (s) {
            case HEAD -> dia ? Items.DIAMOND_HELMET : Items.IRON_HELMET;
            case CHEST -> dia ? Items.DIAMOND_CHESTPLATE : Items.IRON_CHESTPLATE;
            case LEGS -> dia ? Items.DIAMOND_LEGGINGS : Items.IRON_LEGGINGS;
            default -> dia ? Items.DIAMOND_BOOTS : Items.IRON_BOOTS;
        };
    }

    /** Was die schlechtest ausgeruesteten Kameraden am dringendsten brauchen. */
    private static List<Item> teamWishes(ZombieBrain b, int mat) {
        List<Item> out = new ArrayList<>();
        Squad sq = b.squad();
        if (sq == null) return out;
        ZombieBrain neediest = null;
        double worst = Double.MAX_VALUE;
        for (ZombieBrain o : sq.brains()) {
            if (o == b || o.mob.distanceToSqr(b.mob) > 48 * 48) continue;
            double g = Gear.gearScore(o.mob);
            if (g < worst) {
                worst = g;
                neediest = o;
            }
        }
        if (neediest == null) return out;
        int t = Math.min(mat, 4);
        if (Gear.bestTier(neediest, Gear.Slot.WEAPON) < t) out.add(t >= 4 ? Items.DIAMOND_SWORD : (t >= 3 ? Items.IRON_SWORD : Items.STONE_SWORD));
        if (t >= 3) {
            for (Gear.Slot s : new Gear.Slot[]{Gear.Slot.CHEST, Gear.Slot.HEAD, Gear.Slot.LEGS, Gear.Slot.FEET}) {
                EquipmentSlot es = Gear.toEquipment(s);
                if (Gear.armorTier(neediest.mob.getItemBySlot(es)) < 3) {
                    out.add(armorItem(s, 3));
                    break;
                }
            }
        }
        if (neediest.has(Skill.SHIELD) && Gear.bestTier(neediest, Gear.Slot.SHIELD) == 0 && b.has(Skill.SHIELD)) out.add(Items.SHIELD);
        return out;
    }

    // ------------------------------------------------------------------ Aufloesen

    /** Naechster Schritt, um {@code missing} Stueck von {@code item} zu bekommen. null = unmoeglich. */
    @Nullable
    public static Step resolve(ZombieBrain b, Item item, int missing, int depth) {
        if (missing <= 0) return DONE;
        if (depth > 7) return null;
        ZombieInventory inv = b.inv;

        if (item == Items.IRON_INGOT) {
            if (!b.has(Skill.SMELT)) return null;
            int raw = inv.count(Gear::isIronSmeltable);
            if (raw > 0) {
                if (!inv.has(Items.FURNACE) && !b.hasWorkstationNearby(false)) {
                    Step f = resolve(b, Items.FURNACE, 1, depth + 1);
                    if (f == null) return null;
                    if (!(f instanceof Done)) return f;
                }
                if (fuelUnits(inv) < 1.0) return gatherFuel(b);
                return new Smelt();
            }
            if (Gear.bestTier(b, Gear.Slot.PICKAXE) < 2) return orNull(resolve(b, Items.STONE_PICKAXE, 1, depth + 1));
            return new Gather(Res.IRON, missing);
        }
        if (item == Items.DIAMOND) {
            if (!b.has(Skill.DIAMONDS) && !b.armsRace()) return null;
            if (Gear.bestTier(b, Gear.Slot.PICKAXE) < 3) return orNull(resolve(b, Items.IRON_PICKAXE, 1, depth + 1));
            return new Gather(Res.DIAMOND, missing);
        }
        if (item == Items.COBBLESTONE) {
            if (Gear.bestTier(b, Gear.Slot.PICKAXE) < 1) return orNull(resolve(b, Items.WOODEN_PICKAXE, 1, depth + 1));
            return new Gather(Res.STONE, missing);
        }
        if (item == Items.OAK_LOG) return new Gather(Res.LOG, missing);
        if (item == Items.GUNPOWDER) return b.has(Skill.HUNT_CREEPERS) ? new Gather(Res.GUNPOWDER, missing) : null;
        if (item == Items.SAND) return new Gather(Res.SAND, missing);
        if (item == Items.FLINT) return new Gather(Res.GRAVEL, missing);
        if (item == Items.OBSIDIAN) {
            if (Gear.bestTier(b, Gear.Slot.PICKAXE) < 4) return orNull(resolve(b, Items.DIAMOND_PICKAXE, 1, depth + 1));
            return new Gather(Res.OBSIDIAN, missing);
        }
        if (item == Items.WATER_BUCKET) {
            if (!inv.has(Items.BUCKET)) return orNull(resolve(b, Items.BUCKET, 1, depth + 1));
            return new Gather(Res.WATER, 1);
        }

        ZombieRecipes.Recipe r = ZombieRecipes.forResult(item);
        if (r == null || !(b.has(r.skill()) || (r.skill() == Skill.DIAMONDS && b.armsRace()))) return null;
        int crafts = (missing + r.resultCount() - 1) / r.resultCount();
        for (ZombieRecipes.Input in : r.inputs()) {
            int need = in.count() * crafts - inv.count(in.test());
            if (need > 0) {
                Step s = resolve(b, in.rep(), need, depth + 1);
                if (s == null) return null;
                if (!(s instanceof Done)) return s;
            }
        }
        if (r.table() && !inv.has(Items.CRAFTING_TABLE) && !b.hasWorkstationNearby(true)) {
            Step s = resolve(b, Items.CRAFTING_TABLE, 1, depth + 1);
            if (s == null) return null;
            if (!(s instanceof Done)) return s;
        }
        return new Craft(r);
    }

    @Nullable
    private static Step orNull(@Nullable Step s) {
        return s instanceof Done ? null : s;
    }

    private static Step gatherFuel(ZombieBrain b) {
        if (Gear.bestTier(b, Gear.Slot.PICKAXE) >= 1) {
            BlockPos coal = OreMemory.get(b.level).nearest(b.level, OreMemory.Cat.COAL, b.mob.blockPosition(), 32);
            if (coal != null) return new Gather(Res.COAL, 2);
        }
        return new Gather(Res.LOG, 2);
    }

    public static double fuelUnits(ZombieInventory inv) {
        double units = 0;
        for (ItemStack s : inv.items) {
            if (s.isEmpty() || s.is(Items.CRAFTING_TABLE) || s.is(Items.STICK)) continue;
            int burn = ForgeHooks.getBurnTime(s, RecipeType.SMELTING);
            if (burn > 0) units += burn / 200.0 * s.getCount();
        }
        return units;
    }

    /** Macht aus einem Plan-Schritt eine konkrete Aufgabe. */
    @Nullable
    private static Task toTask(ZombieBrain b, Step s) {
        if (s instanceof Craft c) return new CraftTask(b, c.recipe());
        if (s instanceof Smelt) return new SmeltTask(b);
        if (s instanceof Gather g) {
            if (b.isBlocked(g.res())) return null;
            switch (g.res()) {
                case STONE, BLOCKS -> {
                    return new GatherBlocksTask(b, Math.max(3, Math.min(64, g.count())), g.res() == Res.STONE);
                }
                case GUNPOWDER -> {
                    List<Creeper> creepers = b.level.getEntitiesOfClass(Creeper.class, b.mob.getBoundingBox().inflate(40, 16, 40), Creeper::isAlive);
                    Creeper best = null;
                    double bd = Double.MAX_VALUE;
                    for (Creeper c : creepers) {
                        double d = c.distanceToSqr(b.mob);
                        if (d < bd) {
                            bd = d;
                            best = c;
                        }
                    }
                    if (best != null) {
                        b.huntForResource(best);
                        return null;
                    }
                    b.block(g.res(), 20 * 45);
                    return null;
                }
                default -> {
                    OreMemory.Cat cat = switch (g.res()) {
                        case LOG -> OreMemory.Cat.LOG;
                        case IRON -> OreMemory.Cat.IRON;
                        case COAL -> OreMemory.Cat.COAL;
                        case DIAMOND -> OreMemory.Cat.DIAMOND;
                        case SAND -> OreMemory.Cat.SAND;
                        case GRAVEL -> OreMemory.Cat.GRAVEL;
                        case OBSIDIAN -> OreMemory.Cat.OBSIDIAN;
                        default -> null;
                    };
                    if (g.res() == Res.WATER) return GatherTask.water(b);
                    if (cat == null) return null;
                    OreMemory mem = OreMemory.get(b.level);
                    mem.request(b.mob.blockPosition(), 3, b.now());
                    int range = cat == OreMemory.Cat.DIAMOND || cat == OreMemory.Cat.OBSIDIAN ? 64 : 48;
                    BlockPos target = mem.nearest(b.level, cat, b.mob.blockPosition(), range);
                    if (target == null) {
                        b.block(g.res(), 20 * 30);
                        if (cat == OreMemory.Cat.IRON || cat == OreMemory.Cat.DIAMOND || cat == OreMemory.Cat.COAL) {
                            // Erkunden: ein Stueck nach unten graben, wo die Erze sind
                            return GatherBlocksTask.prospect(b, cat);
                        }
                        return null;
                    }
                    return new GatherTask(b, g.res(), cat, target, Math.max(1, g.count()));
                }
            }
        }
        return null;
    }
}
