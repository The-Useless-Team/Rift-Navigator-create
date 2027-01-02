package team.useless.therift.dimension.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import team.useless.therift.TheRift;
import team.useless.therift.dimension.ritual.BeckoningAltarBlockEntity;
import team.useless.therift.dimension.ritual.BeckoningAltarBlockEntity.Stage;
import team.useless.therift.dimension.ritual.RiftHostEntity;
import team.useless.therift.dimension.ritual.RitualContent;

/** Drawing of the ritual: the hand of the altar, in the world and as an item, and the Creature leaning out of its rift. */
@EventBusSubscriber(modid = TheRift.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class RitualClient {
    private static final ClipMesh HAND = new ClipMesh("beckoning_altar"), CREATURE = new ClipMesh("rift_host");
    /** One pixel of the model of the Creature is a quarter of a block. */
    private static final float GIANT = 4;

    private RitualClient() {
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(RitualContent.ALTAR_BE.get(), context -> new Altar());
        event.registerEntityRenderer(RitualContent.HOST.get(), Host::new);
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

    private static final class Host extends NaturalRiftRenderer<RiftHostEntity> {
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
            CREATURE.draw(pose, buffers, LightTexture.pack(10, 13), 1, true, new ClipMesh.Play("welcome", time));
            pose.popPose();
            pose.popPose();
        }
    }
}
