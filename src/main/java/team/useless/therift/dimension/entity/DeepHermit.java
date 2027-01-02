package team.useless.therift.dimension.entity;

import team.useless.therift.TheRift;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.network.NoticePayload;
import team.useless.therift.dimension.reef.ReefArena;
import team.useless.therift.dimension.reef.ReefSite;
import team.useless.therift.dimension.rift.Cinematic;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/**
 * Deep Hermit, rematch in the cistern: its shell is a bronze bell. Only the four great bells of the room stun it, when it is near
 * them. Its attacks are discovered during the fight (the team's choice).
 * <p> Low tide: it chains two attacks. At 70%, high tide: the water swallows the whole room up to the ceiling (the team). The only air is under the great bells
 * that still shine; it runs out, and ringing one lets it go ({@link ReefArena#breathe}). The Hermit bursts out of the floor, breaking the column it touches. Below 35% it opens the drain: the current draws the players in, except behind a column, and sweeps the Hermit round; a bell rung as it passes
 * throws it onto the drain. The third time its shell breaks for good.
 * <p> What follows the number of players, four at most: health, length of the stuns, chained bursts, speed of the whirlpool, pearls.
 */
public final class DeepHermit extends HermitBoss {
    private static final float[] ENDS = {0.7f, 0.35f};
    private static final float SHELL = 0.1f;
    /** Range of a bell (in the whirlpool, only as it passes right in front: {@link #PASS} blocks more than the shortest distance), length of the stun; in the last phase, three strikes and longer. */
    private static final double HEARS = 13, PASS = 1.7;
    private static final int STUN = 120, LONG_STUN = 160, RINGS = 3, DEPTH = ReefArena.LAYERS, SHALLOW = 3;
    private static final double WAVE = 0.55;
    /** Height between two drawings of the same zone in the flooded room. */
    private static final int PLANE = 7;
    private static final float BARE = 0.6f;
    /** Burst: radius, tick when it is under the floor, when the circle stops, when it comes out (counted backwards). */
    private static final double BURST = 4.5;
    private static final int UNDER = 124, STILL = 64, OUT = 36;
    private static final double BLOW = 10;
    /** Whirlpool: circle where it is swept, the drain that grinds, and how often both strike. */
    private static final double ORBIT = 11, DRAIN = 5.5, BODY = 5.2;
    private static final int GRIND = 40, BRUSH = 30;
    /** Middle of the room, for the client, which moves its own player. */
    private static final EntityDataAccessor<Vector3f> DRAIN_AT = SynchedEntityData.defineId(DeepHermit.class, EntityDataSerializers.VECTOR3);
    /** Layers of water in the room, for both sides: below them, only a bell gives air ({@link #chokes}). */
    private static final EntityDataAccessor<Integer> WATER = SynchedEntityData.defineId(DeepHermit.class, EntityDataSerializers.INT);
    /** Those whose room holds water, client and server alike. */
    private static final Set<DeepHermit> FLOODED = ConcurrentHashMap.newKeySet();
    /** Gear that gives air elsewhere: only used to tell its owner that it does nothing here. */
    private static final TagKey<Item> BREATHERS = TagKey.create(Registries.ITEM, TheRift.id("underwater_breathing"));

    private record Wave(Vec3 from, int since, Set<UUID> hit) {
    }

    private final List<Wave> waves = new ArrayList<>();
    /** Bells rung at the right time, layers of water, those wanted, attacks left before a pause or the whirlpool. */
    private int rings, depth, wanted, chain = 2, bursts;
    private double turn;
    @Nullable
    private Player prey;
    private Action last = Action.IDLE;
    /** Players already told that their gear gives no air. */
    private final Set<UUID> told = new HashSet<>();

    public DeepHermit(EntityType<? extends DeepHermit> type, Level level) {
        super(type, level, true);
        bar.setColor(net.minecraft.world.BossEvent.BossBarColor.BLUE);
    }

