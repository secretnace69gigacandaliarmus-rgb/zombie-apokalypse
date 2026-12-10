package de.nacedev.zombieapokalypse.ai.path;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Abbauzeit wie bei einem Spieler: Werkzeug, Effizienz, richtiges Werkzeug fuer Drops.
 */
public final class BreakCalc {
    private BreakCalc() {}

    /** Ticks zum Abbauen mit diesem Werkzeug (leer = Hand), -1 = unzerstoerbar. */
    public static int ticks(BlockState s, ItemStack tool, float mul) {
        float hardness = s.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (hardness < 0) return -1;
        if (hardness == 0) return 1;
        float rate = rate(s, tool, hardness) * mul;
        if (rate <= 0) return -1;
        if (rate >= 1f) return 1;
        return (int) Math.ceil(1f / rate);
    }

    public static float rate(BlockState s, ItemStack tool, float hardness) {
        float speed = tool.isEmpty() ? 1f : tool.getDestroySpeed(s);
        if (speed > 1f && !tool.isEmpty()) {
            int eff = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.BLOCK_EFFICIENCY, tool);
            if (eff > 0) speed += eff * eff + 1;
        }
        boolean harvest = !s.requiresCorrectToolForDrops() || (!tool.isEmpty() && tool.isCorrectToolForDrops(s));
        return speed / hardness / (harvest ? 30f : 100f);
    }

    /** Beste Abbauzeit mit allen verfuegbaren Werkzeugen. */
    public static int bestTicks(BlockState s, List<ItemStack> tools, float mul) {
        int best = ticks(s, ItemStack.EMPTY, mul);
        if (best < 0) return -1;
        for (ItemStack t : tools) {
            int v = ticks(s, t, mul);
            if (v >= 0 && v < best) best = v;
        }
        return best;
    }

    public static boolean canHarvest(BlockState s, ItemStack tool) {
        return !s.requiresCorrectToolForDrops() || (!tool.isEmpty() && tool.isCorrectToolForDrops(s));
    }
}
