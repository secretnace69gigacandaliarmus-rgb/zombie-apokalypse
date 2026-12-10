package de.nacedev.zombieapokalypse.ai.path;

import de.nacedev.zombieapokalypse.ai.Switches;
import de.nacedev.zombieapokalypse.world.DangerMemory;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Wegsuche wie ein Spieler sie machen wuerde: Laufen, Springen, Fallen, aber auch Bloecke abbauen
 * (Tunnel, Treppen nach unten, senkrecht graben), Bloecke setzen (Saeulen, Treppen nach oben, Bruecken),
 * Waende hochklettern und mit Sprint ueber Luecken springen.
 * <p>
 * Kosten sind ungefaehr in Ticks gerechnet. Die Suche laeuft zeitlich verteilt ueber mehrere Ticks.
 */
public final class TacticalPathfinder {

    public enum MoveType { WALK, ASCEND, DESCEND, FALL, BRIDGE, PARKOUR, PILLAR, DIG_DOWN, CLIMB_UP, CLIMB_DOWN, SWIM }

    /** Was der Zombie kann. */
    public static final class Caps {
        public boolean canBreak = true;
        public boolean canPlace = true;
        public boolean canClimb = true;
        public boolean canParkour = true;
        public boolean canOpenDoors = true;
        /** Knoepfe/Hebel neben Eisentueren benutzen. */
        public boolean canPressButtons = false;
        public int blocks;
        public int maxBreakTicks = 400;
        public float digSpeed = 1f;
        public List<ItemStack> tools = new ArrayList<>();
        public int maxSafeFall = 3;
        public int maxFall = 12;
        public double dangerMul = 1.0;
        public double climbCost = 6.0;
    }

    public interface Goal {
        boolean reached(int x, int y, int z);

        double h(int x, int y, int z);
    }

    /** Ziel: nah genug an einem Lebewesen, um zuzuschlagen. */
    public static Goal attackGoal(BlockPos t) {
        return attackGoal(t, 1);
    }

    /** @param maxAbove wie viele Bloecke der Zombie hoeher stehen darf (2 = nach unten schlagen). */
    public static Goal attackGoal(BlockPos t, int maxAbove) {
        final int tx = t.getX(), ty = t.getY(), tz = t.getZ();
        final int above = Math.max(1, maxAbove);
        return new Goal() {
            @Override
            public boolean reached(int x, int y, int z) {
                int dy = y - ty;
                // Bis zu 2 Bloecke ueber dem Ziel reicht auch (wie ein Spieler, der nach unten schlaegt)
                return Math.abs(x - tx) <= 1 && Math.abs(z - tz) <= 1 && dy >= -1 && dy <= above;
            }

            @Override
            public double h(int x, int y, int z) {
                return heuristic(x - tx, ty - y, z - tz);
            }
        };
    }

    /** Ziel: in der Naehe einer Position stehen. */
    public static Goal standGoal(BlockPos t, int r) {
        final int tx = t.getX(), ty = t.getY(), tz = t.getZ();
        final int rr = Math.max(0, r);
        return new Goal() {
            @Override
            public boolean reached(int x, int y, int z) {
                return Math.abs(x - tx) <= rr && Math.abs(z - tz) <= rr && Math.abs(y - ty) <= 1;
            }

            @Override
            public double h(int x, int y, int z) {
                return heuristic(x - tx, ty - y, z - tz);
            }
        };
    }

    /** Ziel: einen bestimmten Block erreichen koennen (er grenzt an Fuesse oder Kopf). */
    public static Goal touchGoal(BlockPos t) {
        final int tx = t.getX(), ty = t.getY(), tz = t.getZ();
        return new Goal() {
            @Override
            public boolean reached(int x, int y, int z) {
                int dx = Math.abs(x - tx), dz = Math.abs(z - tz);
                int dy = ty - y; // 0 = Fusshoehe, 1 = Kopfhoehe
                if (dx == 0 && dz == 0) return dy == -1 || dy == 2;
                return dx + dz == 1 && (dy == 0 || dy == 1);
            }

            @Override
            public double h(int x, int y, int z) {
                return heuristic(x - tx, ty - y, z - tz);
            }
        };
    }