    @Override
    protected float[] ends() {
        return ENDS;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DRAIN_AT, new Vector3f());
        builder.define(WATER, 0);
    }

    /** Each bell of the whirlpool opens a third of what is left: no blow skips one. */
    @Override
    protected float least() {
        return stage() == 3 ? ENDS[1] * (RINGS - rings) / RINGS : 0;
    }

    @Override
    protected float opening() {
        return switch (action()) {
            case SLEEP, WAKE, ROAR, RETURN -> 0;
            case STUNNED -> stage() == 3 ? 1.5f : 1;
            default -> hidden() ? 0 : bare() ? BARE : SHELL;
        };
    }

    /** Under the floor: nothing touches it. */
    private boolean hidden() {
        return action() == Action.DIVE && left <= UNDER && left > OUT;
    }

    /** A great bell rings at this spot. */
    public void rung(Vec3 at) {
        if (!(level() instanceof ServerLevel server) || action() == Action.STUNNED || stageOver() || stage() < 3 && opening() <= 0 || stage() == 3 && action() != Action.MAELSTROM) {
            return;
        }
        final double hears = stage() == 3 ? Math.hypot(at.x - home.x, at.z - home.z) - ORBIT + PASS : HEARS;
        if (Math.hypot(at.x - getX(), at.z - getZ()) > hears) {
            sound(SoundContent.HERMIT_AMBIENT, 2f, 1.4f);
            return;
        }
        if (stage() < 3) {
            act(Action.STUNNED);
            left = SylvanGuardian.pace(STUN, 90, crowd) + (depth > SHALLOW ? 30 : 0); // one has to swim down to it
            return;
        }
        rings++;
        sound(SoundContent.GUARDIAN_SHIELD_HIT, 4f, 0.5f);
        splash(server, ParticleTypes.CRIT, position().add(0, 9, 0), 4, 60);
        final ReefSite site = arena();
        if (site != null) {
            ReefArena.hush(server, site, true);
        }
        if (rings >= RINGS) {
            bare(true);
            wanted = 0;
            sound(SoundContent.GUARDIAN_SHIELD_BREAK, 5f, 0.6f);
            server.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, team.useless.therift.dimension.content.ReefDungeonContent.BRONZE.get().defaultBlockState()),
                    getX(), getY() + 7, getZ(), 300, 3, 4, 3, 0.4);
        }
        act(Action.STUNNED);
        left = SylvanGuardian.pace(LONG_STUN, 120, crowd);
    }

    @Override
    protected void perform(ServerLevel server, @Nullable Player target, List<Player> players) {
        ripple(server, players);
        water(server);
        if (tickCount % 20 == 0) {
            entityData.set(DRAIN_AT, home.toVector3f());
        }
        switch (action()) {
            case IDLE -> idle(server, target);
            case VICE -> {
                face(target, left > 26 ? 5 : 0);
                if (left == 50) {
                    zones(server).follow(this, 9, 6, 28);
                    if (depth > 1) { // as high as the claws close
                        zones(server).raised(Math.min(depth, 5)).follow(this, 9, 6, 28);
                    }
                }
                if (left == 22) {
                    final Vec3 at = front(9);
                    sound(SoundContent.HERMIT_CLAW, 4f, 0.8f);
                    splash(server, ParticleTypes.CLOUD, at, 6, 40);
                    for (LivingEntity victim : near(at, 6, 5)) { // from the floor up to the great bells; a column stops the claws
                        if (seen(position().add(0, 1, 0), victim.position())) {
                            hit(victim, power() * 1.5f, 1.5, 0.5, true);
                        }
                    }
                }
            }
            case INK -> ink(server, target);
            case SURGE -> {
                if (left == 88) {
                    zones(server).circle(position(), 7, 20);
                }
                if (left == 68 || left == 44 || left == 20) {
                    sound(SoundContent.GUARDIAN_SLAM, 4f, 0.8f);
                    zones(server).wave(position(), 6, WAVE);
                    waves.add(new Wave(position(), tickCount, new HashSet<>()));
                    if (left == 68) {
                        near(position(), 7, 4).forEach(v -> hit(v, power(), 1.4, 0.4, false));
                    }
                }
            }
            case DIVE -> dive(server, players);
            case PEARLS -> pearls(server, players);
            case MAELSTROM -> maelstrom(server, players);
            case STUNNED -> {
                if (stage() == 3) { // thrown onto the drain
                    final Vec3 off = new Vec3(home.x - getX(), 0, home.z - getZ());
                    slide(off.length() < 1 ? off : off.normalize());
                }
                if (left % 10 == 0) {
                    splash(server, ParticleTypes.CRIT, position().add(0, 7, 0), 4, 10);
                }
            }
            default -> {
            }
        }
    }

    private void idle(ServerLevel server, @Nullable Player target) {
        if (stageOver()) {
            stage(stage() + 1);
            rings = 0;
            chain = stage() == 2 ? 2 : 0;
            bursts = 0;
            wanted = stage() == 2 ? DEPTH : SHALLOW; // the drain never closes again
            sound(SoundContent.LAKE_DRAIN, 5f, 0.8f);
            final ReefSite site = arena();
            if (stage() == 3 && site != null) {
                ReefArena.hush(server, site, true); // they only answer in the whirlpool now
            }
            atCenter(Action.ROAR);
            return;
        }
        if (target == null) {
            walk(home, 0.2);
            return;
        }
        final double distance = Math.hypot(target.getX() - getX(), target.getZ() - getZ());
        face(target, 5);
        if (rest > 0) {
            if (distance > (stage() == 2 ? 6 : 8)) {
                walk(target.position(), stage() == 2 ? 0.36 : stage() == 3 ? 0.3 : 0.24);
            }
            return;
        }
        if (stage() == 3 && !bare() && chain <= 0) {
            atCenter(Action.MAELSTROM);
            return;
        }
        final List<Action> can = new ArrayList<>();
        if (distance < 15) {
            can.add(Action.VICE);
            can.add(Action.VICE);
        }
        can.add(Action.INK);
        if (depth == 0) {
            can.add(Action.SURGE);
        }
        if (stage() > 1) {
            can.add(Action.DIVE);
            can.add(Action.DIVE);
            can.add(Action.PEARLS);
        }
        can.removeIf(a -> a == last);
        last = can.get(random.nextInt(can.size()));
        bursts = last == Action.DIVE && crowd > 2 ? 1 : 0;
        act(last);
    }

    @Override
    protected void finished(ServerLevel server, Action done) {
        if (done == Action.DIVE && bursts-- > 0) {
            act(Action.DIVE); // several players: it goes for another one at once
            return;
        }
        if (done == Action.STUNNED || done == Action.MAELSTROM) {
            final ReefSite site = arena();
            if (stage() == 3 && site != null) {
                ReefArena.hush(server, site, true);
            }
            chain = 2;
            rest = 24;
        } else if (--chain > 0) {
            rest = 8; // two attacks in a row
        } else {
            chain = stage() == 3 && !bare() ? 0 : 2;
            rest = bare() ? 20 : 44;
        }
        act(Action.IDLE);
    }

    // --- Attacks ---

    /** The red is drawn on the floor, and on the water when it is deep: it hides the floor from whoever swims on top. */
    private void everywhere(ServerLevel server, java.util.function.Consumer<Telegraph> zone) {
        zone.accept(zones(server));
        if (depth > PLANE) {
            for (int k = PLANE; k < depth; k += PLANE) { // no surface any more: at every height one can swim at
                zone.accept(zones(server).raised(k));
            }
        } else if (depth > 1) {
            zone.accept(zones(server).raised(depth));
        }
    }

    /** Through the whole depth of the water. */
    private double tall() {
        return depth + 4;
    }

    private boolean underBell(Vec3 at) {
        final ReefSite site = arena();
        return site != null && ReefArena.bells(site).stream().anyMatch(b -> Math.hypot(b.x - at.x, b.z - at.z) < 4);
    }

    /** A cloud of ink: blinds and gnaws as long as one stays in it. */
    private void ink(ServerLevel server, @Nullable Player target) {
        face(target, left > 16 ? 6 : 0);
        if (left == 44 && target != null) {
            heading = target.position();
            final Vec3 at = heading;
            final double high = Math.max(0, at.y - home.y);
            zones(server).raised(high).circle(at, 5, 28);
        }
        if (left == 16 && heading != Vec3.ZERO) {
            sound(SoundContent.HERMIT_AMBIENT, 3f, 1.5f);
            for (int k = depth > 4 && heading.y > home.y + 2 ? -1 : 0; k <= (depth > 4 ? 1 : 0); k++) { // a ball of it in deep water
                cloud(server, new Vec3(heading.x, Math.max(home.y, heading.y) + 0.1 + k * 1.9, heading.z));
            }
        }
    }

    private void cloud(ServerLevel server, Vec3 at) {
        final AreaEffectCloud cloud = new AreaEffectCloud(server, at.x, at.y, at.z);
        cloud.setOwner(this);
        cloud.setRadius(5);
        cloud.setDuration(120);
        cloud.setWaitTime(0);
        cloud.setRadiusPerTick(-0.01f);
        cloud.setParticle(ParticleTypes.SQUID_INK);
        cloud.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60));
        cloud.addEffect(new MobEffectInstance(MobEffects.POISON, 50));
        server.addFreshEntity(cloud);
    }

    /** Rings running along the ground: jump over them. */
    private void ripple(ServerLevel server, List<Player> players) {
        if (waves.isEmpty()) {
            return;
        }
        final List<LivingEntity> struck = struck(players);
        for (Iterator<Wave> it = waves.iterator(); it.hasNext(); ) {
            final Wave wave = it.next();
            final double r = 6 + (tickCount - wave.since()) * WAVE;
            if (r > radius() * 2) {
                it.remove();
                continue;
            }
            for (LivingEntity p : struck) {
                if (Math.abs(Math.hypot(p.getX() - wave.from().x, p.getZ() - wave.from().z) - r) < 0.7 && p.getY() - home.y < 0.35 && wave.hit().add(p.getUUID())) {
                    hit(p, power() * 0.9f, 0.9, 0.5, false);
                }
            }
        }
    }

    /** It sinks into the floor; a red circle runs after a player, stops, and it bursts out there, breaking the column it touches. */
    private void dive(ServerLevel server, List<Player> players) {
        if (left == Action.DIVE.ticks - 1) {
            Player next = null;
            for (Player p : players) {
                if (next == null || next == prey || p != prey && p.distanceToSqr(this) < next.distanceToSqr(this)) {
                    next = p;
                }
            }
            prey = next;
            sound(SoundContent.GUARDIAN_SLAM, 3f, 0.6f);
        }
        if (left > UNDER) {
            if (left % 3 == 0) {
                splash(server, ParticleTypes.CLOUD, position(), 4, 10);
            }
            return;
        }
        if (left == UNDER) {
            everywhere(server, z -> z.follow(this, 0, BURST, UNDER - OUT));
        }
        if (left > STILL && prey != null && prey.isAlive()) {
            final Vec3 off = new Vec3(prey.getX() - getX(), 0, prey.getZ() - getZ());
            final double far = off.length(), step = Math.min(far, Math.max(0.24, far / (left - STILL)));
            if (far > 0.05) {
                final Vec3 at = open(position().add(off.scale(step / far)));
                setPos(at.x, home.y, at.z);
            }
            if (left % 8 == 0) {
                sound(SoundContent.GUARDIAN_STEP, 2f, 0.5f);
            }
        }
        if (left > OUT && left % 4 == 0) {
            for (int k = 0; k <= depth; k += 2) {
                server.sendParticles(depth > 0 ? ParticleTypes.BUBBLE_COLUMN_UP : ParticleTypes.CLOUD, getX(), home.y + 0.3 + k, getZ(), 6, 1.8, 0.3, 1.8, 0.02);
            }
        }
        if (left == STILL) {
            sound(SoundContent.HERMIT_AMBIENT, 4f, 0.5f);
        }
        if (left == OUT) {
            sound(SoundContent.HERMIT_ROAR, 4f, 1.1f);
            sound(SoundContent.GUARDIAN_SLAM, 4f, 0.6f);
            splash(server, ParticleTypes.EXPLOSION, position().add(0, 1, 0), 3, 6);
            for (int k = 0; k <= depth; k += 2) {
                server.sendParticles(ParticleTypes.CLOUD, getX(), home.y + k, getZ(), 24, 2, 0.8, 2, 0.15);
            }
            for (LivingEntity victim : near(position(), BURST, tall())) {
                hit(victim, power() * 1.4f, 1.2, 0.9, true);
            }
            final ReefSite site = arena();
            if (site != null) {
                ReefArena.shatter(server, site, position(), getBbWidth() / 2 + 2.6, depth);
                if (depth > SHALLOW + 4) {
                    ReefArena.blow(server, site, position(), BLOW); // right beside a bell, it blows its air out: draw it elsewhere
                }
            }
        }
    }

    /** Where it can come out: inside the room, never under a great bell. */
    private Vec3 open(Vec3 at) {
        final ReefSite site = arena();
        if (site != null) {
            for (Vec3 b : ReefArena.bells(site)) {
                final Vec3 off = new Vec3(at.x - b.x, 0, at.z - b.z);
                final double least = getBbWidth() / 2 + 4.8;
                if (off.length() < least) {
                    at = b.add((off.length() < 0.1 ? new Vec3(home.x - b.x, 0, home.z - b.z) : off).normalize().scale(least));
                }
            }
        }
        final Vec3 out = new Vec3(at.x - home.x, 0, at.z - home.z);
        final double most = radius() - getBbWidth() / 2 - 1;
        return out.length() > most ? home.add(out.normalize().scale(most)) : at;
    }

    /** Pearls fall from the ceiling, one of them on each player. */
    private void pearls(ServerLevel server, List<Player> players) {
        if (left % 20 != 6 || left < 16) {
            return;
        }
        for (Player p : players) {
            pearl(server, p.position());
        }
        for (int i = 0; i < 2; i++) {
            final double a = random.nextDouble() * Math.PI * 2, r = radius() * Math.sqrt(random.nextDouble()) * 0.95;
            pearl(server, home.add(Math.cos(a) * r, 0, Math.sin(a) * r));
        }
    }

    private void pearl(ServerLevel server, Vec3 at) {
        if (underBell(at)) {
            return; // the bronze shelters
        }
        final Vec3 floor = new Vec3(at.x, home.y, at.z);
        everywhere(server, z -> z.circle(floor, 2.6, 26));
        for (int t = 14; t < 26; t += 3) {
            final double y = (26 - t) * 1.4;
            Cinematic.later(server, t, () -> server.sendParticles(ParticleTypes.END_ROD, floor.x, floor.y + y, floor.z, 5, 0.2, 0.5, 0.2, 0.01));
        }
        Cinematic.later(server, 26, () -> {
            if (!isAlive()) {
                return;
            }
            server.sendParticles(ParticleTypes.EXPLOSION, floor.x, floor.y + 0.5, floor.z, 1, 0, 0, 0, 0);
            server.sendParticles(ParticleTypes.END_ROD, floor.x, floor.y + 0.5, floor.z, 16, 0.3, 0.3, 0.3, 0.2);
            server.playSound(null, floor.x, floor.y, floor.z, SoundContent.GUARDIAN_SHIELD_HIT.get(), SoundSource.HOSTILE, 1f, 1.6f);
            for (LivingEntity victim : near(floor, 2.6, tall())) {
                hit(victim, power() * 0.7f, 0.5, 0.3, false);
            }
        });
    }

    /**
     * The drain is open. Everything turns: the Hermit, curled up, passes in front of each bell; the players are drawn to the drain, which grinds them, unless a
     * column cuts the current.
     */
    private void maelstrom(ServerLevel server, List<Player> players) {
        final int since = Action.MAELSTROM.ticks - left;
        if (since == 1) {
            wanted = SHALLOW;
            turn = random.nextDouble() * Math.PI * 2;
            sound(SoundContent.LAKE_DRAIN, 5f, 0.6f);
            final ReefSite site = arena();
            if (site != null) {
                ReefArena.hush(server, site, false);
            }
        }
        // swept off the drain little by little, then round and round
        final double strength = Mth.clamp((since - 40) / 60.0, 0, 1);
        turn += strength * Math.PI * 2 / SylvanGuardian.pace(280, 220, crowd);
        final Vec3 to = home.add(Math.cos(turn) * ORBIT * strength, 0, Math.sin(turn) * ORBIT * strength);
        slide(new Vec3(to.x - getX(), 0, to.z - getZ()));
        if (since % 2 == 0) {
            for (int i = 0; i < 3; i++) {
                final double a = tickCount * 0.1 + i * Math.PI * 2 / 3;
                for (double r = 7; r < radius(); r += 5) {
                    final double b = a - r * 0.12;
                    server.sendParticles(ParticleTypes.CLOUD, home.x + Math.cos(b) * r, home.y + 0.3 + depth, home.z + Math.sin(b) * r, 0, -Math.cos(b) - Math.sin(b), 0, -Math.sin(b) + Math.cos(b), 0.3);
                }
            }
        }
        if (since % 50 == 10) {
            sound(SoundContent.LAKE_DRAIN, 3f, 0.5f);
        }
        if (since >= 40 && left > GRIND) {
            if ((since - 40) % GRIND == 0) {
                everywhere(server, z -> z.circle(home, DRAIN, GRIND));
            }
            if ((since - 40) % BRUSH == 0) {
                everywhere(server, z -> z.follow(this, 0, BODY, BRUSH));
            }
        }
        if (since > 40 && (since - 40) % GRIND == 0) {
            server.sendParticles(ParticleTypes.BUBBLE_POP, home.x, home.y + depth, home.z, 60, 2.5, 0.4, 2.5, 0.1);
            for (LivingEntity victim : near(home, DRAIN, tall())) {
                if (hit(victim, power() * 0.8f, 0, 0.5, false)) { // spat out, away from the middle
                    final Vec3 out = new Vec3(victim.getX() - home.x, 0, victim.getZ() - home.z);
                    final Vec3 way = (out.length() < 0.1 ? new Vec3(1, 0, 0) : out.normalize()).scale(1.6);
                    victim.setDeltaMovement(way.x, 0.5, way.z);
                    victim.hurtMarked = true;
                }
            }
        }
        if (since > 40 && (since - 40) % BRUSH == 0) {
            for (LivingEntity victim : near(position(), BODY, tall())) {
                hit(victim, power() * 0.9f, 1.3, 0.4, false);
            }
        }
        final int every = SylvanGuardian.pace(80, 55, crowd);
        if (since > 100 && left > 40 && since % every == 0) {
            players.forEach(p -> pearl(server, p.position())); // nobody stays behind the same column
        }
    }

    /** What the current adds to the movement of this player at each tick; nothing behind a column. */
    public Vec3 current(Player player) {
        final Vec3 drain = new Vec3(entityData.get(DRAIN_AT));
        final Vec3 in = new Vec3(drain.x - player.getX(), 0, drain.z - player.getZ());
        final double far = in.length();
        if (action() != Action.MAELSTROM || far < 1.5 || far > radius() + 1 || Math.abs(player.getY() - drain.y) > 14) {
            return Vec3.ZERO;
        }
        final Vec3 foot = new Vec3(player.getX(), drain.y + 1.5, player.getZ());
        if (level().clip(new net.minecraft.world.level.ClipContext(foot, new Vec3(drain.x, foot.y, drain.z), net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE, this)).getType() != net.minecraft.world.phys.HitResult.Type.MISS) {
            return Vec3.ZERO;
        }
        // in the water it must be fought by swimming; on the ground the friction eats most of it
        final double pull = (player.isInWater() ? 0.022 : player.onGround() ? 0.07 : 0.012) * Mth.clamp((since(0) - 40) / 60, 0, 1);
        final Vec3 way = in.scale(1 / far);
        return way.scale(pull).add(way.z * pull * 0.6, 0, -way.x * pull * 0.6);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            entityData.set(WATER, depth);
            if (depth == 0) {
                told.clear();
            }
        }
        if (entityData.get(WATER) > 0 && isAlive()) {
            FLOODED.add(this);
        } else {
            FLOODED.remove(this);
        }
        if (level().isClientSide && isAlive() && action() == Action.MAELSTROM) {
            for (Player player : level().players()) {
                if (player.isLocalPlayer() && !player.isCreative() && !player.isSpectator()) {
                    player.setDeltaMovement(player.getDeltaMovement().add(current(player)));
                }
            }
        }
    }

    /**
     * In its water nothing gives air but the bells (the team, 2 January 2027): neither potion, conduit, enchantment, turtle shell, diving helmet nor a door placed
     * under water. First and last listeners: the first one lets the others believe that all is well, so that a diving helmet does not empty its tank for nothing.
     */
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (LivingBreatheEvent event) -> {
            if (event.getEntity() instanceof Player player && chokes(player) != null) {
                event.setCanBreathe(true);
                event.setRefillAirAmount(0);
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (LivingBreatheEvent event) -> {
            final DeepHermit hermit = event.getEntity() instanceof Player player ? chokes(player) : null;
            if (hermit != null) {
                event.setCanBreathe(false);
                event.setConsumeAirAmount(1);
                if (event.getEntity() instanceof ServerPlayer player) {
                    hermit.smother(player);
                }
            }
        });
    }

    /** The Hermit whose water leaves this player without air, or null: out of the water, under a bell that still has some, or no fight. */
    @Nullable
    private static DeepHermit chokes(Player player) {
        if (FLOODED.isEmpty() || player.getAbilities().invulnerable || player.isSpectator()) {
            return null;
        }
        for (DeepHermit hermit : FLOODED) {
            if (hermit.level() != player.level() || !hermit.isAlive() || hermit.isRemoved()) {
                continue;
            }
            final Vec3 eye = player.getEyePosition(), middle = new Vec3(hermit.entityData.get(DRAIN_AT));
            if (eye.y < middle.y || eye.y > middle.y + DEPTH + 2 || Math.hypot(eye.x - middle.x, eye.z - middle.z) > ReefArena.radius(true) + 1) {
                continue;
            }
            if (!player.getEyeInFluidType().isAir()) {
                return hermit;
            }
            // dry, but under the surface: a bell, or a hole made with a block; the client does not know the bells, the server corrects it
            return player.level() instanceof ServerLevel server && eye.y < middle.y + hermit.entityData.get(WATER) - 1 && !ReefArena.hasAir(server, eye) ? hermit : null;
        }
        return null;
    }

    /** What should have helped spits out its air, and a plaque says why, once per fight. */
    private void smother(ServerPlayer player) {
        if (!MobEffectUtil.hasWaterBreathing(player) && player.getAttributeValue(Attributes.OXYGEN_BONUS) <= 0 && !player.getItemBySlot(EquipmentSlot.HEAD).is(BREATHERS)) {
            return;
        }
        final boolean first = told.add(player.getUUID());
        if (first) {
            NoticePayload.show(player, "deep_no_air");
            player.level().playSound(null, player.blockPosition(), SoundEvents.BUBBLE_COLUMN_WHIRLPOOL_INSIDE, SoundSource.PLAYERS, 1.5f, 1.6f);
        }
        if (first || player.tickCount % 20 == 0) {
            player.serverLevel().sendParticles(ParticleTypes.BUBBLE_COLUMN_UP, player.getX(), player.getEyeY() + 0.5, player.getZ(), first ? 24 : 3, 0.3, 0.2, 0.3, 0.1);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        FLOODED.remove(this);
    }

    /** The water gradually reaches the height set by the phase. */
    private void water(ServerLevel server) {
        final ReefSite site = arena();
        if (site != null && depth > SHALLOW + 4) {
            ReefArena.breathe(server, site, crowd);
        }
        if (site == null || depth == wanted || tickCount % (depth < wanted ? 10 : 3) != 0) {
            return;
        }
        if (depth < wanted) {
            ReefArena.flood(server, site, true, ++depth, true);
        } else {
            ReefArena.flood(server, site, true, depth--, false);
        }
        if (depth % 3 == 0) {
            sound(SoundContent.LAKE_DRAIN, 3f, 0.7f + depth * 0.02f);
        }
    }

    @Override
    protected void fallen(ServerLevel server, List<ServerPlayer> fighters) {
        // the loot is in the chests, one per fighter
    }
}
