package team.useless.therift.dimension.content;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import team.useless.therift.TheRift;
import team.useless.therift.dimension.entity.ReefCreatures;
import team.useless.therift.dimension.entity.RiftCreatures;
import team.useless.therift.dimension.ritual.RitualContent;
import team.useless.therift.dimension.town.TownContent;

/**
 * Creative tabs of the dimension, split by use (asked by the team on 2 January 2027: a single tab had become too crowded).
 * Each content class keeps its own list, in registration order; the tabs are filled here. A list shared between two tabs is
 * cut by a rule and its opposite, so a new item always lands somewhere. An item may be in two tabs, never twice in one.
 */
public final class CreativeTabs {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TheRift.MOD_ID);
    /** Stones shaped by hand: with the building blocks, the raw ones stay with nature. */
    private static final Set<String> SHAPED = Set.of("polished_rift_slate", "rift_slate_bricks", "bone_planks");
    private static final List<String> THEMES = List.of("reef", "forest", "crystal", "abyss");

    /** The tab shown before the next one; the first comes after the navigation. */
    private static ResourceKey<CreativeModeTab> previous = ResourceKey.create(Registries.CREATIVE_MODE_TAB, TheRift.id("navigation"));

    static {
        tab("machines", () -> MachineContent.RIFT_WORKSHOP, CreativeTabs::machines);
        tab("equipment", () -> ItemContent.CRYSTAL_SHIELD, CreativeTabs::equipment);
        tab("materials", () -> ItemContent.RIFT_CRYSTAL, CreativeTabs::materials);
        tab("nature", () -> TerrainContent.RIFT_GRASS_BLOCK, CreativeTabs::nature);
        tab("building", () -> DecoContent.RIFTSTONE_BRICKS, CreativeTabs::building);
        tab("decoration", () -> item("castaway_table"), CreativeTabs::decoration);
        tab("dungeons", () -> DungeonContent.DUNGEON_MECHANISM, CreativeTabs::dungeons);
        tab("creatures", () -> item("sky_whale_spawn_egg"), CreativeTabs::creatures);
    }

    private CreativeTabs() {
    }

    public static void register(IEventBus modBus) {
        TABS.register(modBus);
    }

    private static void machines(Fill tab) {
        tab.some(RiggingContent.TAB_ORDER, CreativeTabs::isBench);
        tab.all(MachineContent.TAB_ORDER);
        for (Supplier<RiftCellItem> cell : List.<Supplier<RiftCellItem>>of(EnergyContent.RIFT_CELL, EnergyContent.RIFT_CELL_REINFORCED)) {
            tab.output.accept(RiftCellItem.full(cell.get()));
            tab.output.accept(cell.get());
        }
        tab.output.accept(TownContent.DESK_ITEM);
        QuarterContent.BY_SERVICE.values().forEach(tab.output::accept);
        tab.output.accept(CastawayContent.TRUNK_ITEM);
        tab.output.accept(ItemContent.BLUEPRINT);
        MachineContent.BLUEPRINTS.forEach(machine -> tab.output.accept(BlueprintItem.of(TheRift.id(machine))));
    }

    private static void equipment(Fill tab) {
        CastawayContent.ARMOR.forEach(tab.output::accept);
        tab.output.accept(CastawayContent.BLADE);
        CastawayContent.TOOLS.forEach(tab.output::accept);
        tab.some(ItemContent.TAB_ORDER, item -> !isMaterial(item) && item != ItemContent.BLUEPRINT.get());
        tab.output.accept(WakingStoneContent.MAP);
        tab.output.accept(WakingStoneContent.ITEM);
        tab.output.accept(WakingStoneContent.WAYFARER_ITEM);
    }

    private static void materials(Fill tab) {
        tab.some(ItemContent.TAB_ORDER, item -> isMaterial(item) && !isFood(item));
        tab.some(CrystalContent.TAB_ORDER, item -> !(item instanceof BlockItem));
        tab.all(AlloyContent.TAB_ORDER);
        tab.output.accept(EnergyContent.RIFT_CORE);
        tab.some(FloraContent.TAB_ORDER, item -> !(item instanceof BlockItem) || isFood(item));
        for (List<? extends Supplier<? extends Item>> list : List.of(ItemContent.TAB_ORDER, RiftCreatures.TAB_ORDER, ReefCreatures.TAB_ORDER)) {
            tab.some(list, CreativeTabs::isFood);
        }
    }

    private static void nature(Fill tab) {
        tab.all(TerrainContent.TAB_ORDER);
        tab.some(WoodContent.TAB_ORDER, item -> item.builtInRegistryHolder().is(ItemTags.LOGS) || item.builtInRegistryHolder().is(ItemTags.LEAVES)
                || item.builtInRegistryHolder().is(ItemTags.SAPLINGS));
        tab.some(CrystalContent.TAB_ORDER, item -> item instanceof BlockItem);
        tab.some(FloraContent.TAB_ORDER, item -> item instanceof BlockItem);
        tab.all(MechanicsContent.TAB_ORDER);
        tab.some(BiomeContent.TAB_ORDER, item -> !isShaped(item));
        tab.all(ReefContent.TAB_ORDER);
    }

    private static void building(Fill tab) {
        tab.all(DecoContent.TAB_ORDER);
        tab.all(WoodContent.TAB_ORDER);
        // each stone of the biomes before its slab, stairs and wall
        BiomeContent.CUTS.forEach((base, cuts) -> {
            tab.output.accept(item(BuiltInRegistries.ITEM.containsKey(TheRift.id(base)) ? base : base + "s"));
            cuts.forEach(tab.output::accept);
        });
        tab.all(VillageContent.TAB_ORDER);
        tab.some(RiggingContent.TAB_ORDER, CreativeTabs::isCanvas);
        tab.all(TravelContent.TAB_ORDER);
    }

    /** Furniture, signs, rigging: what dresses a house or a ship. Canvas is with the building blocks, benches with the machines. */
    private static void decoration(Fill tab) {
        tab.some(RiggingContent.TAB_ORDER, item -> !isCanvas(item) && !isBench(item));
    }

    /** The temple, then one dungeon after the other, its bricks then its own pieces; what they share comes last. */
    private static void dungeons(Fill tab) {
        tab.all(TempleContent.TAB_ORDER);
        for (String theme : THEMES) {
            tab.some(DungeonContent.TAB_ORDER, item -> theme.equals(theme(item)));
            tab.all(switch (theme) {
                case "reef" -> ReefDungeonContent.TAB_ORDER;
                case "forest" -> WorkshopContent.TAB_ORDER;
                case "crystal" -> CrystalDungeonContent.TAB_ORDER;
                default -> AbyssDungeonContent.TAB_ORDER;
            });
        }
        tab.some(DungeonContent.TAB_ORDER, item -> theme(item) == null);
        tab.output.accept(RitualContent.ALTAR_ITEM);
    }

    private static void creatures(Fill tab) {
        tab.some(RiftCreatures.TAB_ORDER, item -> !isFood(item));
        tab.some(ReefCreatures.TAB_ORDER, item -> !isFood(item));
        tab.output.accept(InvasionContent.GRAFT_ITEM);
    }

    private static boolean isCanvas(Item item) {
        return name(item).contains("airship_canvas");
    }

    private static boolean isBench(Item item) {
        return item instanceof BlockItem block && block.getBlock() instanceof team.useless.therift.dimension.bench.BenchBlock;
    }

    /** Plain items, without any use of their own: what gear and tools are not. */
    private static boolean isMaterial(Item item) {
        return item.getClass() == Item.class;
    }

    private static boolean isFood(Item item) {
        return item.components().has(DataComponents.FOOD);
    }

    private static boolean isShaped(Item item) {
        return SHAPED.contains(name(item)) || BiomeContent.CUTS.values().stream().anyMatch(cuts -> cuts.stream().anyMatch(block -> block.asItem() == item));
    }

    private static String theme(Item item) {
        final String name = name(item);
        return THEMES.stream().filter(theme -> name.contains(theme + "_dungeon")).findFirst().orElse(null);
    }

    private static String name(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    private static Item item(String name) {
        final ResourceLocation id = TheRift.id(name);
        return BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalStateException("No item " + id));
    }

    private static void tab(String name, Supplier<ItemLike> icon, Consumer<Fill> content) {
        final ResourceKey<CreativeModeTab> before = previous;
        previous = TABS.register(name, () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.therift." + name))
                .icon(() -> new ItemStack(icon.get()))
                .withTabsBefore(before)
                .displayItems((params, output) -> content.accept(new Fill(output)))
                .build()).getKey();
    }

    private record Fill(CreativeModeTab.Output output) {
        void all(List<? extends Supplier<? extends Item>> items) {
            items.forEach(item -> output.accept(item.get()));
        }

        void some(List<? extends Supplier<? extends Item>> items, Predicate<Item> rule) {
            items.stream().map(Supplier::get).filter(rule).forEach(output::accept);
        }
    }
}