    static double heuristic(int dx, int dyUp, int dz) {
        double h = 5.0 * (Math.abs(dx) + Math.abs(dz));
        h += dyUp > 0 ? 4.0 * dyUp : 2.0 * -dyUp;
        return h;
    }

    /** Ein Schritt des fertigen Weges. */
    public static final class Step {
        public final MoveType type;
        public final BlockPos pos;
        public final BlockPos from;
        public final List<BlockPos> breaks;
        public final BlockPos place;
        public final Direction wall;
        public final int expectedTicks;

        Step(MoveType type, BlockPos pos, BlockPos from, List<BlockPos> breaks, BlockPos place, Direction wall, int expectedTicks) {
            this.type = type;
            this.pos = pos;
            this.from = from;
            this.breaks = breaks;
            this.place = place;
            this.wall = wall;
            this.expectedTicks = expectedTicks;
        }

        public boolean isPlain() {
            return breaks.isEmpty() && place == null && (type == MoveType.WALK || type == MoveType.ASCEND || type == MoveType.FALL);
        }
    }

    public static final class Result {
        public final List<Step> steps;
        public final boolean complete;
        public final int placements;
        public final int breaks;
        public final double cost;

        Result(List<Step> steps, boolean complete, int placements, int breaks, double cost) {
            this.steps = steps;
            this.complete = complete;
            this.placements = placements;
            this.breaks = breaks;
            this.cost = cost;
        }
    }

    private static final long NONE = Long.MIN_VALUE;

    private static final class Node {
        final int x, y, z;
        double g = Double.MAX_VALUE;
        double h;
        Node parent;
        MoveType move;
        long[] breaks;
        long place = NONE;
        Direction wall;
        int blocks;
        int breakCount;
        boolean closed;

