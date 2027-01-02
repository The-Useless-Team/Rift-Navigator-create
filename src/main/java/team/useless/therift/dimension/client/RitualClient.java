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
            pose.popPose();
            pose.popPose();
        }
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
