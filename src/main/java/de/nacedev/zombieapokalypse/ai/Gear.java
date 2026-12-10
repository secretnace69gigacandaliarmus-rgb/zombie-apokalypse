package de.nacedev.zombieapokalypse.ai;

import de.nacedev.zombieapokalypse.ai.path.BreakCalc;
import de.nacedev.zombieapokalypse.economy.ZombieInventory;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Ausruestung: bewerten, anlegen, Werkzeug in die Hand nehmen.
 */
public final class Gear {
    private Gear() {}

    public enum Slot { WEAPON, PICKAXE, HEAD, CHEST, LEGS, FEET, SHIELD }

    public static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    // ------------------------------------------------------------------ Bewertung

    public static double weaponDamage(ItemStack s) {
        if (s.isEmpty()) return 0;
        double dmg = 0;
        for (AttributeModifier m : s.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE)) {
            if (m.getOperation() == AttributeModifier.Operation.ADDITION) dmg += m.getAmount();
        }
        dmg += EnchantmentHelper.getDamageBonus(s, MobType.UNDEFINED);
        return dmg;
    }

    public static double attackSpeed(ItemStack s) {
        double sp = 4.0;
        if (s.isEmpty()) return sp;
        for (AttributeModifier m : s.getAttributeModifiers(EquipmentSlot.MAINHAND).get(Attributes.ATTACK_SPEED)) {
            if (m.getOperation() == AttributeModifier.Operation.ADDITION) sp += m.getAmount();
        }
        return Math.max(0.5, sp);
    }

    public static boolean isWeapon(ItemStack s) {
        return s.getItem() instanceof SwordItem || s.getItem() instanceof AxeItem || s.getItem() instanceof TridentItem;
    }

    public static boolean isTool(ItemStack s) {
        return s.getItem() instanceof DiggerItem || s.getItem() instanceof ShearsItem || s.getItem() instanceof SwordItem;
    }

    public static boolean isGear(ItemStack s) {
        return isWeapon(s) || s.getItem() instanceof ArmorItem || s.getItem() instanceof ShieldItem || s.getItem() instanceof PickaxeItem;
    }

    public static int tieredLevel(ItemStack s) {
        if (s.getItem() instanceof TieredItem t) {
            return t.getTier().getLevel() + 1;
        }
        return 0;
    }

    public static int pickTier(ItemStack s) {
        if (!(s.getItem() instanceof PickaxeItem)) return 0;
        if (s.isCorrectToolForDrops(Blocks.OBSIDIAN.defaultBlockState())) return 4;
        if (s.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState())) return 3;
        if (s.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState())) return 2;
        return 1;
    }

    public static int weaponTier(ItemStack s) {
        if (!isWeapon(s)) return 0;
        int t = tieredLevel(s);
        return t <= 0 ? 2 : Math.min(5, t);
    }

    public static int armorTier(ItemStack s) {
        if (!(s.getItem() instanceof ArmorItem a)) return 0;
        ArmorMaterial m = a.getMaterial();
        if (m == ArmorMaterials.NETHERITE) return 5;
        if (m == ArmorMaterials.DIAMOND) return 4;
        if (m == ArmorMaterials.IRON) return 3;
        if (m == ArmorMaterials.CHAIN || m == ArmorMaterials.TURTLE) return 2;
        return 1;
    }

    public static double armorScore(ItemStack s) {
        if (!(s.getItem() instanceof ArmorItem a)) return 0;
        return a.getDefense() * 10.0 + a.getToughness() * 4.0
                + EnchantmentHelper.getItemEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION, s) * 3.0;
    }

    public static double gearScore(Mob mob) {
        double s = 0;
        for (EquipmentSlot slot : ARMOR) s += armorScore(mob.getItemBySlot(slot));
        s += weaponDamage(mob.getMainHandItem()) * 5;
        if (mob.getOffhandItem().getItem() instanceof ShieldItem) s += 10;
        return s;
    }

    public static EquipmentSlot armorSlot(ItemStack s) {
        return s.getItem() instanceof ArmorItem a ? a.getEquipmentSlot() : null;
    }

    /** Beste Stufe, die der Zombie in diesem Bereich besitzt (angelegt oder im Rucksack). */
    public static int bestTier(ZombieBrain b, Slot slot) {
        Zombie mob = b.mob;
        int best = 0;
        switch (slot) {
            case WEAPON -> {
                best = weaponTier(mob.getMainHandItem());
                for (ItemStack s : b.inv.items) best = Math.max(best, weaponTier(s));
            }
            case PICKAXE -> {
                best = pickTier(mob.getMainHandItem());
                for (ItemStack s : b.inv.items) best = Math.max(best, pickTier(s));
            }
            case SHIELD -> {
                if (mob.getOffhandItem().getItem() instanceof ShieldItem || b.inv.indexOf(s -> s.getItem() instanceof ShieldItem) >= 0) best = 1;
            }
            default -> {
                EquipmentSlot es = toEquipment(slot);
                best = armorTier(mob.getItemBySlot(es));
                for (ItemStack s : b.inv.items) {
                    if (armorSlot(s) == es) best = Math.max(best, armorTier(s));
                }
            }
        }
        return best;
    }

    public static EquipmentSlot toEquipment(Slot slot) {
        return switch (slot) {
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
            case SHIELD -> EquipmentSlot.OFFHAND;
            default -> EquipmentSlot.MAINHAND;
        };
    }

    // ------------------------------------------------------------------ Anlegen

    /** Legt die beste Ruestung, Schild und Waffe aus dem Rucksack an. */
    public static void equipBest(ZombieBrain b) {
        Zombie mob = b.mob;
        ZombieInventory inv = b.inv;
        for (EquipmentSlot slot : ARMOR) {
            ItemStack cur = mob.getItemBySlot(slot);
            if (EnchantmentHelper.hasBindingCurse(cur)) continue;
            double best = armorScore(cur);
            int bestIdx = -1;
            for (int i = 0; i < ZombieInventory.SIZE; i++) {
                ItemStack s = inv.items.get(i);
                if (armorSlot(s) == slot) {
                    double sc = armorScore(s);
                    if (sc > best + 0.01) {
                        best = sc;
                        bestIdx = i;
                    }
                }
            }
            if (bestIdx >= 0) {
                ItemStack s = inv.takeStack(bestIdx);
                if (!cur.isEmpty()) stash(b, cur);
                mob.setItemSlot(slot, s);
                mob.setDropChance(slot, 2.0f);
                mob.playSound(SoundEvents.ARMOR_EQUIP_IRON, 0.8f, 1.0f);
            }
        }
        if (b.has(Skill.SHIELD) || inv.indexOf(s -> s.getItem() instanceof ShieldItem) >= 0) {
            ItemStack off = mob.getOffhandItem();
            if (!(off.getItem() instanceof ShieldItem)) {
                int i = inv.indexOf(s -> s.getItem() instanceof ShieldItem);
                if (i >= 0) {
                    ItemStack s = inv.takeStack(i);
                    if (!off.isEmpty()) stash(b, off);
                    mob.setItemSlot(EquipmentSlot.OFFHAND, s);
                    mob.setDropChance(EquipmentSlot.OFFHAND, 2.0f);
                    mob.playSound(SoundEvents.ARMOR_EQUIP_GENERIC, 0.8f, 1.0f);
                }
            }
        }
        if (!b.breaker.isBusy() && !b.combat.isUsingBow()) holdWeapon(b);
    }

    /** Legt etwas in den Rucksack; wenn er voll ist, wird Kram fallen gelassen. */
    public static void stash(ZombieBrain b, ItemStack s) {
        ItemStack left = b.inv.add(s);
        if (!left.isEmpty()) {
            ItemStack junk = b.inv.dropJunk();
            if (!junk.isEmpty()) b.mob.spawnAtLocation(junk);
            left = b.inv.add(left);
            if (!left.isEmpty()) b.mob.spawnAtLocation(left);
        }
    }

    /** Nimmt etwas Passendes in die Haupthand. */
    public static boolean hold(ZombieBrain b, Predicate<ItemStack> p) {
        Zombie mob = b.mob;
        ItemStack cur = mob.getMainHandItem();
        if (!cur.isEmpty() && p.test(cur)) return true;
        int idx = b.inv.indexOf(p);
        if (idx < 0) return false;
        ItemStack want = b.inv.takeStack(idx);
        if (!cur.isEmpty()) stash(b, cur);
        mob.setItemSlot(EquipmentSlot.MAINHAND, want);
        mob.setDropChance(EquipmentSlot.MAINHAND, 2.0f);
        return true;
    }

    /** Schaden pro Zeit, wie ein Spieler rechnen wuerde (Schwert schlaegt schneller als die Axt). */
    public static double weaponValue(ItemStack s) {
        if (s.isEmpty()) return 0;
        double v = weaponDamage(s) * Math.min(1.0, attackSpeed(s) / 1.6);
        return isWeapon(s) ? v + 0.5 : v;
    }

    public static boolean hasAxe(ZombieBrain b) {
        return b.mob.getMainHandItem().getItem() instanceof AxeItem || b.inv.indexOf(s -> s.getItem() instanceof AxeItem) >= 0;
    }

    /** Beste Waffe in die Hand (Schwert/Axt, sonst das schaedlichste Werkzeug). */
    public static void holdWeapon(ZombieBrain b) {
        Zombie mob = b.mob;
        ItemStack cur = mob.getMainHandItem();
        double best = weaponValue(cur);
        int bestIdx = -1;
        for (int i = 0; i < ZombieInventory.SIZE; i++) {
            ItemStack s = b.inv.items.get(i);
            if (s.isEmpty() || !(s.getItem() instanceof TieredItem || isWeapon(s))) continue;
            double d = weaponValue(s);
            if (d > best + 0.01) {
                best = d;
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            ItemStack s = b.inv.takeStack(bestIdx);
            if (!cur.isEmpty()) stash(b, cur);
            mob.setItemSlot(EquipmentSlot.MAINHAND, s);
            mob.setDropChance(EquipmentSlot.MAINHAND, 2.0f);
        }
    }

    /** Nimmt das schnellste Werkzeug fuer diesen Block in die Hand. */
    public static ItemStack holdBestTool(ZombieBrain b, BlockState state) {
        Zombie mob = b.mob;
        ItemStack cur = mob.getMainHandItem();
        float hardness = Math.max(0.01f, state.getDestroySpeed(b.level, mob.blockPosition()));
        float best = BreakCalc.rate(state, cur, hardness);
        int bestIdx = -1;
        for (int i = 0; i < ZombieInventory.SIZE; i++) {
            ItemStack s = b.inv.items.get(i);
            if (s.isEmpty() || !isTool(s)) continue;
            float r = BreakCalc.rate(state, s, hardness);
            if (r > best * 1.05f) {
                best = r;
                bestIdx = i;
            }
        }
        if (bestIdx >= 0) {
            ItemStack s = b.inv.takeStack(bestIdx);
            if (!cur.isEmpty()) stash(b, cur);
            mob.setItemSlot(EquipmentSlot.MAINHAND, s);
            mob.setDropChance(EquipmentSlot.MAINHAND, 2.0f);
        }
        return mob.getMainHandItem();
    }

    /** Alle Werkzeuge (fuer die Wegsuche). */
    public static List<ItemStack> tools(ZombieBrain b) {
        List<ItemStack> out = new ArrayList<>(4);
        if (isTool(b.mob.getMainHandItem())) out.add(b.mob.getMainHandItem());
        for (ItemStack s : b.inv.items) if (!s.isEmpty() && isTool(s)) out.add(s);
        return out;
    }

    // ------------------------------------------------------------------ Teilen im Trupp

    /** Wie viel besser waere dieser Gegenstand fuer einen Kameraden? 0 = gar nicht. */
    public static double upgradeValue(ZombieBrain r, ItemStack s) {
        Zombie mob = r.mob;
        EquipmentSlot as = armorSlot(s);
        if (as != null) {
            double gain = armorScore(s) - armorScore(mob.getItemBySlot(as));
            return gain > 5 ? gain : 0;
        }
        if (s.getItem() instanceof ShieldItem) {
            return (mob.getOffhandItem().getItem() instanceof ShieldItem || r.inv.indexOf(x -> x.getItem() instanceof ShieldItem) >= 0) ? 0 : 30;
        }
        if (isWeapon(s)) {
            double mine = weaponDamage(mob.getMainHandItem());
            for (ItemStack x : r.inv.items) if (isWeapon(x)) mine = Math.max(mine, weaponDamage(x));
            double gain = weaponDamage(s) - mine;
            return gain > 0.9 ? gain * 8 : 0;
        }
        if (s.getItem() instanceof PickaxeItem) {
            int gain = pickTier(s) - bestTier(r, Slot.PICKAXE);
            return gain > 0 ? gain * 12 : 0;
        }
        return 0;
    }

    /** Braucht der Zombie selbst diesen Gegenstand nicht (schlechter als das Angelegte / doppelt)? */
    public static boolean isSpare(ZombieBrain b, ItemStack s) {
        Zombie mob = b.mob;
        EquipmentSlot as = armorSlot(s);
        if (as != null) return armorScore(s) <= armorScore(mob.getItemBySlot(as));
        if (s.getItem() instanceof ShieldItem) return mob.getOffhandItem().getItem() instanceof ShieldItem;
        if (isWeapon(s)) {
            ItemStack main = mob.getMainHandItem();
            return isWeapon(main) && weaponDamage(main) >= weaponDamage(s);
        }
        if (s.getItem() instanceof PickaxeItem) {
            int mine = pickTier(mob.getMainHandItem());
            int count = 0;
            for (ItemStack x : b.inv.items) {
                if (x.getItem() instanceof PickaxeItem) {
                    mine = Math.max(mine, pickTier(x));
                    count++;
                }
            }
            return count > 1 && pickTier(s) <= mine;
        }
        return false;
    }

    public static boolean isWellEquipped(ZombieBrain b) {
        int armor = 0;
        for (EquipmentSlot slot : ARMOR) if (armorTier(b.mob.getItemBySlot(slot)) >= 3) armor++;
        return armor >= 3 && bestTier(b, Slot.WEAPON) >= 3;
    }

    public static boolean isIronSmeltable(ItemStack s) {
        return s.is(Items.RAW_IRON) || s.is(Items.IRON_ORE) || s.is(Items.DEEPSLATE_IRON_ORE);
    }
}
