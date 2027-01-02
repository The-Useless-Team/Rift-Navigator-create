package team.useless.therift.dimension.rift;

import team.useless.therift.dimension.client.LoopSounds;
import team.useless.therift.dimension.content.SoundContent;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Vertical rift leading on foot into The Rift ({@link RiftTravel#enter}), for whoever walks through it: rescue, distress beacon, expulsion from a closed
 * biome, arrival. It pulls nobody, touches neither blocks nor other entities, forms in 4 s and is not saved: an open rift disappears on restart. The
 * rift of the ritual ({@code ritual/RitualRiftEntity}) is a larger one, from which a hand comes out.
 */
public class FootRiftEntity extends Entity implements RiftView {
    public static final float WIDTH = 2.5f;
    public static final float HEIGHT = 4.0f;
    /** Forming (and minimum time before one can enter), then closing, in ticks. */
    public static final int FORMING_TICKS = 80;
    public static final int CLOSING_TICKS = 20;
    private static final int COLOR = 0xB44CFF;

    private static final EntityDataAccessor<Boolean> CLOSING =
            SynchedEntityData.defineId(FootRiftEntity.class, EntityDataSerializers.BOOLEAN);

    /** World time of the closing (counts even when the world no longer runs for lack of a player). */
    private long closesAt = Long.MAX_VALUE;
    /** Local tick (server or client) of the start of the closing, -1 before. */
    private int closedAt = -1;

    public FootRiftEntity(EntityType<? extends FootRiftEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** @param floor middle of the bottom of the rift; it faces direction {@code yaw} */
    public static FootRiftEntity open(ServerLevel level, Vec3 floor, float yaw, int lifetimeTicks) {
        return open(new FootRiftEntity(RiftTravel.FOOT_RIFT.get(), level), level, floor, yaw, lifetimeTicks);
    }

    protected static <T extends FootRiftEntity> T open(T rift, ServerLevel level, Vec3 floor, float yaw, int lifetimeTicks) {
        rift.setPos(floor.x, floor.y + rift.riftHeight() / 2, floor.z);
        rift.setYRot(yaw);
        ((FootRiftEntity) rift).closesAt = level.getGameTime() + lifetimeTicks;
        level.addFreshEntity(rift);
        level.playSound(null, rift.getX(), rift.getY(), rift.getZ(), SoundContent.RIFT_WARNING.get(), SoundSource.AMBIENT, 4.0f, 0.8f);
        level.playSound(null, rift.getX(), rift.getY(), rift.getZ(), SoundContent.RIFT_OPEN.get(), SoundSource.AMBIENT, 4.0f, 1.1f);
        return rift;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(CLOSING, false);
    }

    @Override
    public void tick() {
        super.tick();
        if (entityData.get(CLOSING) && closedAt < 0) {
            closedAt = tickCount;
        }
        if (level().isClientSide) {
            if (closedAt < 0) {
                LoopSounds.keep(this, SoundContent.RIFT_AMBIENT.get(), SoundSource.AMBIENT, position(), 1.6f, 1.15f);
            }
            return;
        }
        if (closedAt >= 0) {
            if (tickCount - closedAt >= CLOSING_TICKS) {
                discard();
            }
            return;
        }
        if (level().getGameTime() >= closesAt && !isBusy()) {
            close();
            return;
        }
        final ServerLevel level = (ServerLevel) level();
        if (tickCount % 100 == 20 && level.hasNearbyAlivePlayer(getX(), getY(), getZ(), 32)) {
            RiftTravel.preloadLanding(level.getServer());
        }
        for (ServerPlayer player : List.copyOf(level.players())) {
            if (!player.isAlive() || player.isSpectator() || !player.getBoundingBox().intersects(box().inflate(0.5))) {
                continue;
            }
            if (RiftTravel.justTravelled(player)) {
                RiftTravel.keepAway(player);
            } else if (tickCount >= FORMING_TICKS && touches(player)) {
                take(player);
            }
        }
    }

    /** It does not close on someone it is dealing with. */
    protected boolean isBusy() {
        return false;
    }

    protected void take(ServerPlayer player) {
        RiftTravel.enter(player);
    }

    /** Does the player touch the plane of the rift, within its opening? */
    private boolean touches(Player player) {
        final Vec3 n = normal();
        final Vec3 d = player.getBoundingBox().getCenter().subtract(position());
        final double across = d.dot(RiftShape.axes(n)[0]);
        return Math.abs(d.dot(n)) < 0.55 && Math.abs(across) < riftWidth() / 2 && Math.abs(d.y) < riftHeight() / 2 + 0.5;
    }

    public void close() {
        if (closedAt < 0) {
            closedAt = tickCount;
            entityData.set(CLOSING, true);
            level().playSound(null, getX(), getY(), getZ(), SoundContent.RIFT_CLOSE.get(), SoundSource.AMBIENT, 2.0f, 1.1f);
        }
    }

    public boolean isOpen() {
        return isAlive() && closedAt < 0;
    }

    private AABB box() {
        final Vec3 side = RiftShape.axes(normal())[0].scale(riftWidth() / 2);
        final double ex = Math.abs(side.x) + 0.3, ez = Math.abs(side.z) + 0.3;
        return new AABB(getX() - ex, getY() - riftHeight() / 2, getZ() - ez, getX() + ex, getY() + riftHeight() / 2, getZ() + ez);
    }

    // --- shape -----------------------------------------------------------------------------------------------------

    @Override
    public float riftWidth() {
        return WIDTH;
    }

    @Override
    public float riftHeight() {
        return HEIGHT;
    }

    @Override
    public int color() {
        return COLOR;
    }

    @Override
    public Vec3 normal() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    @Override
    public float openness(float partialTick) {
        final float age = tickCount + partialTick;
        final float open = Math.min(1f, age / FORMING_TICKS);
        return closedAt < 0 ? open : Math.min(open, Math.max(0f, 1f - (age - closedAt) / CLOSING_TICKS));
    }

    @Override
    public float closing(float partialTick) {
        return closedAt < FORMING_TICKS ? 0f : Math.min(1f, (tickCount + partialTick - closedAt) / CLOSING_TICKS);
    }

    // --- bodiless entity, never saved ------------------------------------------------------------------------

    @Override
    public AABB getBoundingBoxForCulling() {
        return box().inflate(12.0);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 192.0 * 192.0;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
