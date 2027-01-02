package team.useless.therift.dimension.ritual;

import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import team.useless.therift.TheRift;
import team.useless.therift.dimension.DimensionConfig;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.network.NoticePayload;
import team.useless.therift.dimension.rift.NaturalRiftEntity;
import team.useless.therift.dimension.rift.NaturalRifts;
import team.useless.therift.dimension.world.RiftWorld;

/**
 * The ritual: once the End dragon is beaten, a rift core given to the hand, between four pillars of crying obsidian each bearing a lit candle. The
 * candles go out, the hand closes, and a rift takes those who are near ({@link NaturalRiftEntity#openRitual}).
 */
public final class BeckoningAltarBlockEntity extends BlockEntity {
    /** What the hand is doing, and for how long (ticks; -1: until something happens). */
    public enum Stage {
        SLEEP(-1), WAKE(52), REST(-1), TAKE(70), HOLD(-1), RELEASE(36);

        final int ticks;

        Stage(int ticks) {
            this.ticks = ticks;
        }
    }

    /** Distance of the pillars, on both axes, and height of the obsidian. */
    static final int REACH = 3, PILLAR = 2;
    /** The candles go out one after the other. */
    private static final int FIRST_CANDLE = 12, CANDLE_STEP = 14;
    /** Bottom of the rift above the base of the altar: the closed hand stays below. */
    private static final double RIFT_FLOOR = 2.6;
    private static final int RIFT_TICKS = 30 * 20, RIFT_PULL = 10;
    private static final Vector3f PURPLE = new Vector3f(0.7f, 0.3f, 1);

    private Stage stage = Stage.SLEEP;
    /** World time at which the stage began, and of the last refusal. */
    private long since, refused = Long.MIN_VALUE / 2;
    /** Who made the offering: the rift opens facing them. */
    @Nullable
    private UUID giver;
    @Nullable
    private NaturalRiftEntity rift;

    public BeckoningAltarBlockEntity(BlockPos pos, BlockState state) {
        super(RitualContent.ALTAR_BE.get(), pos, state);
    }

    public Stage stage() {
        return stage;
    }

    /** Seconds since the start of the stage. */
    public float seconds(float partial) {
        return level == null ? 0 : Math.max(0, level.getGameTime() - since + partial) / 20;
    }

    public float sinceRefusal(float partial) {
        return level == null ? 1000 : (level.getGameTime() - refused + partial) / 20;
    }

    static BlockPos[] pillars(BlockPos altar) {
        return new BlockPos[]{altar.offset(-REACH, 0, -REACH), altar.offset(REACH, 0, -REACH), altar.offset(REACH, 0, REACH), altar.offset(-REACH, 0, REACH)};
    }

    private static boolean awake(ServerLevel level) {
        return DimensionConfig.RITUAL_ENABLED.get() && NaturalRifts.dragonDefeated(level.getServer());
    }

    // --- offering ----------------------------------------------------------------------------------------------------

    /**
     * The player touches the hand, with a rift core or not. What is missing shows by itself: outline of the blocks, flame above a candle.
     * @return true if the core is taken
     */
    boolean offer(ServerPlayer player, boolean core) {
        final ServerLevel level = player.serverLevel();
        if (stage == Stage.TAKE || stage == Stage.HOLD || stage == Stage.RELEASE || stage == Stage.WAKE) {
            return false;
        }
        if (stage == Stage.SLEEP || !awake(level)) {
            NoticePayload.show(player, "ritual.asleep");
            level.playSound(null, worldPosition, SoundContent.PUZZLE_WRONG.get(), SoundSource.BLOCKS, 0.7f, 0.6f);
            return false;
        }
        final Vec3 top = Vec3.atBottomCenterOf(worldPosition).add(0, RIFT_FLOOR, 0);
        if (RiftWorld.isRift(level) || TheRift.worldPosition.apply(level, top).distanceToSqr(top) > 1) {
            return refuse(player, "ritual.elsewhere");
        }
        if (!level.noCollision(AABB.ofSize(top.add(0, NaturalRiftEntity.HEIGHT / 2 + 0.2, 0), 2.6, NaturalRiftEntity.HEIGHT, 2.6))) {
            return refuse(player, "ritual.covered");
        }
        if (!circle(level, player)) {
            return refuse(player, null);
        }
        if (!core) {
            return refuse(player, "ritual.empty");
        }
        giver = player.getUUID();
        set(Stage.TAKE);
        level.playSound(null, worldPosition, SoundContent.RIFT_WARNING.get(), SoundSource.BLOCKS, 1.5f, 0.6f);
        level.playSound(null, worldPosition, SoundEvents.SCULK_CLICKING, SoundSource.BLOCKS, 1, 0.5f);
        TheRift.LOGGER.info("Rituel commence en {} par {}", worldPosition.toShortString(), player.getScoreboardName());
        return true;
    }

    private boolean refuse(ServerPlayer player, @Nullable String why) {
        refused = player.serverLevel().getGameTime();
        sync();
        player.serverLevel().playSound(null, worldPosition, SoundEvents.DEEPSLATE_HIT, SoundSource.BLOCKS, 1, 0.6f);
        if (why != null) {
            NoticePayload.show(player, why);
        }
        return false;
    }

