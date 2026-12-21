package net.chakrajutsu.course;

import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.ModItems;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Блоки мода: пока только трасса (старт, отметка, финиш) и её ключ. */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ChakraJutsuMod.MODID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ChakraJutsuMod.MODID);

    private static BlockBehaviour.Properties props(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(1.5f, 6f).sound(SoundType.STONE);
    }

    public static final DeferredBlock<CourseBlock> COURSE_START = BLOCKS.register("course_start", () -> new CourseBlock(CourseBlock.Kind.START, props(MapColor.COLOR_GREEN)));
    public static final DeferredBlock<CourseBlock> COURSE_CHECKPOINT = BLOCKS.register("course_checkpoint", () -> new CourseBlock(CourseBlock.Kind.CHECKPOINT, props(MapColor.COLOR_LIGHT_BLUE)));
    public static final DeferredBlock<CourseBlock> COURSE_FINISH = BLOCKS.register("course_finish", () -> new CourseBlock(CourseBlock.Kind.FINISH, props(MapColor.GOLD)));

    public static final DeferredItem<BlockItem> COURSE_START_ITEM = ModItems.ITEMS.registerSimpleBlockItem(COURSE_START);
    public static final DeferredItem<BlockItem> COURSE_CHECKPOINT_ITEM = ModItems.ITEMS.registerSimpleBlockItem(COURSE_CHECKPOINT);
    public static final DeferredItem<BlockItem> COURSE_FINISH_ITEM = ModItems.ITEMS.registerSimpleBlockItem(COURSE_FINISH);
    public static final DeferredItem<CourseKeyItem> COURSE_KEY = ModItems.ITEMS.register("course_key", () -> new CourseKeyItem(new Item.Properties().stacksTo(1)));

    @SuppressWarnings("DataFlowIssue")
    public static final Supplier<BlockEntityType<CourseBlockEntity>> COURSE_GATE = BLOCK_ENTITIES.register("course_gate",
            () -> BlockEntityType.Builder.of(CourseBlockEntity::new, COURSE_START.get(), COURSE_CHECKPOINT.get(), COURSE_FINISH.get()).build(null));

    private ModBlocks() {}
}
