package team.useless.therift.dimension.ritual;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.loot.LootTable;
import team.useless.therift.TheRift;
import team.useless.therift.dimension.content.DecoContent;

/**
 * Small ruined temple of the outer End islands, around the altar of the ritual (asked by the team, 2 January 2027): a round floor, five ribs that curve
 * above it like fingers, some of them broken, and the four pillars, two of them damaged. What is missing is in the chest. Settings and rarity:
 * {@code tools/make_ritual.py}.
 */
public final class AltarRuinStructure extends Structure {
    public static final MapCodec<AltarRuinStructure> CODEC = simpleCodec(AltarRuinStructure::new);
    private static final int RADIUS = 8, TOP = 16, DEEP = 14;
    /** Slope accepted under the floor (blocks). */
    private static final int SLOPE = 4;
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, TheRift.id("chests/altar_ruin"));

    public AltarRuinStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return RitualContent.RUIN.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        final ChunkPos chunk = context.chunkPos();
        final int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        if (!context.validBiome().test(context.biomeSource().getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(64), QuartPos.fromBlock(z),
                context.randomState().sampler()))) {
            return Optional.empty();
        }
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -RADIUS; dx <= RADIUS; dx += RADIUS) {
            for (int dz = -RADIUS; dz <= RADIUS; dz += RADIUS) {
                final int y = context.chunkGenerator().getBaseHeight(x + dx, z + dz, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        if (low <= context.heightAccessor().getMinBuildHeight() + 20 || high - low > SLOPE) {
            return Optional.empty();
        }
        // the floor at the level of the highest ground: nothing has to be dug, the foundations go down
        final BlockPos origin = new BlockPos(x, high - 1, z);
        final long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(origin, builder -> builder.addPiece(new Piece(origin, seed))));
    }

    /** The whole ruin, drawn from its seed; each chunk places its share. */
    public static final class Piece extends StructurePiece {
        private final BlockPos origin;
        private final long seed;
        private Map<BlockPos, BlockState> plan;
        private BlockPos chest;

        Piece(BlockPos origin, long seed) {
            super(RitualContent.RUIN_PIECE.get(), 0, new BoundingBox(origin.getX() - RADIUS - 1, origin.getY() - DEEP, origin.getZ() - RADIUS - 1,
                    origin.getX() + RADIUS + 1, origin.getY() + TOP, origin.getZ() + RADIUS + 1));
            this.origin = origin;
            this.seed = seed;
        }

        public Piece(CompoundTag tag) {
            super(RitualContent.RUIN_PIECE.get(), tag);
            origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
            seed = tag.getLong("Seed");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("OX", origin.getX());
            tag.putInt("OY", origin.getY());
            tag.putInt("OZ", origin.getZ());
            tag.putLong("Seed", seed);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            if (plan == null) {
                draw();
            }
            final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = -RADIUS; x <= RADIUS; x++) {
                for (int z = -RADIUS; z <= RADIUS; z++) {
                    if (!box.isInside(pos.setWithOffset(origin, x, 0, z)) || x * x + z * z > (RADIUS - 0.4) * (RADIUS - 0.4)) {
                        continue;
                    }
                    // chorus plants and terrain above the floor
                    for (int y = 1; y <= 10; y++) {
                        pos.setWithOffset(origin, x, y, z);
                        if (!plan.containsKey(pos) && !level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                        }
                    }
                    if (!plan.containsKey(pos.setWithOffset(origin, x, 0, z))) {
                        continue;
                    }
                    for (int y = -1; y > -DEEP; y--) {
                        pos.setWithOffset(origin, x, y, z);
                        if (!level.getBlockState(pos).canBeReplaced()) {
                            break;
                        }
                        // the rim wears away as it goes down
                        if (y < -3 && x * x + z * z > 36 && (x * 31 + z * 17 + y * 7 & 3) == 0) {
                            break;
                        }
                        level.setBlock(pos, (x * 7 + z * 13 + y * 5 & 7) < 2 ? Blocks.END_STONE_BRICKS.defaultBlockState() : Blocks.END_STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
            }
            plan.forEach((at, state) -> {
                if (box.isInside(at)) {
                    level.setBlock(at, state, Block.UPDATE_CLIENTS);
                    if (at.equals(chest)) {
                        RandomizableContainer.setBlockEntityLootTable(level, RandomSource.create(seed), at, LOOT);
                    }
                }
            });
        }

        // --- drawing, entrance towards the south (+z), then turned ---------------------------------------------------

        private Rotation turn;

        private void put(int x, int y, int z, BlockState state) {
            plan.put(origin.offset(new BlockPos(x, y, z).rotate(turn)), state.rotate(turn));
        }

        private void draw() {
            plan = new HashMap<>();
            final RandomSource random = RandomSource.create(seed);
            turn = Rotation.getRandom(random);
            final BlockState brick = Blocks.END_STONE_BRICKS.defaultBlockState(), purpur = Blocks.PURPUR_BLOCK.defaultBlockState(),
                    rift = DecoContent.RIFTSTONE_BRICKS.get().defaultBlockState(), veined = DecoContent.VEINED_RIFTSTONE_BRICKS.get().defaultBlockState();
            // round floor, gnawed at its rim, and a ring of purpur
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) {
                    final double r = Math.sqrt(x * x + z * z);
                    if (r > 7.5 || r > 6.6 && random.nextInt(4) == 0) {
                        continue;
                    }
                    put(x, 0, z, r > 5.4 && r <= 6.4 ? purpur : random.nextInt(9) == 0 ? Blocks.END_STONE.defaultBlockState() : brick);
                    if (r > 6.4 && random.nextInt(6) == 0) {
                        put(x, 1, z, Blocks.END_STONE_BRICK_SLAB.defaultBlockState());
                    }
                }
            }
            // the dais: stones of another world, one step up
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    if (Math.abs(x) == 4 && Math.abs(z) == 4) {
                        put(x, 1, z, Blocks.PURPUR_SLAB.defaultBlockState());
                        continue;
                    }
                    final boolean edge = Math.abs(x) == 4 || Math.abs(z) == 4;
                    if (edge && (Math.abs(x) < 2 || Math.abs(z) < 2)) {
                        final Direction up = Math.abs(x) == 4 ? x > 0 ? Direction.WEST : Direction.EAST : z > 0 ? Direction.NORTH : Direction.SOUTH;
                        put(x, 1, z, Blocks.PURPUR_STAIRS.defaultBlockState().setValue(StairBlock.FACING, up));
                    } else {
                        put(x, 1, z, edge ? purpur : random.nextInt(5) == 0 ? veined : rift);
                    }
                }
            }
            put(0, 2, 0, RitualContent.ALTAR.get().defaultBlockState());
            // two whole pillars, and two that time has gnawed
            final int whole = random.nextInt(4);
            final int[][] corners = {{-3, -3}, {3, -3}, {3, 3}, {-3, 3}};
            for (int i = 0; i < 4; i++) {
                final int x = corners[i][0], z = corners[i][1];
                if (i == whole || i == (whole + 2) % 4) {
                    put(x, 2, z, Blocks.CRYING_OBSIDIAN.defaultBlockState());
                    put(x, 3, z, Blocks.CRYING_OBSIDIAN.defaultBlockState());
                    put(x, 4, z, Blocks.PURPLE_CANDLE.defaultBlockState());
                } else if (i == (whole + 1) % 4) {
                    put(x, 2, z, Blocks.CRYING_OBSIDIAN.defaultBlockState());
                }
            }
            // five ribs, like fingers, closing above the altar; the middle one is always whole
            final boolean[] broken = new boolean[5];
            broken[random.nextBoolean() ? 0 : 4] = true;
            broken[random.nextBoolean() ? 1 : 3] = random.nextBoolean();
            for (int i = 0; i < 5; i++) {
                rib(Math.PI + i * Math.PI / 4, broken[i] ? 3 + random.nextInt(4) : 100, i == 2 ? 1.12 : i == 0 || i == 4 ? 0.85 : 1, random);
            }
            chest = null;
            put(0, 1, -5, Blocks.CHEST.defaultBlockState());
            chest = origin.offset(new BlockPos(0, 1, -5).rotate(turn));
            plan.put(chest, Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, turn.rotate(Direction.SOUTH)));
        }

        /** @param angle around the altar; {@code stop}: height where it is broken */
        private void rib(double angle, int stop, double size, RandomSource random) {
            final BlockState claw = DecoContent.RIFT_CRYSTAL_BLOCK.get().defaultBlockState();
            final double ux = Math.cos(angle), uz = Math.sin(angle);
            final int steps = 60;
            for (int k = 0; k <= steps; k++) {
                final double t = k / (double) steps;
                // an arc, as straight as a finger at first
                final double bend = t * 1.35, y = 1 + 11 * size * Math.sin(bend), out = 6.8 - 5.2 * size * (1 - Math.cos(bend)), thick = 1.15 - 0.85 * t;
                if (y > stop) {
                    for (int n = 0; n < 2; n++) {
                        final int fx = (int) Math.round(ux * (5.4 - n)) + random.nextInt(2), fz = (int) Math.round(uz * (5.4 - n)) + random.nextInt(2);
                        if (Math.abs(fx) > 4 || Math.abs(fz) > 4) {
                            plan.putIfAbsent(origin.offset(new BlockPos(fx, 1, fz).rotate(turn)), Blocks.PURPUR_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.BOTTOM));
                        }
                    }
                    return;
                }
                final BlockState state = t > 0.8 ? claw : ((int) y) % 4 == 0 ? Blocks.PURPUR_BLOCK.defaultBlockState() : Blocks.END_STONE_BRICKS.defaultBlockState();
                final double cx = ux * out, cz = uz * out;
                for (int x = (int) Math.floor(cx - thick); x <= Math.ceil(cx + thick); x++) {
                    for (int z = (int) Math.floor(cz - thick); z <= Math.ceil(cz + thick); z++) {
                        if (Math.hypot(x - cx, z - cz) <= Math.max(0.72, thick)) {
                            put(x, (int) Math.round(y), z, state);
                        }
                    }
                }
            }
        }
    }
}
