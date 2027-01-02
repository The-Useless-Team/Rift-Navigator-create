package team.useless.therift.dimension.ritual;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import team.useless.therift.dimension.network.ScenePayload;
import team.useless.therift.dimension.rift.Cinematic;

/** The player sees themselves carried off by the hand ({@link RitualRiftEntity}). Every time, whether already seen or not: it is how one enters. */
final class GraspScene {
    private static final int STRIKE = 44;

    private GraspScene() {
    }

    /** @param ticks until the vortex, which cuts the scene */
    static void play(ServerLevel level, ServerPlayer player, Vec3 rift, int ticks) {
        final Vec3 body = player.position().add(0, 1, 0), middle = body.lerp(rift, 0.45);
        final Vec3 at = viewpoint(level, body, rift);
        final Vec3 nearer = at.lerp(middle, 0.14);
        final int length = ticks + 24;
        Cinematic.send(player, new ScenePayload(List.of(
                Cinematic.key(0, at, rift.lerp(body, 0.3)),
                Cinematic.key(24, at.lerp(middle, 0.05), middle),
                Cinematic.key(STRIKE - 2, nearer, body.lerp(rift, 0.3)),
                new ScenePayload.Key(STRIKE, nearer, body.lerp(rift, 0.3), 0.22f),
                new ScenePayload.Key(STRIKE + 6, nearer, body.lerp(rift, 0.3), 0),
                Cinematic.key(ticks, at.lerp(middle, 0.2), rift),
                Cinematic.key(length, at.lerp(middle, 0.2), rift)), length, ScenePayload.Entry.CUT, -1, false), length);
    }

    /** Where the ruin hides the least of the player, of the rift and of what lies between them; from the side and not too near for choice. */
    private static Vec3 viewpoint(ServerLevel level, Vec3 body, Vec3 rift) {
        final Vec3 flat = body.subtract(rift).multiply(1, 0, 1);
        final Vec3 away = flat.lengthSqr() < 0.01 ? new Vec3(0, 0, 1) : flat.normalize();
        final Vec3 middle = body.lerp(rift, 0.45);
        Vec3 best = body.add(away.scale(3)).add(0, 2.5, 0);
        double most = -1;
        for (double far : new double[]{8.5, 7, 5.5, 4.5}) {
            for (int turn = -140; turn <= 140; turn += 20) {
                for (double up : new double[]{0.6, 1.8, 3, 4.5}) {
                    final Vec3 at = body.add(away.yRot((float) Math.toRadians(turn)).scale(far)).add(0, up, 0);
                    final double score = score(level, at, body, middle, rift) + 0.25 * far - Math.abs(Math.abs(turn) - 50) / 20.0 - 0.3 * up;
                    if (score > most && Cinematic.open(level, at, body) && Cinematic.open(level, at.add(0, -0.6, 0), at.add(0, 0.6, 0))) {
                        most = score;
                        best = at;
                    }
                }
            }
        }
        return best;
    }

    /** Lines of sight that nothing cuts: around each of the three, then over the whole picture, down to them. */
    private static double score(ServerLevel level, Vec3 at, Vec3 body, Vec3 middle, Vec3 rift) {
        final Vec3 ahead = middle.subtract(at).normalize();
        final Vec3 side = ahead.cross(new Vec3(0, 1, 0)).normalize();
        final double deep = middle.distanceTo(at) * 0.95;
        double score = 0;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                score += clear(level, at, body.add(side.scale(1.2 * i)).add(0, 0.8 * j, 0)) + clear(level, at, middle.add(side.scale(1.6 * i)).add(0, 1.4 * j, 0))
                        + clear(level, at, rift.add(side.scale(1.4 * i)).add(0, 2 * j, 0));
            }
        }
        for (int i = -3; i <= 3; i++) {
            for (int j = -1; j <= 1; j++) {
                score += 2 * clear(level, at, at.add(ahead.add(side.scale(0.33 * i)).add(0, 0.4 * j, 0).scale(deep)));
            }
        }
        return score;
    }

    private static int clear(ServerLevel level, Vec3 from, Vec3 to) {
        return Cinematic.open(level, from, to) ? 1 : 0;
    }
}