    /** The four pillars and their lit candles; otherwise shows the player what is missing. */
    private boolean circle(ServerLevel level, ServerPlayer player) {
        boolean whole = true;
        for (BlockPos foot : pillars(worldPosition)) {
            boolean standing = true;
            for (int y = 0; y < PILLAR; y++) {
                if (!level.getBlockState(foot.above(y)).is(Blocks.CRYING_OBSIDIAN)) {
                    show(level, player, foot.above(y), Blocks.CRYING_OBSIDIAN.defaultBlockState());
                    standing = false;
                }
            }
            final BlockPos top = foot.above(PILLAR);
            final BlockState candle = level.getBlockState(top);
            if (!candle.is(BlockTags.CANDLES)) {
                show(level, player, top, Blocks.PURPLE_CANDLE.defaultBlockState());
                whole = false;
            } else if (!candle.getValue(CandleBlock.LIT)) {
                level.sendParticles(player, ParticleTypes.SOUL_FIRE_FLAME, true, top.getX() + 0.5, top.getY() + 0.8, top.getZ() + 0.5, 12, 0.05, 0.15, 0.05, 0.005);
                whole = false;
            }
            whole &= standing;
        }
        return whole;
    }

    private static void show(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        level.sendParticles(player, new BlockParticleOption(ParticleTypes.BLOCK_MARKER, state), true, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
    }

    // --- course ------------------------------------------------------------------------------------------------------

    static void serverTick(Level world, BlockPos pos, BlockState state, BeckoningAltarBlockEntity altar) {
        final ServerLevel level = (ServerLevel) world;
        final int age = (int) Math.min(Integer.MAX_VALUE, level.getGameTime() - altar.since);
        switch (altar.stage) {
            case SLEEP, REST -> {
                if (level.getGameTime() % 20 == 0 && awake(level) == (altar.stage == Stage.SLEEP)) {
                    altar.set(altar.stage == Stage.SLEEP ? Stage.WAKE : Stage.SLEEP);
                }
            }
            case TAKE -> altar.take(level, age);
            case HOLD -> {
                if (altar.rift == null || !altar.rift.isOpen()) {
                    altar.rift = null;
                    altar.set(Stage.RELEASE);
                }
            }
            default -> {
            }
        }
        if (altar.stage.ticks >= 0 && altar.stage != Stage.TAKE && level.getGameTime() - altar.since >= altar.stage.ticks) {
            altar.set(Stage.REST);
        }
    }

    private void take(ServerLevel level, int age) {
        final BlockPos[] pillars = pillars(worldPosition);
        for (int i = 0; i < pillars.length; i++) {
            final BlockPos top = pillars[i].above(PILLAR);
            final int out = FIRST_CANDLE + i * CANDLE_STEP;
            if (age == out && level.getBlockState(top).is(BlockTags.CANDLES)) {
                CandleBlock.extinguish(null, level.getBlockState(top), level, top);
            }
            if (age >= out && age % 2 == 0) {
                // what the flame was goes into the palm
                final Vec3 from = Vec3.atCenterOf(top), to = Vec3.atBottomCenterOf(worldPosition).add(0, 1.3, 0);
                final Vec3 at = from.lerp(to, (age - out) % 16 / 16.0);
                level.sendParticles(new DustParticleOptions(PURPLE, 1.4f), at.x, at.y, at.z, 2, 0.04, 0.04, 0.04, 0);
            }
        }
        if (age < Stage.TAKE.ticks) {
            return;
        }
        final Vec3 floor = Vec3.atBottomCenterOf(worldPosition).add(0, RIFT_FLOOR, 0);
        final ServerPlayer player = giver == null ? null : level.getServer().getPlayerList().getPlayer(giver);
        final Vec3 facing = player != null && player.level() == level ? player.position() : floor.add(0, 0, 1);
        final float yaw = (float) Math.toDegrees(Math.atan2(-(facing.x - floor.x), facing.z - floor.z));
        rift = NaturalRiftEntity.openRitual(level, floor, yaw, RIFT_TICKS, RIFT_PULL);
        set(Stage.HOLD);
    }

    /** The altar disappears: its rift closes. */
    void letGo() {
        if (rift != null) {
            rift.close();
        }
    }

    private void set(Stage next) {
        stage = next;
        since = level == null ? 0 : level.getGameTime();
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    // --- saving ------------------------------------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("stage", stage.name());
        tag.putLong("since", since);
        tag.putLong("refused", refused);
        if (giver != null) {
            tag.putUUID("giver", giver);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stage = List.of(Stage.values()).stream().filter(s -> s.name().equals(tag.getString("stage"))).findFirst().orElse(Stage.SLEEP);
        since = tag.getLong("since");
        refused = tag.contains("refused") ? tag.getLong("refused") : Long.MIN_VALUE / 2;
        giver = tag.hasUUID("giver") ? tag.getUUID("giver") : null;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
