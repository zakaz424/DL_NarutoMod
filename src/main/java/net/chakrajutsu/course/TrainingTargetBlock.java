package net.chakrajutsu.course;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.chakrajutsu.course.TargetDisc.Mount;
import net.chakrajutsu.network.TargetFlashPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Тренировочная мишень (0.9.1.7, автор 26.12: «добавьте тренировочную мишень для бросков кунаев… что б её можно было разместить как прямо на стену
 * (как мишень для дарца), так и поставить на ножки под небольшим углом напол, или опдвесить под потолком и в углах»). Белый круглый диск,
 * крепление выбирается само по месту (Mount): на стену плоско, на пол на ножках, под потолок на верёвках, в угол двух стен под 45°; лицом к игроку.
 * Кунаи, сюрикены и стрелы втыкаются в тонкий диск (форма TargetDisc) и достаются обычным подбором. Попадание в лицо: кольцо по расстоянию
 * от центра в плоскости диска, короткая вспышка кольца у всех рядом, звук выше к центру, сигнал красного камня по кольцу, как у ванильной мишени.
 * Своя чакра — пятно TargetMark у лица: видно Птицей и сквозь стены, на него сводится прицел кунаев. Сюрикендзюцу растёт за попадание
 * бросившего (learn); от раздатчика ничего.
 */
public class TrainingTargetBlock extends HorizontalDirectionalBlock implements EntityBlock {
    public static final MapCodec<TrainingTargetBlock> CODEC = simpleCodec(TrainingTargetBlock::new);
    public static final EnumProperty<Mount> MOUNT = EnumProperty.create("mount", Mount.class);
    public static final IntegerProperty POWER = BlockStateProperties.POWER;
    /** Мишень на ножках повёрнута ещё на 45° по часовой от FACING (автор 26.12: «стоящую разворачивать на 45 градусов в любую сторону»). */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty DIAG = net.minecraft.world.level.block.state.properties.BooleanProperty.create("diagonal");
    private static final int[] SIGNAL = {15, 11, 7, 4, 1};
    private static final int PULSE = 8;

