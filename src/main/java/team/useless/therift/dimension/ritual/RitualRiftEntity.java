package team.useless.therift.dimension.ritual;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.rift.FootRiftEntity;
import team.useless.therift.dimension.rift.RiftTravel;
import team.useless.therift.dimension.rift.RiftVoice;

/**
 * Rift of the ritual (asked by the team, 2 January 2027): the Creature's hand comes out of it, closes on whoever called and drags them into its world, then
 * comes back for the others who stayed near, one at a time. The body of the victim does not move on the server: it is only drawn in the hand
 * ({@code client/RitualClient}) until the vortex. Gestures: clip {@code grasp} of {@code blockbench/ritual/rift_grasp.bbmodel}, on the same clock.
 */
public final class RitualRiftEntity extends FootRiftEntity {
    public static final float WIDE = 4, HIGH = 6;
    /** The hand is out, strikes, has closed, has lifted its prey, and the vortex begins (ticks). */
    private static final int OUT = 22, STRIKE = 38, SHUT = 44, LIFTED = 57, TAKEN = 76;
    /** Between two victims; then the rift closes once nobody has been near for this long. */
    private static final int REST = 14, IDLE = 120;
    /** It stays a moment longer than the voice, the time to reach out. */
    private int busyUntil;
    /** Whoever made the offering is taken even in Creative and from a little further. */
    private static final double REACH = 11, GIVER_REACH = 20;

    private static final EntityDataAccessor<Integer> VICTIM = SynchedEntityData.defineId(RitualRiftEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> SINCE = SynchedEntityData.defineId(RitualRiftEntity.class, EntityDataSerializers.LONG);

    @Nullable
    private UUID giver;
    private int free = FORMING_TICKS, alone;
    private boolean fed;

    public RitualRiftEntity(EntityType<? extends RitualRiftEntity> type, Level level) {
        super(type, level);
    }

    static RitualRiftEntity open(ServerLevel level, Vec3 floor, float yaw, int lifetimeTicks, @Nullable UUID giver) {
        final RitualRiftEntity rift = new RitualRiftEntity(RitualContent.RIFT.get(), level);
        rift.giver = giver;
        return open(rift, level, floor, yaw, lifetimeTicks);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(VICTIM, -1);
        builder.define(SINCE, 0L);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel level && isOpen()) {
            hunt(level);
        }
    }

    // --- the hand ----------------------------------------------------------------------------------------------------

