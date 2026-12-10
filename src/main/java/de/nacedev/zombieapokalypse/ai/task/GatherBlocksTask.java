package de.nacedev.zombieapokalypse.ai.task;

import de.nacedev.zombieapokalypse.ModTags;
import de.nacedev.zombieapokalypse.ai.Gear;
import de.nacedev.zombieapokalypse.ai.Intent;
import de.nacedev.zombieapokalypse.ai.ZombieBrain;
import de.nacedev.zombieapokalypse.ai.nav.Navigator;
import de.nacedev.zombieapokalypse.ai.path.BlockInfo;
import de.nacedev.zombieapokalypse.ai.path.BreakCalc;
import de.nacedev.zombieapokalypse.world.OreMemory;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Natuerliche Bloecke (Erde, Stein, Netherrack ...) abbauen, um Baumaterial oder Bruchstein zu bekommen.
 * Im Erkundungs-Modus graebt sich der Zombie eine Treppe nach unten, dorthin wo die Erze sind.
 */
public final class GatherBlocksTask extends Task {
    private final int want;
    private final boolean stoneOnly;
    private int got;
    private BlockPos target;
    private int searchCooldown;
    private int fails;
    private boolean prospect;
    private BlockPos prospectGoal;

    public GatherBlocksTask(ZombieBrain b, int want, boolean stoneOnly) {
        super(b);
        this.want = want;
        this.stoneOnly = stoneOnly;
    }

    /** Nach Erzen graben (Treppe nach unten in die passende Hoehe). */
    public static GatherBlocksTask prospect(ZombieBrain b, OreMemory.Cat cat) {
        GatherBlocksTask t = new GatherBlocksTask(b, 0, false);
        t.prospect = true;
        BlockPos p = b.mob.blockPosition();
        int targetY = switch (cat) {
            case DIAMOND -> -54;
            case IRON -> 14;
            case COAL -> 40;
            default -> p.getY() - 12;
        };
        int y = Math.max(p.getY() - 14, Math.max(targetY, b.level.getMinBuildHeight() + 6));
        if (y >= p.getY() - 2) y = p.getY() - 6;
        double a = b.mob.getRandom().nextDouble() * Math.PI * 2;
        t.prospectGoal = new BlockPos(p.getX() + (int) (Math.cos(a) * 10), y, p.getZ() + (int) (Math.sin(a) * 10));
        return t;
    }

    @Override
    public Kind kind() {
        return Kind.GATHER;
    }

    @Override
    protected Status tick() {
        if (ticks > 1400) return got > 0 || prospect ? Status.SUCCESS : Status.FAILED;
        if (prospect) return tickProspect();
        b.setIntent(Intent.DIG_BLOCKS);
        if (got >= want) return Status.SUCCESS;
        if (target == null || !diggable(target)) {
            target = null;
            if (searchCooldown-- > 0) return Status.RUNNING;
            searchCooldown = 10;
            target = findTarget();
            if (target == null) {
                BlockPos below = b.mob.blockPosition().below();
                if (diggable(below)) target = below;
                else return got > 0 ? Status.SUCCESS : Status.FAILED;
            }
        }
        if (b.breaker.inReach(target, 3.0)) {
            b.mob.getNavigation().stop();
            int before = countGoods();
            int r = b.breaker.tick(target);
            if (r > 0) {
                if (countGoods() > before) got++;
                else if (++fails > 8) return got > 0 ? Status.SUCCESS : Status.FAILED;
                target = null;
            } else if (r < 0) {
                target = null;
                if (++fails > 6) return got > 0 ? Status.SUCCESS : Status.FAILED;
            }
            return Status.RUNNING;
        }
        b.nav.moveTo(target, 0, b.walkSpeed(), false, Navigator.KIND_TOUCH);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.NO_PATH) {
            target = null;
            if (++fails > 6) return got > 0 ? Status.SUCCESS : Status.FAILED;
        }
        return Status.RUNNING;
    }

    private Status tickProspect() {
        b.setIntent(Intent.MINE_ORE);
        if (ticks % 40 == 1) {
            OreMemory mem = OreMemory.get(b.level);
            mem.request(b.mob.blockPosition(), 1, b.now());
            BlockPos p = b.mob.blockPosition();
            for (OreMemory.Cat c : new OreMemory.Cat[]{OreMemory.Cat.IRON, OreMemory.Cat.COAL, OreMemory.Cat.DIAMOND}) {
                if (ticks > 60 && mem.nearest(b.level, c, p, 12) != null) return Status.SUCCESS;
            }
        }
        b.nav.moveTo(prospectGoal, 2, b.walkSpeed(), true, Navigator.KIND_STAND);
        Navigator.Status st = b.nav.tick();
        if (st == Navigator.Status.ARRIVED) return Status.SUCCESS;
        if (st == Navigator.Status.NO_PATH && ticks > 300) return Status.FAILED;
        return Status.RUNNING;
    }

    private int countGoods() {
        return stoneOnly ? b.inv.count(x -> x.is(ItemTags.STONE_TOOL_MATERIALS) || x.is(ItemTags.STONE_CRAFTING_MATERIALS)) : b.inv.buildingBlocks();
    }

    /** Bringt der Block mit unseren Werkzeugen ueberhaupt etwas? (Stein ohne Spitzhacke droppt nichts) */
    private boolean harvestable(BlockState s) {
        if (!s.requiresCorrectToolForDrops()) return true;
        if (BreakCalc.canHarvest(s, b.mob.getMainHandItem())) return true;
        for (ItemStack t : Gear.tools(b)) {
            if (BreakCalc.canHarvest(s, t)) return true;
        }
        return false;
    }

    private boolean diggable(BlockPos p) {
        BlockState s = b.level.getBlockState(p);
        if (BlockInfo.passable(s) || BlockInfo.isProof(s)) return false;
        if (!harvestable(s)) return false;
        if (stoneOnly) return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(ModTags.NATURAL_DIGGABLE) && !s.is(BlockTags.DIRT);
        return s.is(ModTags.NATURAL_DIGGABLE) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER);
    }

    @Nullable
    private BlockPos findTarget() {
        BlockPos c = b.mob.blockPosition();
        BlockPos best = null;
        double bd = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-4, -3, -4), c.offset(4, 2, 4))) {
            if (p.getX() == c.getX() && p.getZ() == c.getZ() && p.getY() == c.getY() - 1) continue;
            if (!diggable(p)) continue;
            boolean exposed = false;
            for (Direction d : Direction.values()) {
                if (BlockInfo.passable(b.level.getBlockState(p.relative(d)))) {
                    exposed = true;
                    break;
                }
            }
            if (!exposed) continue;
            double d = p.distSqr(c) + (p.getY() < c.getY() ? 2 : 0);
            if (d < bd) {
                bd = d;
                best = p.immutable();
            }
        }
        return best;
    }
}
