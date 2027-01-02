package team.useless.therift.dimension.ritual;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import team.useless.therift.dimension.network.ScenePayload;
import team.useless.therift.dimension.rift.Cinematic;
import team.useless.therift.dimension.rift.RiftVoice;

/**
 * The Creature welcomes whoever came to it by the ritual (asked by the team, 2 January 2027): a giant rift tears open, a hand comes out of it
 * with the visitor in its fist and throws them to the ground (drawn by {@code client/RitualClient}, their body is already there), two hands grip its edges, the face leans out, looks for the visitor and speaks to them, then offers them its hand and withdraws. Gestures: clip {@code welcome}
 * of {@code blockbench/ritual/rift_host.bbmodel}; lines: {@code client/HostVoice}. All three share the time of the scene.
 */
public final class WelcomeScene {
    private static final int LENGTH = 38 * 20;
    /** From the visitor to the rift, towards the village in the east, and height of its middle. */
    private static final double AWAY = RiftHostEntity.AWAY, HEIGHT = 26;

    private WelcomeScene() {
    }

    /** @param wait length of the preceding vortex, in ticks */
    public static void play(ServerPlayer player, ScenePayload.Entry entry, int wait) {
        final Vec3 at = player.position();
        final List<ScenePayload.Key> keys = List.of(
                // the rift opens; the fist comes out of it, somebody in it; seen from the side of the fingers
                key(0, at.add(14, 20, -15), at.add(AWAY, HEIGHT, 0)),
                key(62, at.add(21, 25, -11), at.add(AWAY - 3, HEIGHT + 2, 2)),
                key(86, at.add(28, 35, -2.5), at.add(33.5, 31.3, 4)),
                key(107, at.add(27.5, 36.5, -3.5), at.add(35, 33, 4)),
                // it throws them; the camera falls with them
                key(122, at.add(20, 30, -9), at.add(32, 36.5, 4)),
                key(135, at.add(7.5, 18, -7), at.add(15.5, 28, 2)),
                key(142, at.add(-1.5, 7.5, -5.5), at.add(7, 15.5, 0.9)),
                new ScenePayload.Key(148, at.add(-3.8, 2.4, -3.2), at.add(0, 0.7, 0), 0.2f),
                new ScenePayload.Key(154, at.add(-4, 2.4, -3), at.add(0, 0.7, 0), 0),
                // they get up
                key(176, at.add(-5, 2.5, -1), at.add(2, 2.2, 0)),
                // the first hand, then the second, hit the edge of the rift
                new ScenePayload.Key(196, at.add(-5.8, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0),
                new ScenePayload.Key(199, at.add(-5.8, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0.25f),
                new ScenePayload.Key(205, at.add(-5.7, 3, 2.3), at.add(AWAY, HEIGHT, 0), 0),
                new ScenePayload.Key(212, at.add(-5.6, 3, 2.2), at.add(AWAY, HEIGHT, 0), 0.25f),
                new ScenePayload.Key(219, at.add(-5.5, 3, 2.2), at.add(AWAY, HEIGHT, 0), 0),
                // towards the eye, which opens
                key(272, at.add(6, 15, 4), at.add(AWAY, HEIGHT + 2, 0)),
                key(317, at.add(10, 20, 4), at.add(AWAY, HEIGHT + 2, 0)),
                // what it sees: somebody very small
                key(362, at.add(15, 19, 7), at.add(2, 2, 0)),
                key(394, at.add(9, 11, 4.5), at.add(0.5, 1.2, 0)),
                // it leans closer
                key(442, at.add(-4, 2.6, 3.4), at.add(AWAY - 10, HEIGHT - 2, 0)),
                key(532, at.add(-6, 3.6, 5), at.add(AWAY - 10, HEIGHT - 3, 0)),
                // the open hand
                key(592, at.add(-9, 13, 2), at.add(AWAY - 10, HEIGHT - 5, 2)),
                key(642, at.add(-12, 14, 2), at.add(AWAY - 10, HEIGHT - 5, 2)),
                // it goes away; behind the rift, the village
                key(697, at.add(-22, 22, 9), at.add(70, 18, 0)),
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
