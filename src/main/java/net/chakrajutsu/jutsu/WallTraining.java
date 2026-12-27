package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.item.KunaiItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Тренировка ходьбы по стене на Академии: ступни соскальзывают, и за каждую попытку растёт контроль — тем больше, чем выше поднялся.
 * Соскальзывая, можно ударить кунаем по стене: на ней остаётся зарубка (трещина на блоке, минуту), а следующая попытка учит в BOOST раз сильнее.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class WallTraining {
    /** Контроль за блок подъёма, больше CLIMB_MAX блоков не считается; во сколько раз сильнее попытка после зарубки. */
    private static final float PER_BLOCK = 0.00015f, CLIMB_MAX = 8f;
    public static final float BOOST = 1.5f;
    /** Сколько тиков после соскальзывания можно ударить кунаем; дальше какого расстояния до блока не достать. */
    private static final int MARK_WINDOW = 20;
    private static final double REACH = 6;
    /** Сколько живёт зарубка и как часто сервер напоминает клиентам о трещине (те сами стирают её через 400 тиков). */
    private static final int MARK_TIME = 1200, REFRESH = 100, CRACK = 3;

    private record Mark(ResourceKey<Level> level, BlockPos pos, int id, long until) {}

    private static final List<Mark> MARKS = new ArrayList<>();
    private static int nextId = -1_000_000;

    /** Множитель тренировки на стене: после зарубки попытка учит сильнее. */
    public static float boost(CastState st) {
        return st.wallMarked ? BOOST : 1f;
    }

    public static void onSlip(ServerPlayer player, float climbed) {
        CastState st = player.getData(ModAttachments.CAST);
        float up = Float.isFinite(climbed) ? Math.max(0f, Math.min(CLIMB_MAX, climbed)) : 0f;
        player.getData(ModAttachments.CHAKRA).trainControl(PER_BLOCK * up * boost(st));
        player.getData(ModAttachments.CHAKRA).practiceVolume(PER_BLOCK * up * boost(st));
        st.wallMarked = false;
        st.slipAt = player.level().getGameTime();
    }

    public static void onMark(ServerPlayer player, BlockPos pos) {
        CastState st = player.getData(ModAttachments.CAST);
        ServerLevel level = player.serverLevel();
        long now = level.getGameTime();
        if (now - st.slipAt > MARK_WINDOW || !(player.getMainHandItem().getItem() instanceof KunaiItem)) return;
        if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > REACH * REACH) return;
        BlockState block = level.getBlockState(pos);
        if (block.isAir() || !block.isSolidRender(level, pos)) return;
        st.slipAt = -1000; // одна зарубка на попытку
        st.wallMarked = true;
        int id = nextId--;
        MARKS.add(new Mark(level.dimension(), pos.immutable(), id, now + MARK_TIME));
        level.destroyBlockProgress(id, pos, CRACK);
        player.swing(InteractionHand.MAIN_HAND, true);
        Vec3 c = Vec3.atCenterOf(pos), at = c.add(player.getEyePosition().subtract(c).normalize().scale(0.55));
        net.chakrajutsu.effect.Fx.send(level, new BlockParticleOption(ParticleTypes.BLOCK, block), at.x, at.y, at.z, 8, 0.1, 0.1, 0.1, 0.05);
        level.playSound(null, pos, SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.7f, 1.4f);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || MARKS.isEmpty()) return;
        long now = level.getGameTime();
        MARKS.removeIf(m -> {
            if (m.level != level.dimension()) return false;
            boolean gone = now >= m.until || level.getBlockState(m.pos).isAir();
            if (gone) level.destroyBlockProgress(m.id, m.pos, -1);
            else if ((now - m.until) % REFRESH == 0) level.destroyBlockProgress(m.id, m.pos, CRACK);
            return gone;
        });
    }

    private WallTraining() {}
}