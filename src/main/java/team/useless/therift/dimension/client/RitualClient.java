package team.useless.therift.dimension.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import team.useless.therift.TheRift;
import team.useless.therift.dimension.ritual.BeckoningAltarBlockEntity;
import team.useless.therift.dimension.ritual.BeckoningAltarBlockEntity.Stage;
import team.useless.therift.dimension.ritual.RiftHostEntity;
import team.useless.therift.dimension.ritual.RitualContent;
import team.useless.therift.dimension.ritual.RitualRiftEntity;

/** Drawing of the ritual: the hand of the altar, in the world and as an item, and the Creature leaning out of its rift. */
@EventBusSubscriber(modid = TheRift.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RitualClient {
    private static final ClipMesh HAND = new ClipMesh("beckoning_altar"), CREATURE = new ClipMesh("rift_host"), GRASP = new ClipMesh("rift_grasp");
    /** One pixel of the model of the Creature is a quarter of a block. */
    private static final float GIANT = 4;
    /** The hand of the ritual is smaller, to fit a player; its hollow, in the model (pixels). */
    private static final float GRASPING = 1.9f;
    private static final Vec3 HOLLOW = new Vec3(6.2, 0, -131);

    /** Middle of whoever the Creature holds, from its wrist (blocks of the model): half out of the fist, on the side of the thumb. */
    private static final Vector3f FIST = new Vector3f(10.5f, -5, -13).div(16);
    /** Height of the middle of a body lying down. */
    private static final float LYING = 0.25f;
    /** Time spent on the ground before getting up (seconds). */
    private static final float LIES = 0.5f;
    /** The guest is being drawn by the Creature, not by the game. */
    private static boolean showing;

    /** Rifts whose hand is after somebody. */
    private static final Set<RitualRiftEntity> HUNTING = Collections.newSetFromMap(new WeakHashMap<>());

    private RitualClient() {
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(RitualContent.ALTAR_BE.get(), context -> new Altar());
        event.registerEntityRenderer(RitualContent.HOST.get(), Host::new);
        event.registerEntityRenderer(RitualContent.RIFT.get(), Ritual::new);
    }

    @SubscribeEvent
    public static void items(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new Item();
                }
                return renderer;
            }
        }, RitualContent.ALTAR_ITEM.get());
    }

    private static final class Altar implements BlockEntityRenderer<BeckoningAltarBlockEntity> {
        @Override
        public void render(BeckoningAltarBlockEntity altar, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            final float time = altar.seconds(partial), age = (altar.getLevel().getGameTime() % 24000 + partial) / 20;
            final List<ClipMesh.Play> plays = new ArrayList<>();
            final Stage stage = altar.stage();
            plays.add(switch (stage) {
                case SLEEP -> new ClipMesh.Play("sleep", 0);
                case WAKE -> new ClipMesh.Play("wake", time);
                case REST -> new ClipMesh.Play("rest", 0);
                case TAKE -> new ClipMesh.Play("take", time);
                case HOLD -> new ClipMesh.Play("hold", time % 2);
                case RELEASE -> new ClipMesh.Play("release", time);
            });
            if (stage != Stage.SLEEP) {
                plays.add(new ClipMesh.Play("idle", age % 6));
            }
            if (altar.sinceRefusal(partial) < 1) {
                plays.add(new ClipMesh.Play("refuse", Math.max(0, altar.sinceRefusal(partial))));
            }
            final float breath = 0.8f + 0.2f * Mth.sin(age * Mth.TWO_PI / 6);
            final float shine = stage == Stage.SLEEP ? 0.25f : stage == Stage.WAKE ? Mth.clampedLerp(0.25f, 0.8f, time / 2.6f)
                    : stage == Stage.TAKE || stage == Stage.HOLD ? 1 : breath;
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            HAND.draw(pose, buffers, light, shine, plays.toArray(ClipMesh.Play[]::new));
            pose.popPose();
        }

        @Override
        public int getViewDistance() {
            return 128;
        }

        @Override
        public AABB getRenderBoundingBox(BeckoningAltarBlockEntity altar) {
            return new AABB(altar.getBlockPos()).inflate(1.5, 0, 1.5).expandTowards(0, 2, 0);
        }
    }

    private static final class Item extends BlockEntityWithoutLevelRenderer {
        Item() {
            super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            pose.pushPose();
            pose.translate(0.5, 0, 0.5);
            HAND.draw(pose, buffers, light, 1, new ClipMesh.Play("rest", 0));
            pose.popPose();
        }
    }

    private static final class Host extends FootRiftRenderer<RiftHostEntity> {
        Host(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(RiftHostEntity host, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            final float time = HostVoice.time();
            if (time < 0) {
                return;
            }
            final Vec3 offset = host.offset();
            pose.pushPose();
            pose.translate(offset.x, offset.y, offset.z);
            super.render(host, yaw, partial, pose, buffers, light);
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                // the depth of the rift first: it hides what has not come out yet
                source.endBatch();
            }
            if (host.closing(partial) > 0.3f) {
                // nothing of it stays outside once the rift closes
                pose.popPose();
                return;
            }
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(180 - host.getYRot()));
            pose.scale(GIANT, GIANT, GIANT);
            CREATURE.draw(pose, buffers, LightTexture.pack(10, 13), 1, pose.last().pose(), new ClipMesh.Play("welcome", time));
            final PoseStack.Pose fist = time < HostVoice.UP ? CREATURE.bone(CREATURE.poses(pose, new ClipMesh.Play("welcome", Math.min(time, HostVoice.RELEASE))), "hand_right") : null;
            final boolean out = fist != null && pose.last().pose().invert(new Matrix4f()).transformPosition(fist.pose().transformPosition(new Vector3f(FIST))).z < 0;
            pose.popPose();
            if (out) {
                // back to the host itself: their landing place is right under it
                pose.pushPose();
                pose.translate(-offset.x, -offset.y, -offset.z);
                guest(host, time, partial, fist, pose, buffers);
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** The guest in the fist of the Creature, then in the air, then on the ground: on the server they are standing there from the start. */
    private static void guest(RiftHostEntity host, float time, float partial, PoseStack.Pose fist, PoseStack pose, MultiBufferSource buffers) {
        final Player player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }
        final float half = player.getBbHeight() / 2;
        final Matrix4f here = pose.last().pose();
        final Vector3f held = here.invert(new Matrix4f()).transformPosition(fist.pose().transformPosition(new Vector3f(FIST)));
        // head on the side of the thumb, looking where the fingers point
        final Quaternionf turn = fist.pose().getUnnormalizedRotation(new Quaternionf()).rotateZ(-Mth.HALF_PI).rotateY(Mth.PI);
        final Vector3f at = new Vector3f(held);
        final Vector3f feet = player.getPosition(partial).subtract(host.getPosition(partial)).toVector3f();
        final Quaternionf standing = new Quaternionf().rotateY(-player.yBodyRot * Mth.DEG_TO_RAD);
        if (time >= HostVoice.LANDS) {
            // flat on their back, a small bounce, then up
            final float since = time - HostVoice.LANDS, rise = (float) Mth.smoothstep(Mth.clamp((since - LIES) / (HostVoice.UP - HostVoice.LANDS - LIES), 0, 1));
            final float bounce = since < 0.3f ? 0.35f * Mth.sin(since / 0.3f * Mth.PI) : 0;
            at.set(feet).add(0, Mth.lerp(rise, LYING, half) + bounce, 0);
            turn.set(tumble(host, Mth.HALF_PI * (1 - rise))).mul(standing);
        } else if (time > HostVoice.RELEASE) {
            final float f = (time - HostVoice.RELEASE) / (HostVoice.LANDS - HostVoice.RELEASE);
            at.set(Mth.lerp(f, held.x, feet.x), Mth.lerp(f * f, held.y, feet.y + LYING), Mth.lerp(f, held.z, feet.z));
            turn.slerp(standing, Math.min(1, f * 1.5f));
            turn.premul(tumble(host, f * 2.5f * Mth.PI));
        }
        final EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(turn);
        pose.mulPose(Axis.YP.rotationDegrees(player.yBodyRot));
        pose.translate(0, -half, 0);
        showing = true;
        // straight to their renderer: no shadow in mid-air
        dispatcher.getRenderer(player).render(player, 0, partial, pose, buffers, dispatcher.getPackedLightCoords(player, partial));
        showing = false;
        pose.popPose();
    }

    /** Head first away from the rift. */
    private static Quaternionf tumble(RiftHostEntity host, float angle) {
        final Vec3 away = host.normal();
        return new Quaternionf().rotateAxis(angle, (float) away.z, 0, (float) -away.x);
    }

    private static Vec3 body(Entity victim, float partial) {
        return victim.getPosition(partial).add(0, victim.getBbHeight() / 2, 0);
    }

    private static final class Ritual extends FootRiftRenderer<RitualRiftEntity> {
        Ritual(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(RitualRiftEntity rift, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            super.render(rift, yaw, partial, pose, buffers, light);
            final Entity victim = rift.victim();
            if (victim == null || !rift.isOpen()) {
                HUNTING.remove(rift);
                return;
            }
            HUNTING.add(rift);
            if (buffers instanceof MultiBufferSource.BufferSource source) {
                source.endBatch();
            }
            final Vec3 body = body(victim, partial), along = body.subtract(rift.position()).normalize();
            final float age = rift.age(partial);
            final Vec3 grip = rift.grip(age, body).subtract(rift.position());
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees((rift.side(body) > 0 ? 180 : 0) - rift.getYRot()));
            final Matrix4f wall = new Matrix4f(pose.last().pose());
            pose.popPose();
            pose.pushPose();
            pose.translate(grip.x, grip.y, grip.z);
            pose.mulPose(Axis.YP.rotation((float) Math.atan2(-along.x, -along.z)));
            pose.mulPose(Axis.XP.rotation((float) Math.asin(along.y)));
            pose.scale(GRASPING, GRASPING, GRASPING);
            pose.translate(-HOLLOW.x / 16, -HOLLOW.y / 16, -HOLLOW.z / 16);
            GRASP.draw(pose, buffers, LightTexture.pack(10, 13), 1, wall, new ClipMesh.Play("grasp", age / 20));
            pose.popPose();
        }
    }

    /** Whoever the hand holds is drawn in it, although their body has not left the ground. */
    @EventBusSubscriber(modid = TheRift.MOD_ID, value = Dist.CLIENT)
    public static final class Held {
        private Held() {
        }

        @SubscribeEvent
        public static void onRender(RenderPlayerEvent.Pre event) {
            final Player player = event.getEntity();
            if (player == Minecraft.getInstance().player && !showing && HostVoice.carries()) {
                event.setCanceled(true);
                return;
            }
            for (RitualRiftEntity rift : HUNTING) {
                final float age = rift.age(event.getPartialTick());
                if (rift.isRemoved() || rift.victim() != player || !RitualRiftEntity.holds(age)) {
                    continue;
                }
                final Vec3 body = body(player, event.getPartialTick()), grip = rift.grip(age, body);
                if (grip.subtract(rift.position()).dot(rift.normal()) * rift.side(body) < 0) {
                    // on the other side already
                    event.setCanceled(true);
                } else {
                    event.getPoseStack().translate(grip.x - body.x, grip.y - body.y, grip.z - body.z);
                }
                return;
            }
        }
    }
}
