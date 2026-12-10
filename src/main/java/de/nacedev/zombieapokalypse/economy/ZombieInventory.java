package de.nacedev.zombieapokalypse.economy;

import de.nacedev.zombieapokalypse.ModTags;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Der "Rucksack" eines Zombies: gesammelte Bloecke, Erze, Werkzeuge, Ruestung, TNT ...
 */
public final class ZombieInventory {
    public static final int SIZE = 27;
    public final NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    /** Legt Gegenstaende hinein und gibt zurueck, was nicht mehr passt. */
    public ItemStack add(ItemStack stack) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack s = stack.copy();
        for (ItemStack it : items) {
            if (!it.isEmpty() && ItemStack.isSameItemSameTags(it, s) && it.getCount() < it.getMaxStackSize()) {
                int m = Math.min(s.getCount(), it.getMaxStackSize() - it.getCount());
                it.grow(m);
                s.shrink(m);
                if (s.isEmpty()) return ItemStack.EMPTY;
            }
        }
        for (int i = 0; i < SIZE; i++) {
            if (items.get(i).isEmpty()) {
                items.set(i, s);
                return ItemStack.EMPTY;
            }
        }
        return s;
    }

    public boolean canFit(ItemStack stack) {
        int free = 0;
        for (ItemStack it : items) {
            if (it.isEmpty()) return true;
            if (ItemStack.isSameItemSameTags(it, stack)) free += it.getMaxStackSize() - it.getCount();
        }
        return free >= stack.getCount();
    }

    public int count(Predicate<ItemStack> p) {
        int n = 0;
        for (ItemStack it : items) if (!it.isEmpty() && p.test(it)) n += it.getCount();
        return n;
    }

    public int count(Item item) {
        return count(s -> s.is(item));
    }

    public boolean has(Item item) {
        return indexOf(s -> s.is(item)) >= 0;
    }

    public int indexOf(Predicate<ItemStack> p) {
        for (int i = 0; i < SIZE; i++) {
            ItemStack it = items.get(i);
            if (!it.isEmpty() && p.test(it)) return i;
        }
        return -1;
    }

    public ItemStack find(Predicate<ItemStack> p) {
        int i = indexOf(p);
        return i < 0 ? ItemStack.EMPTY : items.get(i);
    }

    /** Entfernt n Stueck passender Gegenstaende (nur wenn genug da sind). */
    public boolean remove(Predicate<ItemStack> p, int n) {
        if (count(p) < n) return false;
        for (int i = 0; i < SIZE && n > 0; i++) {
            ItemStack it = items.get(i);
            if (!it.isEmpty() && p.test(it)) {
                int m = Math.min(n, it.getCount());
                it.shrink(m);
                n -= m;
                if (it.isEmpty()) items.set(i, ItemStack.EMPTY);
            }
        }
        return true;
    }

    public boolean remove(Item item, int n) {
        return remove(s -> s.is(item), n);
    }

    /** Nimmt einen ganzen Stapel heraus. */
    public ItemStack takeStack(int index) {
        ItemStack s = items.get(index);
        items.set(index, ItemStack.EMPTY);
        return s;
    }

    /** Nimmt bis zu n Stueck des ersten passenden Gegenstands heraus. */
    public ItemStack take(Predicate<ItemStack> p, int n) {
        int i = indexOf(p);
        if (i < 0) return ItemStack.EMPTY;
        ItemStack s = items.get(i);
        ItemStack out = s.split(Math.min(n, s.getCount()));
        if (s.isEmpty()) items.set(i, ItemStack.EMPTY);
        return out;
    }

    public static boolean isBuildingBlock(ItemStack s) {
        return s.is(ModTags.BUILDING_BLOCKS) && s.getItem() instanceof BlockItem;
    }

    public int buildingBlocks() {
        return count(ZombieInventory::isBuildingBlock);
    }

    /** Ein Baublock - bevorzugt billige (Bruchstein, Erde), Bretter nur wenn noetig. */
    public ItemStack takeBuildingBlock() {
        int best = -1;
        int bestScore = Integer.MIN_VALUE;
        for (int i = 0; i < SIZE; i++) {
            ItemStack s = items.get(i);
            if (s.isEmpty() || !isBuildingBlock(s)) continue;
            int score = s.getCount() - (s.is(ItemTags.PLANKS) ? 1000 : 0);
            if (score > bestScore) {
                bestScore = score;
                best = i;
            }
        }
        if (best < 0) return ItemStack.EMPTY;
        ItemStack s = items.get(best);
        ItemStack out = s.split(1);
        if (s.isEmpty()) items.set(best, ItemStack.EMPTY);
        return out;
    }

    public boolean isFull() {
        for (ItemStack it : items) if (it.isEmpty()) return false;
        return true;
    }

    public int freeSlots() {
        int n = 0;
        for (ItemStack it : items) if (it.isEmpty()) n++;
        return n;
    }

    public List<ItemStack> nonEmpty() {
        List<ItemStack> out = new ArrayList<>();
        for (ItemStack it : items) if (!it.isEmpty()) out.add(it);
        return out;
    }

    public List<ItemStack> drainAll() {
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < SIZE; i++) {
            if (!items.get(i).isEmpty()) out.add(items.get(i));
            items.set(i, ItemStack.EMPTY);
        }
        return out;
    }

    /** Wirft Uebervolles weg, damit Platz fuer Wichtiges bleibt (Erde zuerst). */
    public ItemStack dropJunk() {
        int idx = indexOf(s -> s.is(Items.DIRT) || s.is(Items.GRAVEL) || s.is(Items.ROTTEN_FLESH) || s.is(Items.COBBLED_DEEPSLATE));
        if (idx < 0) idx = indexOf(ZombieInventory::isBuildingBlock);
        return idx < 0 ? ItemStack.EMPTY : takeStack(idx);
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, items);
        return tag;
    }

    public void load(CompoundTag tag) {
        for (int i = 0; i < SIZE; i++) items.set(i, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items);
    }
}
