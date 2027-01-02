package team.useless.therift.dimension.reef;

import team.useless.therift.dimension.content.ParticleContent;
import team.useless.therift.dimension.content.ReefDungeonContent;
import team.useless.therift.dimension.content.ReefDungeonContent.GearBlock;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.entity.TornCog;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What the arena of the Lagoon Hermit shares with the rest of the dungeon (the team, 2 January 2027): the wheels that hold the four
 * water gates shut, set into the stone above each bronze mouth, which he tears off to bring the water back, and a cracked wall under each mouth, the only ones
 * that stun him when he rolls. Nothing here is saved: the
 * arena is whole again at each fight.
 */
public final class ReefTide {
    /**
     * Axles: gate, place along it (to the right of whoever looks at it), height, radius. Each gate has its own train, from left to right: two small wheels
     * around a large one, or a small one between two medium ones. Neighbours touch.
     */
    static final int[][] PARTS = {{0, -4, 12, 1}, {0, 0, 12, 3}, {0, 4, 12, 1}, {1, -3, 12, 2}, {1, 0, 12, 1}, {1, 3, 12, 2},
            {2, -4, 12, 1}, {2, 0, 12, 3}, {2, 4, 12, 1}, {3, -3, 12, 2}, {3, 0, 12, 1}, {3, 3, 12, 2}};
    /** Wheels of a gate; most he can tear off. */
    static final int EACH = 3, MOST = 7;
    /** Half-width of a cracked wall, plus what the ball overlaps. */
    private static final double WEAK = 5;

    private static final class Tide {
        /** Bare axles, one bit each. */
        int bare;
        /** Broken walls, oldest first. */
        final List<Integer> broken = new ArrayList<>();
    }

    private static final Map<ReefSite, Tide> TIDES = new HashMap<>();

    private ReefTide() {
    }

    static void clear() {
        TIDES.clear();
    }

    private static Tide of(ReefSite site) {
        return TIDES.computeIfAbsent(site, s -> new Tide());
    }

    /** Cell of a water gate; {@code e}: 0 the face of the wall, -1 the plane of the wheels, -2 and less in front. */
    static BlockPos at(int gate, int s, int h, int e) {
        final int mx = ReefDungeon.MOUTHS[gate][0], mz = ReefDungeon.MOUTHS[gate][1];
        final boolean alongZ = Math.abs(mx) > Math.abs(mz);
        final int dx = alongZ ? Integer.signum(mx) : 0, dz = alongZ ? 0 : Integer.signum(mz);
        return new BlockPos(ReefDungeon.AX + mx + dx * e - dz * s, ReefDungeon.AY + h, ReefDungeon.AZ + mz + dz * e + dx * s);
    }

    /** Cell of the plane of the wheels that one of them needs. */
    static boolean isOpen(int gate, int s, int h) {
        for (int[] part : PARTS) {
            if (part[0] == gate && Math.hypot(Math.max(0, Math.abs(part[1] - s) - 0.5), Math.max(0, Math.abs(part[2] - h) - 0.5)) < part[3] + 0.2) {
                return true;
            }
        }
        return false;
    }

