package team.useless.therift.dimension.ritual;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import team.useless.therift.dimension.network.ScenePayload;
import team.useless.therift.dimension.rift.Cinematic;
import team.useless.therift.dimension.rift.RiftVoice;

/**
 * The Creature welcomes whoever came to it by the ritual (asked by the team, 2 January 2027): a giant rift tears open before them, two hands grip its
 * edges, the face leans out, looks for the visitor and speaks to them, then offers them its hand and withdraws. Gestures: clip {@code welcome}
 * of {@code blockbench/ritual/rift_host.bbmodel}; lines: {@code client/HostVoice}. All three share the time of the scene.
 */
public final class WelcomeScene {
    private static final int LENGTH = 32 * 20;
    /** From the visitor to the rift, towards the village in the east, and height of its middle. */
    private static final double AWAY = RiftHostEntity.AWAY, HEIGHT = 26;

    private WelcomeScene() {
    }

    /** @param wait length of the preceding vortex, in ticks */
    public static void play(ServerPlayer player, ScenePayload.Entry entry, int wait) {
        final Vec3 at = player.position();
        final List<ScenePayload.Key> keys = List.of(
                key(0, at.add(-7, 3.2, 2.6), at.add(20, 9, 0)),
                key(68, at.add(-6, 3, 2.4), at.add(AWAY, HEIGHT - 2, 0)),
                // the first hand, then the second, hit the edge of the rift
                new ScenePayload.Key(84, at.add(-5.8, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0),
                new ScenePayload.Key(87, at.add(-5.8, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0.25f),
                new ScenePayload.Key(93, at.add(-5.7, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0),
                new ScenePayload.Key(100, at.add(-5.6, 3, 2.2), at.add(AWAY, HEIGHT, 0), 0.25f),
                new ScenePayload.Key(107, at.add(-5.5, 3, 2.2), at.add(AWAY, HEIGHT, 0), 0),
                // towards the eye, which opens
                key(160, at.add(6, 15, 4), at.add(AWAY, HEIGHT + 2, 0)),
                key(205, at.add(10, 20, 4), at.add(AWAY, HEIGHT + 2, 0)),
                // what it sees: somebody very small
                key(250, at.add(15, 19, 7), at.add(2, 2, 0)),
                key(282, at.add(9, 11, 4.5), at.add(0.5, 1.2, 0)),
                // it leans closer
                key(330, at.add(-4, 2.6, 3.4), at.add(AWAY - 10, HEIGHT - 2, 0)),
                key(420, at.add(-6, 3.6, 5), at.add(AWAY - 10, HEIGHT - 3, 0)),
                // the open hand
                key(480, at.add(-9, 8, 8), at.add(AWAY - 16, HEIGHT - 12, 0)),
                key(530, at.add(-11, 9, 8), at.add(AWAY - 14, HEIGHT - 10, 0)),
                // it goes away; behind the rift, the village
                key(585, at.add(-22, 22, 9), at.add(70, 18, 0)),
                key(LENGTH, at.add(-28, 30, 9), at.add(80, 14, 0)));
        RiftHostEntity.open(player.serverLevel(), player, at.y + HEIGHT, 90);
        // it has spoken to them: neither the ordinary arrival nor the greeting of those who fell here
        Cinematic.mark(player, Cinematic.Id.ARRIVAL, true);
        RiftVoice.heard(player, RiftVoice.Scene.ENTRY);
        Cinematic.play(List.of(player), Cinematic.Id.WELCOME, new ScenePayload(keys, LENGTH, entry, -1, false), wait);
    }

    private static ScenePayload.Key key(int tick, Vec3 at, Vec3 look) {
        return Cinematic.key(tick, at, look);
    }
}
