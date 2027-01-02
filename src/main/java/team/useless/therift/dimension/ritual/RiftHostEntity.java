package team.useless.therift.dimension.ritual;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import team.useless.therift.dimension.client.HostVoice;
import team.useless.therift.dimension.rift.RiftView;
import team.useless.therift.dimension.rift.RiftVoice;

/**
 * Giant rift from which the Creature leans out to look at a visitor ({@link WelcomeScene}): its face and its two hands only, it is never seen whole. Only
 * their player sees it. Everything follows the time of the scene ({@code client/HostVoice}), so it stops with it.
 */
public final class RiftHostEntity extends Entity implements RiftView {
    public static final float WIDTH = 26, HEIGHT = 42;
    /** Opening and closing of the rift, in seconds of the scene. */
    private static final float OPENS = 0.6f, OPEN = 3.6f, CLOSES = 28.9f, CLOSED = 30.6f;
    /** From the entity to the middle of the rift, along its back. */
    public static final double AWAY = 44;
    /**
     * Height of the entity. Above the world, Minecraft draws it without waiting for the terrain around it; and over its guest, whose chunk is always
     * there: at the place of the rift, 44 blocks away, it did not exist at all when the terrain came late.
     */
    private static final double PERCH = 300;
    /** Time left to the client to begin, then no more than this (ticks). */
    private static final int GRACE = 40, MAX = 2400;

    private static final EntityDataAccessor<Float> RIFT_Y = SynchedEntityData.defineId(RiftHostEntity.class, EntityDataSerializers.FLOAT);

    @Nullable
    private UUID guest;

    public RiftHostEntity(EntityType<? extends RiftHostEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** @param height of the middle of the rift, {@link #AWAY} blocks in front of the guest, who sees it looking back towards {@code yaw} */
    static void open(ServerLevel level, ServerPlayer guest, double height, float yaw) {
        final RiftHostEntity host = new RiftHostEntity(RitualContent.HOST.get(), level);
        host.guest = guest.getUUID();
        host.setPos(guest.getX(), PERCH, guest.getZ());
        host.entityData.set(RIFT_Y, (float) height);
        host.setYRot(yaw);
        level.addFreshEntity(host);
    }

    @Override
    public boolean broadcastToPlayer(ServerPlayer player) {
        return player.getUUID().equals(guest);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level) {
            final ServerPlayer player = guest == null ? null : level.getServer().getPlayerList().getPlayer(guest);
            if (player == null || player.level() != level || tickCount > MAX || tickCount > GRACE && !RiftVoice.frozen(player)) {
                discard();
            }
        } else {
            HostVoice.tick(this);
        }
    }

    @Override
    public Vec3 offset() {
        return normal().scale(-AWAY).add(0, entityData.get(RIFT_Y) - getY(), 0);
    }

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
        return 0xB44CFF;
    }

    @Override
    public Vec3 normal() {
        return Vec3.directionFromRotation(0, getYRot());
    }

    @Override
    public float openness(float partial) {
        final float time = HostVoice.time();
        return time < 0 ? 0 : Mth.clamp((time - OPENS) / (OPEN - OPENS), 0, 1) * (1 - closing(partial));
    }

    @Override
    public float closing(float partial) {
        return Mth.clamp((HostVoice.time() - CLOSES) / (CLOSED - CLOSES), 0, 1);
    }

    /** It opens onto its home, deeper than these islands. */
    @Override
    public boolean leadsHome() {
        return false;
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return AABB.ofSize(position().add(offset()), 90, 90, 90);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distance) {
        return distance < 256 * 256;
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
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(RIFT_Y, 0f);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
