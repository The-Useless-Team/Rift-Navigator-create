package team.useless.therift.dimension.entity;

import team.useless.therift.dimension.content.ParticleContent;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.reef.ReefArena;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Cogwheel torn off a water gate by the Lagoon Hermit (the team, 2 January 2027): it flies, lies on the floor and glows through the water, and goes to the
 * first player who touches it, one each. A blow of the Hermit knocks it out of their hands; its bearer gone or dead, it stays where it falls. Never an item: nothing can be lost or taken out of the arena.
 */
public final class TornCog extends Entity {
    public static final int FLIGHT = 34;
    private static final double REACH = 1.7;
    private static final EntityDataAccessor<Byte> SIZE = SynchedEntityData.defineId(TornCog.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> BEARER = SynchedEntityData.defineId(TornCog.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> FLYING = SynchedEntityData.defineId(TornCog.class, EntityDataSerializers.BOOLEAN);

    /** Before its bearer, or anyone, can take it again once a blow has knocked it away. */
    private static final int STUNNED = 12;

    private Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
    private int age, shy;
    @Nullable
    private Player bearer;

    public TornCog(EntityType<? extends TornCog> type, Level level) {
        super(type, level);
        noPhysics = true;
        setGlowingTag(true);
    }

    /** @param to where it lands, on the floor */
    public static void launch(ServerLevel level, int size, Vec3 from, Vec3 to) {
        final TornCog cog = new TornCog(ReefCreatures.TORN_COG.get(), level);
        cog.entityData.set(SIZE, (byte) size);
        cog.entityData.set(FLYING, true);
        cog.from = from;
        cog.to = to;
        cog.moveTo(from.x, from.y, from.z, level.random.nextFloat() * 360, 0);
        level.addFreshEntity(cog);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(SIZE, (byte) 1);
        builder.define(BEARER, 0);
        builder.define(FLYING, false);
    }

    /** Radius, in blocks. */
    public int size() {
        return entityData.get(SIZE);
    }

    public boolean isFlying() {
        return entityData.get(FLYING);
    }

    public boolean isCarriedBy(Player player) {
        return entityData.get(BEARER) == player.getId();
    }

    /** Client too. */
    @Nullable
    public Player bearer() {
        final int id = entityData.get(BEARER);
        return id != 0 && level().getEntity(id) instanceof Player player ? player : null;
    }

    /** A blow of the Hermit tears it from its bearer: it flies to {@code spot}, on the floor. */
    public void knock(ServerLevel server, Vec3 spot) {
        bearer(null);
        from = position().add(0, 1, 0);
        to = spot;
        age = 0;
        shy = STUNNED;
        entityData.set(FLYING, true);
        sound(server, SoundContent.GUARDIAN_SHIELD_BREAK.get(), 2f, 1.2f);
    }

    private void bearer(@Nullable Player player) {
        bearer = player;
        entityData.set(BEARER, player == null ? 0 : player.getId());
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        if (isFlying()) {
            final double u = Math.min(1, ++age / (double) FLIGHT);
            final Vec3 at = from.lerp(to, u).add(0, 20 * u * (1 - u), 0);
            setPos(at);
            if (u >= 1) {
                entityData.set(FLYING, false);
                sound(server, SoundContent.GUARDIAN_SLAM.get(), 1.5f, 1.5f);
                server.sendParticles(ParticleContent.RIFT_DROP.get(), at.x, at.y + 0.3, at.z, 30, 1, 0.2, 1, 0.2);
            }
            return;
        }
        if (bearer != null) {
            if (bearer.isRemoved() || !bearer.isAlive() || bearer.isSpectator() || ReefArena.site(server, bearer.blockPosition(), false) == null) {
                setPos(getX(), to.y, getZ());
                bearer(null);
            } else {
                setPos(bearer.position());
            }
            return;
        }
        if (shy > 0) {
            shy--;
            return;
        }
        for (Player player : server.players()) {
            if (player.isAlive() && !player.isSpectator() && Math.hypot(player.getX() - getX(), player.getZ() - getZ()) < REACH && Math.abs(player.getY() - getY()) < 2.2
                    && server.getEntitiesOfClass(TornCog.class, getBoundingBox().inflate(80)).stream().noneMatch(c -> c.isCarriedBy(player))) {
                bearer(player);
                sound(server, SoundContent.PUZZLE_TURN.get(), 1.2f, 1.4f);
                return;
            }
        }
    }

    private void sound(ServerLevel server, net.minecraft.sounds.SoundEvent sound, float volume, float pitch) {
        server.playSound(null, getX(), getY(), getZ(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** Outline colour: amber. */
    @Override
    public int getTeamColor() {
        return 0xFFC45A;
    }

    @Override
    public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float amount) {
        return false;
    }

    @Override
    public boolean isPushedByFluid(net.neoforged.neoforge.fluids.FluidType type) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