    private void hunt(ServerLevel level) {
        final int id = entityData.get(VICTIM);
        if (id < 0) {
            if (tickCount < free) {
                return;
            }
            final ServerPlayer next = next(level);
            if (next != null) {
                alone = 0;
                seize(level, next);
            } else if (isBusy()) {
                alone = 0;
            } else if (fed && ++alone > IDLE) {
                close();
            }
            return;
        }
        if (!(level.getEntity(id) instanceof ServerPlayer player) || !player.isAlive()) {
            release();
            return;
        }
        final int age = (int) (level.getGameTime() - entityData.get(SINCE));
        switch (age) {
            case 2 -> sound(level, position(), SoundContent.RIFT_WARNING.get(), 1.6f, 0.5f);
            case OUT -> sound(level, player.position(), SoundContent.VOICE.get(), 0.5f, 0.7f);
            case SHUT -> {
                sound(level, player.position(), SoundContent.GUARDIAN_SLAM.get(), 1, 0.7f);
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 0.9, player.getZ(), 60, 0.5, 0.6, 0.5, 0.15);
            }
            case TAKEN -> {
                release();
                fed = true;
                RiftTravel.enterWillingly(player);
            }
            default -> {
            }
        }
    }

    private static void sound(ServerLevel level, Vec3 at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.AMBIENT, volume, pitch);
    }

    private void release() {
        entityData.set(VICTIM, -1);
        free = tickCount + REST;
    }

    @Nullable
    private ServerPlayer next(ServerLevel level) {
        final List<ServerPlayer> near = level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && !RiftTravel.justTravelled(p) && !RiftVoice.frozen(p) && isWithinReach(p)).toList();
        return near.stream().min(Comparator.comparing((ServerPlayer p) -> !p.getUUID().equals(giver)).thenComparing(this::distanceToSqr)).orElse(null);
    }

    private boolean isWithinReach(ServerPlayer player) {
        return player.getUUID().equals(giver) ? distanceTo(player) < GIVER_REACH : !player.isCreative() && distanceTo(player) < REACH;
    }

    /** It holds someone, or whoever it wants is listening to the voice or still protected after it: the hand waits, otherwise the core would be lost for nothing. */
    @Override
    protected boolean isBusy() {
        if (entityData.get(VICTIM) >= 0 || level() instanceof ServerLevel level
                && level.players().stream().anyMatch(p -> p.isAlive() && !p.isSpectator() && (RiftVoice.frozen(p) || RiftTravel.justTravelled(p)) && isWithinReach(p))) {
            busyUntil = tickCount + REST + 20;
        }
        return tickCount < busyUntil;
    }

    private void seize(ServerLevel level, ServerPlayer player) {
        player.stopRiding();
        player.ejectPassengers();
        entityData.set(SINCE, level.getGameTime());
        entityData.set(VICTIM, player.getId());
        GraspScene.play(level, player, position(), TAKEN);
    }

    /** By walking into it: no need for the hand. */
    @Override
    protected void take(ServerPlayer player) {
        if (player.getId() != entityData.get(VICTIM)) {
            fed = true;
            RiftTravel.enterWillingly(player);
        }
    }

    /** Who the hand is after, or null. */
    @Nullable
    public Entity victim() {
        final int id = entityData.get(VICTIM);
        return id < 0 ? null : level().getEntity(id);
    }

    /** Ticks since it came out for this victim. */
    public float age(float partial) {
        return Math.max(0, level().getGameTime() - entityData.get(SINCE) + partial);
    }

    /** The side of the rift where the victim stands: 1 in front, -1 behind. */
    public int side(Vec3 body) {
        return body.subtract(position()).dot(normal()) < 0 ? -1 : 1;
    }

    /** Hollow of the hand at this moment; {@code body}: middle of the victim, where they really stand. */
    public Vec3 grip(float age, Vec3 body) {
        final Vec3 from = position(), along = body.subtract(from).normalize();
        final Vec3 above = body.subtract(along.scale(1.9)).add(0, 0.9 + 0.12 * Math.sin(age * 0.35), 0);
        if (age < OUT) {
            final double f = 1 - Math.pow(1 - age / OUT, 3);
            return from.subtract(along.scale(3)).lerp(above, f);
        }
        if (age < STRIKE) {
            // it draws back a little before striking
            return above.subtract(along.scale(0.7 * Mth.smoothstep((age - OUT) / (STRIKE - OUT))));
        }
        if (age < SHUT) {
            final double f = (age - STRIKE) / (SHUT - STRIKE);
            return above.subtract(along.scale(0.7)).lerp(body, f * f);
        }
        final Vec3 lifted = body.add(0, 0.6 * Mth.smoothstep(Mth.clamp((age - SHUT) / (LIFTED - SHUT), 0, 1)), 0)
                .add(0.05 * Math.sin(age * 2.1), 0, 0.05 * Math.sin(age * 1.7));
        final double f = Mth.clamp((age - LIFTED) / (TAKEN - LIFTED), 0, 1.2);
        return lifted.lerp(from.subtract(along.scale(5)), f * f);
    }

    public static boolean holds(float age) {
        return age >= SHUT;
    }

    // --- shape -------------------------------------------------------------------------------------------------------

    @Override
    public float riftWidth() {
        return WIDE;
    }

    @Override
    public float riftHeight() {
        return HIGH;
    }

    @Override
    public boolean opensOnAbyss() {
        return true;
    }
}