    public TrainingTargetBlock(Properties p) {
        super(p);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MOUNT, Mount.WALL).setValue(POWER, 0).setValue(DIAG, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, MOUNT, POWER, DIAG);
    }

    /** Крепление по месту: щёлкнул по полу — на ножках, по потолку — на верёвках, по стене — плоско, а если рядом вторая стена — в угол. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction face = ctx.getClickedFace(), toPlayer = ctx.getHorizontalDirection().getOpposite();
        if (face == Direction.UP) { // на ножках: лицом к игроку с шагом 45°
            int eighth = Math.floorMod(Math.round((ctx.getRotation() + 180f) / 45f), 8); // 0 — лицом на юг (к игроку, что смотрит на север)
            Direction base = Direction.from2DDataValue(eighth / 2);
            return defaultBlockState().setValue(MOUNT, Mount.FLOOR).setValue(FACING, base).setValue(DIAG, eighth % 2 == 1);
        }
        if (face == Direction.DOWN) return defaultBlockState().setValue(MOUNT, Mount.CEILING).setValue(FACING, toPlayer);
        Level level = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        // Угол «север» прижат к стенам на юге и западе: для лица F стены — F.opposite и F.counterClockWise.
        if (wall(level, pos, face.getCounterClockWise())) return defaultBlockState().setValue(MOUNT, Mount.CORNER).setValue(FACING, face);
        if (wall(level, pos, face.getClockWise())) return defaultBlockState().setValue(MOUNT, Mount.CORNER).setValue(FACING, face.getCounterClockWise());
        return defaultBlockState().setValue(MOUNT, Mount.WALL).setValue(FACING, face);
    }

    private static boolean wall(Level level, BlockPos pos, Direction side) {
        BlockPos at = pos.relative(side);
        return level.getBlockState(at).isFaceSturdy(level, at, side.getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return TargetDisc.shape(state.getValue(MOUNT), state.getValue(FACING), state.getValue(DIAG));
    }

    /** Shift + ПКМ пустой рукой по мишени на ножках — поворот на 45° по часовой; воткнутые кунаи и стрелы едут вместе с диском. */
    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, BlockHitResult hit) {
        if (state.getValue(MOUNT) != Mount.FLOOR || !player.isShiftKeyDown()) return net.minecraft.world.InteractionResult.PASS;
        if (level instanceof ServerLevel server) turn(server, pos, state);
        return net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide);
    }

    public static BlockState turned(BlockState state) {
        boolean diag = state.getValue(DIAG);
        return diag ? state.setValue(DIAG, false).setValue(FACING, state.getValue(FACING).getClockWise()) : state.setValue(DIAG, true);
    }

    static void turn(ServerLevel level, BlockPos pos, BlockState state) {
        Mount m = state.getValue(MOUNT);
        Direction f = state.getValue(FACING);
        boolean d = state.getValue(DIAG);
        var stuck = level.getEntitiesOfClass(net.minecraft.world.entity.projectile.AbstractArrow.class, new net.minecraft.world.phys.AABB(pos).inflate(0.6));
        level.setBlock(pos, turned(state), Block.UPDATE_ALL);
        for (var a : stuck) {
            Vec3 at = TargetDisc.turn45(a.position(), pos, m, f, d);
            a.setPos(at.x, at.y, at.z);
            a.setYRot(a.getYRot() - 45f); // у стрел рысканье считается atan2(vx, vz): по часовой — минус
            a.yRotO = a.getYRot();
        }
        if (level.getBlockEntity(pos) instanceof TrainingTargetBlockEntity be) be.moved();
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    @Override
    protected void onProjectileHit(Level level, BlockState state, BlockHitResult hit, Projectile projectile) {
        if (!(level instanceof ServerLevel server)) return;
        Mount m = state.getValue(MOUNT);
        Direction f = state.getValue(FACING);
        boolean d = state.getValue(DIAG);
        if (projectile.getDeltaMovement().dot(TargetDisc.normal(m, f, d)) >= 0) return; // в спину или по краю
        BlockPos pos = hit.getBlockPos();
        int ring = TargetDisc.ring(hit.getLocation(), pos, m, f, d);
        server.setBlock(pos, state.setValue(POWER, SIGNAL[ring]), Block.UPDATE_ALL);
        server.scheduleTick(pos, this, PULSE);
        float pitch = 0.7f + 0.3f * (TargetDisc.RINGS.length - ring); // ближе к центру — выше
        server.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.45f, pitch);
        PacketDistributor.sendToPlayersTrackingChunk(server, new net.minecraft.world.level.ChunkPos(pos), new TargetFlashPayload(pos, ring));
        if (projectile.getOwner() instanceof ServerPlayer p && !(p instanceof net.neoforged.neoforge.common.util.FakePlayer)) learn(p, pos, ring);
    }

    // ------------------------------------------------------------------ рост сюрикендзюцу

    /**
     * За попадание: LEARN_HIT·(0,4…1 по кольцу) — у точки 60% того, что даёт попадание во врага (ThrownKunai: 0,003). Ближе CLOSE блоков
     * частые попадания дают всё меньше: ×1/(1 + REPEAT·n), n — сколько таких было за последние REPEAT_TICKS. Мимо колец — ничего.
     */
    public static final float LEARN_HIT = 0.0018f, REPEAT = 0.5f;
    public static final double CLOSE = 6;
    public static final long REPEAT_TICKS = 2400;
    private static final java.util.Map<java.util.UUID, java.util.ArrayDeque<Long>> CLOSE_HITS = new java.util.HashMap<>();

    public static float learnFor(int ring, double distance, int recentClose) {
        if (ring >= TargetDisc.RINGS.length) return 0f;
        float k = 0.4f + 0.6f * (TargetDisc.RINGS.length - 1 - ring) / (TargetDisc.RINGS.length - 1);
        float f = distance < CLOSE ? 1f / (1f + REPEAT * recentClose) : 1f;
        return LEARN_HIT * k * f;
    }

    private static void learn(ServerPlayer p, BlockPos pos, int ring) {
        long now = p.serverLevel().getGameTime();
        double dist = p.getEyePosition().distanceTo(Vec3.atCenterOf(pos));
        var q = CLOSE_HITS.computeIfAbsent(p.getUUID(), u -> new java.util.ArrayDeque<>());
        while (!q.isEmpty() && now - q.peekFirst() > REPEAT_TICKS) q.pollFirst();
        float gain = learnFor(ring, dist, q.size());
        if (gain > 0f) p.getData(net.chakrajutsu.chakra.ModAttachments.CHAKRA).trainShuriken(gain);
        if (dist < CLOSE) q.addLast(now);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getValue(POWER) != 0) level.setBlock(pos, state.setValue(POWER, 0), Block.UPDATE_ALL);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWER);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TrainingTargetBlockEntity(pos, state);
    }
}
