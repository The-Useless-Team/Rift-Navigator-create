package team.useless.therift.dimension.ritual;

import team.useless.therift.TheRift;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Forcing one's way into The Rift (asked by the beta testers, form chosen by the team on 2 January 2027): an altar shaped like the Creature's
 * hand, found in small ruins on the outer islands of the End. Models: {@code blockbench/ritual}, exported by {@code tools/make_ritual.py}.
 */
public final class RitualContent {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TheRift.MOD_ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TheRift.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, TheRift.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TheRift.MOD_ID);
    private static final DeferredRegister<StructureType<?>> STRUCTURES = DeferredRegister.create(Registries.STRUCTURE_TYPE, TheRift.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, TheRift.MOD_ID);

    /** Only found in its ruins: unbreakable, every player of a server must be able to use it. */
    public static final DeferredBlock<BeckoningAltarBlock> ALTAR = BLOCKS.registerBlock("beckoning_altar", BeckoningAltarBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(-1, 3600000).noLootTable().sound(SoundType.DEEPSLATE)
                    .lightLevel(state -> 5).noOcclusion().pushReaction(PushReaction.BLOCK));
    public static final DeferredItem<BlockItem> ALTAR_ITEM = ITEMS.register("beckoning_altar", () -> new BlockItem(ALTAR.get(), new Item.Properties()) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("block.therift.beckoning_altar.hint").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
        }
    });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BeckoningAltarBlockEntity>> ALTAR_BE = BLOCK_ENTITIES.register("beckoning_altar",
            () -> BlockEntityType.Builder.of(BeckoningAltarBlockEntity::new, ALTAR.get()).build(null));

    /** The Creature welcoming those who came of their own accord: only exists during its scene. */
    public static final DeferredHolder<EntityType<?>, EntityType<RiftHostEntity>> HOST = ENTITIES.register("rift_host",
            () -> EntityType.Builder.<RiftHostEntity>of(RiftHostEntity::new, MobCategory.MISC).sized(0.5f, 0.5f)
                    .clientTrackingRange(12).updateInterval(20).noSave().noSummon().fireImmune().build("rift_host"));
    /** Opened by the altar. */
    public static final DeferredHolder<EntityType<?>, EntityType<RitualRiftEntity>> RIFT = ENTITIES.register("ritual_rift",
            () -> EntityType.Builder.<RitualRiftEntity>of(RitualRiftEntity::new, MobCategory.MISC).sized(0.5f, 0.5f)
                    .clientTrackingRange(12).updateInterval(20).noSave().fireImmune().build("ritual_rift"));

    public static final DeferredHolder<StructureType<?>, StructureType<AltarRuinStructure>> RUIN = STRUCTURES.register("altar_ruin", () -> () -> AltarRuinStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> RUIN_PIECE = PIECES.register("altar_ruin",
            () -> (StructurePieceType.ContextlessType) AltarRuinStructure.Piece::new);

    private RitualContent() {
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        ENTITIES.register(modBus);
        STRUCTURES.register(modBus);
        PIECES.register(modBus);
    }
}