        Node(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final class Entry implements Comparable<Entry> {
        final Node node;
        final double f;

        Entry(Node node, double f) {
            this.node = node;
            this.f = f;
        }

        @Override
        public int compareTo(Entry o) {
            return Double.compare(f, o.f);
        }
    }

    // Kosten
    private static final double WALK = 5.0;
    private static final double SWIM_EXTRA = 5.0;
    private static final double SUBMERGED = 6.0;
    private static final double ASCEND_COST = 8.0;
    private static final double DESCEND_COST = 6.0;
    private static final double PLACE = 6.0;
    private static final double PILLAR_COST = 10.0;
    private static final double DIG_DOWN_COST = 4.0;
    private static final double CLIMB_DOWN_COST = 4.0;
    private static final double PARKOUR_COST = 8.0;
    private static final double FALL_DAMAGE = 14.0;
    private static final double SLOW_COST = 12.0;
    private static final double WEIGHT = 1.25;
    private static final int RANGE = 96;

    private static final Direction[] HORIZONTAL = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private final ServerLevel level;
    private final Caps caps;
    private final Goal goal;
    private final int maxNodes;
    private final int originX, originZ;
    private final int minY, maxY;
    private final Long2ObjectOpenHashMap<Node> nodes = new Long2ObjectOpenHashMap<>();
    private final PriorityQueue<Entry> open = new PriorityQueue<>();
    private final Long2ObjectOpenHashMap<LevelChunk> chunks = new Long2ObjectOpenHashMap<>();
    private final Reference2IntOpenHashMap<BlockState> breakCache = new Reference2IntOpenHashMap<>();
    private final Long2ByteOpenHashMap switchCache = new Long2ByteOpenHashMap();
    private final BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();
    private long lastChunkKey = Long.MIN_VALUE;
    private LevelChunk lastChunk;
    private final Node start;
    private Node best;
    private int expanded;
    private boolean finished;
    private Result result;

    public TacticalPathfinder(ServerLevel level, BlockPos startPos, Goal goal, Caps caps, int maxNodes) {
        this.level = level;
        this.caps = caps;
        this.goal = goal;
        this.maxNodes = maxNodes;
        this.originX = startPos.getX();
        this.originZ = startPos.getZ();
        this.minY = level.getMinBuildHeight() + 1;
        this.maxY = level.getMaxBuildHeight() - 3;
        this.breakCache.defaultReturnValue(Integer.MIN_VALUE);
        this.start = new Node(startPos.getX(), startPos.getY(), startPos.getZ());
        this.start.g = 0;
        this.start.h = goal.h(start.x, start.y, start.z);
        this.nodes.put(BlockPos.asLong(start.x, start.y, start.z), start);
        this.open.add(new Entry(start, start.h * WEIGHT));
        this.best = start;
    }

    public boolean finished() {
        return finished;
    }

    public Result result() {
        return result;
    }

    /** Fuehrt bis zu {@code budget} Expansionen aus und gibt die Anzahl zurueck. */
    public int step(int budget) {
        if (finished) return 0;
        int used = 0;
        while (used < budget) {
            Entry e = open.poll();
            if (e == null) {
                finish(best, false);
                return Math.max(used, 1);
            }
            Node n = e.node;
            if (n.closed || e.f > n.g + n.h * WEIGHT + 1e-6) continue;
            n.closed = true;
            used++;
            expanded++;
            if (goal.reached(n.x, n.y, n.z)) {
                finish(n, true);
                return used;
            }
            if (n.h < best.h || (n.h == best.h && n.g < best.g)) best = n;
            if (expanded >= maxNodes) {
                finish(best, false);
                return used;
            }
            expand(n);
        }
        return used;
    }

    private void finish(Node end, boolean complete) {
        finished = true;
        if (end == null || end == start) {
            result = new Result(Collections.emptyList(), false, 0, 0, 0);
            return;
        }
        // Teilweg nur, wenn er wirklich naeher heranfuehrt
        if (!complete && end.h > start.h - 4.0) {
            result = new Result(Collections.emptyList(), false, 0, 0, 0);
            return;
        }
        List<Step> steps = new ArrayList<>();
        int breaks = 0;
        for (Node n = end; n.parent != null; n = n.parent) {
            List<BlockPos> br = new ArrayList<>(2);
            if (n.breaks != null) {
                for (long l : n.breaks) br.add(BlockPos.of(l));
            }
            breaks += br.size();
            steps.add(new Step(n.move, new BlockPos(n.x, n.y, n.z), new BlockPos(n.parent.x, n.parent.y, n.parent.z), br,
                    n.place == NONE ? null : BlockPos.of(n.place), n.wall, (int) Math.ceil(n.g - n.parent.g)));
        }
        Collections.reverse(steps);
        result = new Result(steps, complete, end.blocks, breaks, end.g);
    }

    // ------------------------------------------------------------------ Welt

    private BlockState get(int x, int y, int z) {
        if (y < level.getMinBuildHeight()) return Blocks.BEDROCK.defaultBlockState();
        if (y >= level.getMaxBuildHeight()) return Blocks.AIR.defaultBlockState();
        int cx = x >> 4, cz = z >> 4;
        long key = ChunkPos.asLong(cx, cz);
        LevelChunk c;
        if (key == lastChunkKey) {
            c = lastChunk;
        } else {
            if (chunks.containsKey(key)) {
                c = chunks.get(key);
            } else {
                c = level.getChunkSource().getChunkNow(cx, cz);
                chunks.put(key, c);
            }
            lastChunkKey = key;
            lastChunk = c;
        }
        if (c == null) return null;
        return c.getBlockState(mpos.set(x, y, z));
    }

    private int flags(int x, int y, int z) {
        BlockState s = get(x, y, z);
        return s == null ? (BlockInfo.SOLID | BlockInfo.PROOF) : BlockInfo.flags(s);
    }

    private boolean passable(int x, int y, int z) {
        int f = flags(x, y, z);
        return (f & BlockInfo.PASSABLE) != 0 && (f & BlockInfo.DANGER) == 0;
    }

    private boolean isWater(int x, int y, int z) {
        return (flags(x, y, z) & BlockInfo.WATER) != 0;
    }

    private boolean floorOk(int x, int y, int z) {
        int f = flags(x, y, z);
        return (f & BlockInfo.FLOOR) != 0 && (f & BlockInfo.DANGER) == 0;
    }

    private boolean climbable(int x, int y, int z) {
        return (flags(x, y, z) & BlockInfo.CLIMBABLE) != 0;
    }

    private boolean replaceable(int x, int y, int z) {
        BlockState s = get(x, y, z);
        if (s == null) return false;
        int f = BlockInfo.flags(s);
        return (f & BlockInfo.REPLACEABLE) != 0 && (f & BlockInfo.LAVA) == 0;
    }

    private boolean lavaNear(int x, int y, int z) {
        for (Direction d : Direction.values()) {
            if ((flags(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()) & BlockInfo.LAVA) != 0) return true;
        }
        return false;
    }

    /**
     * Kosten, um eine Zelle frei zu bekommen: 0 = frei, &gt;0 = abbauen/oeffnen, -1 = unmoeglich.
     */
    private int clearCost(int x, int y, int z) {
        BlockState s = get(x, y, z);
        if (s == null) return -1;
        int f = BlockInfo.flags(s);
        if ((f & BlockInfo.DANGER) != 0) return -1;
        if ((f & BlockInfo.PASSABLE) != 0) {
            if ((f & BlockInfo.SLOW) != 0) return (int) SLOW_COST;
            return 0;
        }
        if ((f & BlockInfo.OPENABLE) != 0 && caps.canOpenDoors) return 3;
        if ((f & BlockInfo.METAL_DOOR) != 0 && caps.canPressButtons) {
            if (Switches.isOpen(s)) return 2;
            if (switchNear(x, y, z, s)) return 14;
        }
        return breakCost(s, x, y, z);
    }

    /** Gibt es neben dieser Eisentuer einen Knopf oder Hebel? */
    private boolean switchNear(int x, int y, int z, BlockState door) {
        BlockPos lower = Switches.lowerHalf(new BlockPos(x, y, z), door);
        long key = lower.asLong();
        byte cached = switchCache.get(key);
        if (cached != 0) return cached > 0;
        boolean found = false;
        if (!Switches.knownNoSwitch(level, lower)) {
            outer:
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -1; dy <= 2; dy++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockState s = get(lower.getX() + dx, lower.getY() + dy, lower.getZ() + dz);
                        if (s != null && Switches.isSwitch(s)) {
                            found = true;
                            break outer;
                        }
                    }
                }
            }
        }
        switchCache.put(key, (byte) (found ? 1 : -1));
        return found;
    }

    /** Kosten, einen festen Block abzubauen (nie 0), -1 = geht nicht. */
    private int breakCost(BlockState s, int x, int y, int z) {
        if (!caps.canBreak) return -1;
        int f = BlockInfo.flags(s);
        if ((f & BlockInfo.PROOF) != 0 || (f & BlockInfo.PASSABLE) != 0) return -1;
        int t = breakCache.getInt(s);
        if (t == Integer.MIN_VALUE) {
            t = BreakCalc.bestTicks(s, caps.tools, caps.digSpeed);
            breakCache.put(s, t);
        }
        if (t < 0 || t > caps.maxBreakTicks) return -1;
        if (lavaNear(x, y, z)) return -1;
        int extra = 4;
        if ((f & BlockInfo.FALLING) != 0) extra += 8;
        if ((flags(x, y + 1, z) & BlockInfo.FALLING) != 0) extra += 15;
        if ((flags(x, y + 1, z) & BlockInfo.WATER) != 0) extra += 6;
        return t + extra;
    }

    private int breakCostAt(int x, int y, int z) {
        BlockState s = get(x, y, z);
        if (s == null) return -1;
        return breakCost(s, x, y, z);
    }

    /** Wand zum Klettern auf Hoehe y oder y+1 (zum Hochziehen). */
    private Direction climbWall(int x, int y, int z) {
        for (Direction d : HORIZONTAL) {
            int ax = x + d.getStepX(), az = z + d.getStepZ();
            if ((flags(ax, y, az) & BlockInfo.SOLID) != 0 || (flags(ax, y + 1, az) & BlockInfo.SOLID) != 0) return d;
        }
        return null;
    }

    /** Kann sich hier festhalten (Wand auf y-1, y oder y+1). */
    private Direction clingWall(int x, int y, int z) {
        for (Direction d : HORIZONTAL) {
            int ax = x + d.getStepX(), az = z + d.getStepZ();
            for (int dy = -1; dy <= 1; dy++) {
                if ((flags(ax, y + dy, az) & BlockInfo.SOLID) != 0) return d;
            }
        }
        return null;
    }

    /** Sucht senkrecht nach unten eine Landestelle. Liefert die Fusshoehe oder MIN_VALUE. */
    private int findLanding(int x, int fromY, int z) {
        for (int k = 0; k <= caps.maxFall; k++) {
            int yy = fromY - k;
            if (yy < minY) return Integer.MIN_VALUE;
            if (isWater(x, yy, z)) return yy;
            if (!passable(x, yy, z)) return Integer.MIN_VALUE;
            if (floorOk(x, yy - 1, z)) return yy;
            if ((flags(x, yy - 1, z) & BlockInfo.DANGER) != 0) return Integer.MIN_VALUE;
        }
        return Integer.MIN_VALUE;
    }

    private double danger(int x, int y, int z) {
        double d = DangerMemory.cost(level, x, y, z);
        return d * caps.dangerMul;
    }

    private static long[] br(int x1, int y1, int z1, int c1) {
        return c1 > 0 ? new long[]{BlockPos.asLong(x1, y1, z1)} : null;
    }

    private static long[] br(int x1, int y1, int z1, int c1, int x2, int y2, int z2, int c2) {
        if (c1 > 0 && c2 > 0) return new long[]{BlockPos.asLong(x1, y1, z1), BlockPos.asLong(x2, y2, z2)};
        if (c1 > 0) return new long[]{BlockPos.asLong(x1, y1, z1)};
        if (c2 > 0) return new long[]{BlockPos.asLong(x2, y2, z2)};
        return null;
    }

    private static long[] br3(int x1, int y1, int z1, int c1, int x2, int y2, int z2, int c2, int x3, int y3, int z3, int c3) {
        int n = (c1 > 0 ? 1 : 0) + (c2 > 0 ? 1 : 0) + (c3 > 0 ? 1 : 0);
        if (n == 0) return null;
        long[] out = new long[n];
        int i = 0;
        if (c1 > 0) out[i++] = BlockPos.asLong(x1, y1, z1);
        if (c2 > 0) out[i++] = BlockPos.asLong(x2, y2, z2);
        if (c3 > 0) out[i] = BlockPos.asLong(x3, y3, z3);
        return out;
    }

    // ------------------------------------------------------------------ Expansion

    private void expand(Node n) {
        final int x = n.x, y = n.y, z = n.z;
        final boolean inWater = isWater(x, y, z);
        // Der Block, den dieser Schritt unter sich setzt (Saeule/Bruecke), zaehlt schon als Boden:
        // so kann ein ganzer Turm oder eine ganze Bruecke in einem Stueck geplant werden
        final boolean placedFloor = n.place != NONE && n.place == BlockPos.asLong(x, y - 1, z);
        final boolean standing = floorOk(x, y - 1, z) || placedFloor;
        final boolean onLadder = climbable(x, y, z);
        final boolean clinging = caps.canClimb && !standing && !inWater && clingWall(x, y, z) != null;
        final boolean supported = standing || inWater || onLadder;
        final boolean canPlaceMore = caps.canPlace && n.blocks < caps.blocks;

        for (Direction d : HORIZONTAL) {
            final int dx = d.getStepX(), dz = d.getStepZ();
            final int tx = x + dx, tz = z + dz;

            // ---- waagerecht
            int c1 = clearCost(tx, y, tz);
            int c2 = c1 < 0 ? -1 : clearCost(tx, y + 1, tz);
            if (c1 >= 0 && c2 >= 0 && (supported || clinging)) {
                boolean tWater = isWater(tx, y, tz);
                if (floorOk(tx, y - 1, tz) || tWater || climbable(tx, y, tz)) {
                    double cost = WALK + c1 + c2;
                    if (tWater) cost += SWIM_EXTRA + (isWater(tx, y + 1, tz) ? SUBMERGED : 0);
                    add(n, tx, y, tz, MoveType.WALK, cost, br(tx, y + 1, tz, c2, tx, y, tz, c1), NONE, null);
                } else if (supported) {
                    // Luecke: runterfallen
                    int land = findLanding(tx, y - 1, tz);
                    if (land != Integer.MIN_VALUE) {
                        int drop = y - land;
                        boolean water = isWater(tx, land, tz);
                        double cost = WALK + c1 + c2 + drop + (water ? 0 : Math.max(0, drop - caps.maxSafeFall) * FALL_DAMAGE);
                        add(n, tx, land, tz, MoveType.FALL, cost, br(tx, y + 1, tz, c2, tx, y, tz, c1), NONE, null);
                    }
                    // Bruecke bauen
                    if (canPlaceMore && replaceable(tx, y - 1, tz)) {
                        add(n, tx, y, tz, MoveType.BRIDGE, WALK + PLACE + c1 + c2, br(tx, y + 1, tz, c2, tx, y, tz, c1), BlockPos.asLong(tx, y - 1, tz), null);
                    }
                    // Sprint-Sprung ueber die Luecke
                    if (standing && caps.canParkour && c1 == 0 && c2 == 0 && passable(x, y + 2, z) && passable(tx, y + 2, tz)) {
                        for (int gap = 1; gap <= 2; gap++) {
                            boolean ok = true;
                            for (int i = 1; i <= gap; i++) {
                                int gx = x + dx * i, gz = z + dz * i;
                                if (!passable(gx, y, gz) || !passable(gx, y + 1, gz) || !passable(gx, y + 2, gz) || floorOk(gx, y - 1, gz)) {
                                    ok = false;
                                    break;
                                }
                            }
                            if (!ok) break;
                            int lx = x + dx * (gap + 1), lz = z + dz * (gap + 1);
                            if (passable(lx, y, lz) && passable(lx, y + 1, lz) && floorOk(lx, y - 1, lz)) {
                                add(n, lx, y, lz, MoveType.PARKOUR, PARKOUR_COST + gap * 4.0, null, NONE, null);
                                break;
                            }
                        }
                    }
                }
            }

            if (standing) {
                // ---- eine Stufe hoch (springen), notfalls Stufe bauen
                int ch = clearCost(x, y + 2, z);
                if (ch >= 0) {
                    int a1 = clearCost(tx, y + 1, tz);
                    int a2 = a1 < 0 ? -1 : clearCost(tx, y + 2, tz);
                    if (a1 >= 0 && a2 >= 0) {
                        if (floorOk(tx, y, tz)) {
                            add(n, tx, y + 1, tz, MoveType.ASCEND, ASCEND_COST + ch + a1 + a2,
                                    br3(x, y + 2, z, ch, tx, y + 2, tz, a2, tx, y + 1, tz, a1), NONE, null);
                        } else if (canPlaceMore && replaceable(tx, y, tz) && !isWater(tx, y, tz)) {
                            add(n, tx, y + 1, tz, MoveType.ASCEND, ASCEND_COST + PLACE + ch + a1 + a2,
                                    br3(x, y + 2, z, ch, tx, y + 2, tz, a2, tx, y + 1, tz, a1), BlockPos.asLong(tx, y, tz), null);
                        }
                    }
                }
                // ---- Treppe nach unten graben
                int d0 = clearCost(tx, y + 1, tz);
                int d1 = d0 < 0 ? -1 : clearCost(tx, y, tz);
                if (d0 >= 0 && d1 >= 0 && !passable(tx, y - 1, tz) && !isWater(tx, y - 1, tz) && floorOk(tx, y - 2, tz)) {
                    int d2 = breakCostAt(tx, y - 1, tz);
                    if (d2 > 0) {
                        add(n, tx, y - 1, tz, MoveType.DESCEND, DESCEND_COST + d0 + d1 + d2,
                                br3(tx, y + 1, tz, d0, tx, y, tz, d1, tx, y - 1, tz, d2), NONE, null);
                    }
                }
            }
        }

        // ---- senkrecht
        if (standing && !inWater) {
            // Saeule bauen (springen + Block unter sich setzen)
            if (canPlaceMore) {
                int ch = clearCost(x, y + 2, z);
                if (ch >= 0) {
                    add(n, x, y + 1, z, MoveType.PILLAR, PILLAR_COST + PLACE + ch, br(x, y + 2, z, ch), BlockPos.asLong(x, y, z), null);
                }
            }
            // Senkrecht nach unten graben
            int fc = breakCostAt(x, y - 1, z);
            if (fc > 0) {
                if (floorOk(x, y - 2, z) || isWater(x, y - 2, z)) {
                    add(n, x, y - 1, z, MoveType.DIG_DOWN, DIG_DOWN_COST + fc, br(x, y - 1, z, fc), NONE, null);
                } else if (passable(x, y - 2, z)) {
                    int land = findLanding(x, y - 2, z);
                    if (land != Integer.MIN_VALUE) {
                        int drop = (y - 1) - land;
                        double cost = DIG_DOWN_COST + fc + drop + Math.max(0, drop - caps.maxSafeFall) * FALL_DAMAGE;
                        add(n, x, land, z, MoveType.DIG_DOWN, cost, br(x, y - 1, z, fc), NONE, null);
                    }
                }
            }
        }

        // Klettern
        if (onLadder || (caps.canClimb && (standing || clinging))) {
            Direction wall = climbWall(x, y, z);
            if (onLadder || wall != null) {
                int ch = clearCost(x, y + 2, z);
                if (ch >= 0) {
                    add(n, x, y + 1, z, MoveType.CLIMB_UP, (onLadder ? 5.0 : caps.climbCost) + ch, br(x, y + 2, z, ch), NONE, wall);
                }
            }
        }
        if ((clinging || onLadder) && passable(x, y - 1, z)) {
            add(n, x, y - 1, z, MoveType.CLIMB_DOWN, CLIMB_DOWN_COST, null, NONE, clingWall(x, y, z));
        }

        // Schwimmen
        if (inWater) {
            int up = clearCost(x, y + 1, z);
            if (up == 0 && passable(x, y + 2, z)) {
                add(n, x, y + 1, z, MoveType.SWIM, 6.0 + (isWater(x, y + 2, z) ? SUBMERGED : 0), null, NONE, null);
            }
            if (isWater(x, y - 1, z)) {
                add(n, x, y - 1, z, MoveType.SWIM, 6.0 + SUBMERGED, null, NONE, null);
            }
        }
    }

    private void add(Node from, int x, int y, int z, MoveType type, double cost, long[] breaks, long place, Direction wall) {
        if (y < minY || y > maxY) return;
        if (Math.abs(x - originX) > RANGE || Math.abs(z - originZ) > RANGE) return;
        double g = from.g + cost + danger(x, y, z);
        long key = BlockPos.asLong(x, y, z);
        Node m = nodes.get(key);
        if (m == null) {
            m = new Node(x, y, z);
            m.h = goal.h(x, y, z);
            nodes.put(key, m);
        } else if (m.closed || g >= m.g - 1e-6) {
            return;
        }
        m.g = g;
        m.parent = from;
        m.move = type;
        m.breaks = breaks;
        m.place = place;
        m.wall = wall;
        m.blocks = from.blocks + (place != NONE ? 1 : 0);
        m.breakCount = from.breakCount + (breaks == null ? 0 : breaks.length);
        open.add(new Entry(m, g + m.h * WEIGHT));
    }
}