    static BlockState axle(int[] part) {
        final int mx = ReefDungeon.MOUTHS[part[0]][0], mz = ReefDungeon.MOUTHS[part[0]][1];
        final Direction in = Math.abs(mx) > Math.abs(mz) ? mx > 0 ? Direction.WEST : Direction.EAST : mz > 0 ? Direction.NORTH : Direction.SOUTH;
        return ReefDungeonContent.GEAR.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in).setValue(GearBlock.SIZE, part[3]).setValue(GearBlock.SPIN, 0);
    }

    private static BlockPos axle(ReefSite site, int i) {
        return site.toWorld(at(PARTS[i][0], PARTS[i][1], PARTS[i][2], -1));
    }

    /** False in an arena built before the water gates: no great tide, and every wall stuns. */
    public static boolean isBuilt(ServerLevel level, ReefSite site) {
        return level.getBlockState(axle(site, 0)).is(ReefDungeonContent.GEAR.get());
    }

    /** Gate nearest to this point. */
    public static int gate(ReefSite site, Vec3 from) {
        int best = 0;
        for (int i = 1; i < 4; i++) {
            if (foot(site, i).distanceToSqr(from) < foot(site, best).distanceToSqr(from)) {
                best = i;
            }
        }
        return best;
    }

    private static Vec3 point(ReefSite site, BlockPos p) {
        return site.point(p.getX(), p.getY(), p.getZ());
    }

    /** Where the Hermit stands to shake a gate, and where he looks. */
    public static Vec3 foot(ReefSite site, int gate) {
        return point(site, at(gate, 0, 1, -8));
    }

    public static Vec3 middle(ReefSite site, int gate) {
        return point(site, at(gate, 0, 6, -1));
    }

    // --- The water gates ---

    public static boolean isWhole(ReefSite site) {
        return of(site).bare == 0;
    }

    /** Wheels still to put back. */
    public static int missing(ReefSite site) {
        return Integer.bitCount(of(site).bare);
    }

    /** What turns: in each gate, from the left wheel to the first bare axle. */
    static void refresh(ServerLevel level, ReefSite site) {
        if (!level.isLoaded(axle(site, 0)) || !isBuilt(level, site)) {
            return;
        }
        final int bare = of(site).bare;
        boolean driven = true;
        float phase = 0;
        for (int i = 0; i < PARTS.length; i++) {
            final int[] part = PARTS[i];
            if (i % EACH == 0) {
                driven = true;
                phase = 0;
            } else { // teeth in the gaps of the previous one, as in ReefTemple.train; all the axles of a gate are level
                phase = (float) ((180 - (double) PARTS[i - 1][3] / part[3] * phase + 180.0 / (8 * part[3])) % 360);
            }
            final boolean off = (bare >> i & 1) != 0;
            driven &= !off;
            ReefTemple.show(level, axle(site, i), off ? 0 : part[3], driven ? 1 + i % EACH % 2 : 0, phase);
        }
        for (int gate = 0; gate < 4; gate++) {
            pour(level, site, gate, (bare >> gate * EACH & (1 << EACH) - 1) != 0);
        }
    }

    /** A gate that lacks a wheel lets its water through: a waterfall in front of the grille, down to the surface. */
    private static void pour(ServerLevel level, ReefSite site, int gate, boolean open) {
        for (int s = -2; s <= 2; s++) {
            for (int h = 1; h <= 7; h++) {
                final BlockPos pos = site.toWorld(at(gate, s, h, -1));
                final BlockState is = level.getBlockState(pos);
                if (open ? is.isAir() : is == ReefDungeon.falling()) {
                    final boolean under = level.getBlockState(site.toWorld(at(gate, s, h, -2))) == ReefDungeon.water();
                    level.setBlock(pos, open ? ReefDungeon.falling() : under ? ReefDungeon.water() : Blocks.AIR.defaultBlockState(), ReefWorks.QUIET);
                }
            }
        }
    }

    /** He shakes a gate: {@code count} wheels burst out, one per gate in turn, his own first. */
    public static void tear(ServerLevel level, ReefSite site, int count, int first) {
        final Tide tide = of(site);
        final RandomSource dice = level.random;
        final List<Vec3> spots = new ArrayList<>();
        for (int n = 0; n < Math.clamp(count, 1, MOST); n++) {
            final int gate = (first + n) % 4;
            int i;
            do {
                i = gate * EACH + dice.nextInt(EACH);
            } while ((tide.bare >> i & 1) != 0);
            tide.bare |= 1 << i;
            final int[] part = PARTS[i];
            final Vec3 from = Vec3.atCenterOf(site.toWorld(at(gate, part[1], part[2], -2))), to = spot(site, spots, dice);
            spots.add(to);
            TornCog.launch(level, part[3], from, to);
            level.sendParticles(ParticleTypes.CRIT, from.x, from.y, from.z, 24, 0.9, 0.9, 0.9, 0.3);
            ReefWorks.play(level, BlockPos.containing(from), SoundContent.GUARDIAN_SHIELD_BREAK.get(), 4f, 0.6f);
        }
        refresh(level, site);
        ReefWorks.play(level, BlockPos.containing(middle(site, first)), SoundContent.LAKE_DRAIN.get(), 4f, 0.6f);
    }

    /** Hit by the Hermit during the tide: the wheel this player carries flies back towards the middle. */
    public static void knock(ServerLevel level, ReefSite site, Player player) {
        for (TornCog cog : cogs(level, site)) {
            if (cog.isCarriedBy(player)) {
                final Vec3 in = ReefArena.center(site, false).subtract(player.position()).multiply(1, 0, 1);
                final double far = Math.max(7, in.length() - 9); // from the middle, and never under his shell
                final Vec3 best = spot(site, List.of(), level.random), out = in.length() < 1 ? null : ReefArena.center(site, false).subtract(in.normalize().scale(far));
                cog.knock(level, out == null || blocked(site, out) ? best : out);
            }
        }
    }

    public static boolean carries(ServerLevel level, ReefSite site, Player player) {
        return cogs(level, site).stream().anyMatch(c -> c.isCarriedBy(player));
    }

    private static boolean blocked(ReefSite site, Vec3 at) {
        return ReefArena.covers(site, false).stream().anyMatch(b -> Math.hypot(b.x - at.x, b.z - at.z) < 5.5) || ReefArena.emptyShells(site).stream().anyMatch(b -> Math.hypot(b.x - at.x, b.z - at.z) < 5.5);
    }

    /** Landing place: on bare floor, away from the middle and from the other wheels. */
    private static Vec3 spot(ReefSite site, List<Vec3> taken, RandomSource dice) {
        final List<Vec3> blocks = new ArrayList<>(ReefArena.covers(site, false));
        blocks.addAll(ReefArena.emptyShells(site));
        Vec3 best = ReefArena.center(site, false).add(14, 0, 0);
        double most = -1;
        for (int k = 0; k < 60; k++) {
            final double a = dice.nextDouble() * Math.PI * 2, r = 11 + dice.nextDouble() * 18;
            final double x = Math.cos(a) * r, z = Math.sin(a) * r;
            final Vec3 at = site.point((int) Math.round(ReefDungeon.AX + x), ReefDungeon.AY + 1, (int) Math.round(ReefDungeon.AZ + z));
            if (blocks.stream().anyMatch(b -> b.distanceToSqr(at) < 5.5 * 5.5)) {
                continue;
            }
            final double gap = Math.min(12, taken.stream().mapToDouble(at::distanceTo).min().orElse(12));
            if (gap > most) {
                most = gap;
                best = at;
            }
        }
        return best;
    }

    /** True if the click was for a water gate; {@code p}: an axle, or the wall around the wheels. */
    static boolean use(ServerLevel level, ReefSite site, BlockPos p, boolean main, ServerPlayer player) {
        int axle = -1, wheel = -1;
        double near = 2.5;
        for (int i = 0; i < PARTS.length; i++) {
            final BlockPos at = at(PARTS[i][0], PARTS[i][1], PARTS[i][2], -1);
            final double far = Math.sqrt(at.distSqr(p));
            if (far < 4.3) {
                wheel = i;
            }
            if ((of(site).bare >> i & 1) != 0 && far < near) {
                near = far;
                axle = i;
            }
        }
        if (wheel < 0 || p.getY() < ReefDungeon.AY + 9 || !isBuilt(level, site)) {
            return false;
        }
        final TornCog cog = cogs(level, site).stream().filter(c -> c.isCarriedBy(player)).findFirst().orElse(null);
        if (cog == null) {
            return level.getBlockState(site.toWorld(p)).is(ReefDungeonContent.GEAR.get());
        }
        if (!main) {
            return true;
        }
        final Tide tide = of(site);
        final BlockPos pos = site.toWorld(p);
        if (axle < 0 || PARTS[axle][3] != cog.size()) { // it does not hold
            ReefWorks.play(level, pos, SoundContent.PUZZLE_WRONG.get(), 1f, axle < 0 ? 1.2f : 0.9f);
            return true;
        }
        cog.discard();
        tide.bare &= ~(1 << axle);
        refresh(level, site);
        final Vec3 at = Vec3.atCenterOf(axle(site, axle));
        ReefWorks.play(level, pos, SoundContent.PUZZLE_TURN.get(), 3f, 0.9f);
        ReefWorks.play(level, pos, SoundContent.PUZZLE_NOTE_1.get(), 3f, 1.5f - 0.15f * missing(site));
        level.sendParticles(ParticleContent.RIFT_DROP.get(), at.x, at.y, at.z, 30, 0.9, 0.9, 0.9, 0.2);
        return true;
    }

    private static List<TornCog> cogs(ServerLevel level, ReefSite site) {
        final Vec3 center = ReefArena.center(site, false);
        return level.getEntitiesOfClass(TornCog.class, new AABB(center, center).inflate(ReefDungeon.AR + 6, 40, ReefDungeon.AR + 6));
    }

    /** End of the tide, in time or not: every wheel is back on its axle. */
    public static void mend(ServerLevel level, ReefSite site) {
        for (TornCog cog : cogs(level, site)) {
            level.sendParticles(ParticleTypes.POOF, cog.getX(), cog.getY() + 0.5, cog.getZ(), 10, 0.5, 0.4, 0.5, 0.03);
            cog.discard();
        }
        of(site).bare = 0;
        refresh(level, site);
    }

    // --- The cracked walls ---

    static boolean isBroken(ReefSite site, int i) {
        final Tide tide = TIDES.get(site);
        return tide != null && tide.broken.contains(i);
    }

    /** Number of the sound cracked wall struck at this point, or -1. */
    public static int weak(ReefSite site, Vec3 at) {
        final Vec3 p = site.local(at);
        final double x = p.x - ReefDungeon.AX, z = p.z - ReefDungeon.AZ;
        for (int i = 0; i < 4; i++) {
            final int mx = ReefDungeon.MOUTHS[i][0], mz = ReefDungeon.MOUTHS[i][1];
            final boolean alongZ = Math.abs(mx) > Math.abs(mz);
            final double out = alongZ ? x * Integer.signum(mx) : z * Integer.signum(mz), side = alongZ ? z - mz : x - mx;
            if (out > 30 && Math.abs(side) <= WEAK && !isBroken(site, i)) {
                return i;
            }
        }
        return -1;
    }

    /** The ball goes through: the water of the mouth pours out. A fourth hole closes the oldest one, so that one wall always remains. */
    public static void crush(ServerLevel level, ReefSite site, int i, Vec3 way) {
        final ReefPlan plan = ReefDungeon.plan(site);
        final Tide tide = of(site);
        final List<ReefMoves.Piece> pieces = new ArrayList<>();
        final double floor = ReefDungeon.AY + 1;
        final Vec3 side = new Vec3(-way.z, 0, way.x);
        final List<BlockPos> cells = plan.gate(ReefDungeon.CRACK + i);
        for (BlockPos p : cells) {
            final BlockPos pos = site.toWorld(p);
            pieces.add(ReefLessons.thrown(level.getBlockState(pos), Vec3.atBottomCenterOf(pos), way.scale(-2 - level.random.nextDouble() * 5).add(side.scale(level.random.nextDouble() * 6 - 3)), floor, level.random));
        }
        tide.broken.add(i);
        ReefWorks.gate(level, site, ReefDungeon.CRACK + i);
        final BlockPos pos = site.toWorld(cells.get(cells.size() / 2));
        ReefMoves.scatter(level, site, pieces, Vec3.atCenterOf(pos).subtract(way.scale(3)), 22);
        ReefWorks.play(level, pos, SoundContent.DUNGEON_DOOR_OPEN.get(), 4f, 0.6f);
        ReefWorks.play(level, pos, SoundContent.LAKE_DRAIN.get(), 4f, 1.2f);
        if (tide.broken.size() == 4) {
            final int oldest = tide.broken.removeFirst();
            ReefWorks.gate(level, site, ReefDungeon.CRACK + oldest);
        }
    }

    // --- Before and after a fight ---

    static void reset(ServerLevel level, ReefSite site) {
        mend(level, site);
        of(site).broken.clear();
        for (int i = 0; i < 4; i++) {
            ReefWorks.gate(level, site, ReefDungeon.CRACK + i);
        }
    }
}
