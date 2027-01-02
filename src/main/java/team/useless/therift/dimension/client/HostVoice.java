package team.useless.therift.dimension.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import team.useless.therift.dimension.content.SoundContent;
import team.useless.therift.dimension.ritual.RiftHostEntity;

/** Time, words and sounds of the Creature's welcome ({@link RiftHostEntity}): all follow the time of the scene, so they stop and resume with it. */
public final class HostVoice {
    /** Start and end of each line {@code voice.therift.welcome_<n>}, in ticks of the scene. */
    private static final int[][] LINES = {{277, 394}, {402, 457}, {464, 537}, {550, 632}};

    private record Cue(int tick, java.util.function.Supplier<SoundEvent> sound, float volume, float pitch) {
    }

    /** The guest leaves its hand, hits the ground, and is back on their feet (seconds of the scene); the first one is set by the clip {@code welcome}. */
    static final float RELEASE = 6.2f, LANDS = 7.4f, UP = 8.7f;

    private static final Cue[] CUES = {
            new Cue(12, SoundContent.RIFT_WARNING, 1, 0.5f), new Cue(30, SoundContent.RIFT_OPEN, 1, 0.5f),
            new Cue(76, SoundContent.VOICE, 0.6f, 0.7f), new Cue(118, SoundContent.GUARDIAN_SWEEP, 1, 0.6f), new Cue((int) (LANDS * 20), SoundContent.GUARDIAN_SLAM, 0.6f, 1.1f),
            new Cue(198, SoundContent.GUARDIAN_SLAM, 0.9f, 0.55f), new Cue(211, SoundContent.GUARDIAN_SLAM, 1, 0.5f),
            new Cue(274, SoundContent.VOICE, 0.9f, 0.9f), new Cue(412, SoundContent.VOICE, 0.6f, 0.75f),
            new Cue(550, SoundContent.VOICE, 0.8f, 0.85f), new Cue(690, SoundContent.RIFT_CLOSE, 1, 0.5f)};

    /** Last tick where the Creature is there, and where its sounds stand. */
    private static long present = Long.MIN_VALUE;
    private static int played;

    private HostVoice() {
    }

    /** Seconds of the scene; negative when there is none. */
    public static float time() {
        return SceneCamera.time() / 20;
    }

    private static boolean here() {
        final Minecraft mc = Minecraft.getInstance();
        return mc.level != null && Math.abs(mc.level.getGameTime() - present) < 10;
    }

    /** Is the guest still in its hand, in the air or on the ground? Then {@code RitualClient} draws them. */
    static boolean carries() {
        return here() && time() >= 0 && time() < UP;
    }

    /** Every client tick, as long as it exists. */
    public static void tick(RiftHostEntity host) {
        final Minecraft mc = Minecraft.getInstance();
        final int now = (int) SceneCamera.time();
        if (now < 0) {
            played = 0;
            return;
        }
        present = mc.level.getGameTime();
        if (mc.isPaused() || now <= played) {
            return;
        }
        if (now - played < 10) {
            for (Cue cue : CUES) {
                if (cue.tick > played && cue.tick <= now) {
                    play(cue.sound.get(), cue.volume, cue.pitch);
                }
            }
            final int lands = (int) (LANDS * 20);
            if (lands > played && lands <= now && mc.player != null) {
                dust(mc);
            }
            for (int i = 0; i < LINES.length; i++) {
                if (now >= LINES[i][0] && now < LINES[i][1] && RiftVoiceOverlay.speaks(text(i), now - LINES[i][0])) {
                    play(SoundContent.VOICE_LETTER.get(), 0.8f, 0.7f + mc.level.random.nextFloat() * 0.2f);
                }
            }
        }
        played = now;
        if (now > 20 && now < 702) {
            LoopSounds.keep(HostVoice.class, SoundContent.VOICE_MUSIC.get(), SoundSource.AMBIENT, null, 0.9f, 1);
        }
    }

    /** Where the guest hits the ground. */
    private static void dust(Minecraft mc) {
        final BlockState ground = mc.level.getBlockState(mc.player.getOnPos());
        final RandomSource random = mc.level.random;
        for (int i = 0; i < 100; i++) {
            final float angle = random.nextFloat() * Mth.TWO_PI, far = 0.3f + random.nextFloat();
            final double x = mc.player.getX() + Mth.cos(angle) * far, y = mc.player.getY() + 0.1, z = mc.player.getZ() + Mth.sin(angle) * far;
            if (i % 3 == 0) {
                mc.level.addParticle(ParticleTypes.POOF, x, y, z, Mth.cos(angle) * 0.16, 0.04, Mth.sin(angle) * 0.16);
            } else if (!ground.isAir()) {
                mc.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, ground), x, y, z, Mth.cos(angle) * 0.25, 0.25, Mth.sin(angle) * 0.25);
            }
        }
    }

    private static String text(int line) {
        return I18n.get("voice.therift.welcome_" + (line + 1));
    }

    private static void play(SoundEvent sound, float volume, float pitch) {
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound.getLocation(), SoundSource.AMBIENT, volume, pitch,
                RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
    }

    /** What it says, above the lower black bar. */
    static void draw(GuiGraphics g) {
        if (!here()) {
            return;
        }
        final float time = SceneCamera.time();
        for (int i = 0; i < LINES.length; i++) {
            if (time >= LINES[i][0] && time < LINES[i][1]) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 1000);
                RiftVoiceOverlay.write(g, g.guiWidth(), Math.min(Mth.floor(g.guiHeight() * 0.895f), g.guiHeight() - 38), text(i), time - LINES[i][0], LINES[i][1] - time, time);
                g.pose().popPose();
            }
        }
    }
}
