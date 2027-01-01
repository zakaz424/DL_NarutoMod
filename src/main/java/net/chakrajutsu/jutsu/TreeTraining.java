package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.TreePayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * «Три звезды» у дерева (0.9.1.10, автор 01.01: «у дерева, без новых анимаций; растут ХП; три удара предплечьем, третий снизу, потом другая рука;
 * видишь палочку и рисуешь защитой свою поперёк — крестик»). Пустая рука, ствол ближе treeReach блоков и не ниже двух брёвен, ПКМ по стволу —
 * начать (client.TreeTrain). На коре зарубка: снизу, сверху, снизу; зажав атаку тайдзюцу (ПКМ), проводишь мышью свою черту поперёк. Три удара правой,
 * три левой — серия. Попал: глухой стук, шорох и листья из кроны; мимо или не в ритм — сухой шлепок, ритм заново. Урона нет, дерево цело, чакра не
 * тратится. Чистая серия: treeStrength к телесной силе и немного сытости; серию быстрее treeMinSeries секунд сервер не засчитывает. Выход:
 * отойти, удар, урон, смерть, смена измерения, выход из игры, снова ПКМ по стволу (клиент).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class TreeTraining {
    private TreeTraining() {}

    public static final int BY_PLAYER = 0, MOVED = 1, HURT = 2, GONE = 3;
    static final int STRIKES = 6;

    static final class Session {
        BlockPos pos;
        Vec3 from;
        long seriesStart = -1;
        int hits, clean;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, Integer> SEEN = new HashMap<>();

    static Session session(ServerPlayer p) {
        return SESSIONS.get(p.getUUID());
    }

    public static boolean active(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    /** Ствол для тренировки: бревно, над или под ним ещё бревно. */
    public static boolean trunk(net.minecraft.world.level.Level level, BlockPos pos) {
        return level.getBlockState(pos).is(BlockTags.LOGS) && (level.getBlockState(pos.above()).is(BlockTags.LOGS) || level.getBlockState(pos.below()).is(BlockTags.LOGS));
    }

    public static void received(ServerPlayer p, TreePayload m) {
        Session s = SESSIONS.get(p.getUUID());
        switch (m.op()) {
            case TreePayload.START -> start(p, m.pos());
            case TreePayload.EXIT -> { if (s != null) stop(p, BY_PLAYER); }
            case TreePayload.STRIKE -> { if (s != null) strike(p, s, m.value() != 0, m.side()); }
            case TreePayload.SERIES -> { if (s != null) series(p, s); }
            default -> {}
        }
    }

    static void start(ServerPlayer p, BlockPos pos) {
        if (active(p) || PaperTraining.active(p) || ControlDrill.active(p)) return;
        if (!p.getMainHandItem().isEmpty() || !trunk(p.level(), pos)) return;
        if (p.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > ServerConfig.treeReach() + 0.9) return;
        Session s = new Session();
        s.pos = pos.immutable();
        s.from = p.position();
        SESSIONS.put(p.getUUID(), s);
        int seen = SEEN.getOrDefault(p.getUUID(), 0);
        PacketDistributor.sendToPlayer(p, new TreePayload(TreePayload.BEGIN, s.pos, 0, seen < 3 ? 1 : 0));
    }

    static void strike(ServerPlayer p, Session s, boolean hit, int side) {
        ServerLevel level = (ServerLevel) p.level();
        Vec3 at = Vec3.atCenterOf(s.pos);
        if (!hit) {
            s.hits = 0;
            s.seriesStart = -1;
            level.playSound(null, at.x, at.y, at.z, SoundEvents.PLAYER_ATTACK_WEAK, SoundSource.PLAYERS, 0.6f, 1.3f);
            return;
        }
        if (s.hits == 0) s.seriesStart = level.getGameTime();
        s.hits++;
        p.swing(side == 0 ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND, true);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 1.0f, 0.55f);
        level.playSound(null, at.x, at.y + 2.5, at.z, SoundEvents.AZALEA_LEAVES_HIT, SoundSource.BLOCKS, 0.7f, 0.8f);
        // Листья из кроны: ближайшая листва над стволом, иначе дубовая.
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState();
        for (int dy = 2; dy < 9; dy++) {
            BlockState b = level.getBlockState(s.pos.above(dy));
            if (b.is(BlockTags.LEAVES)) { leaves = b; break; }
        }
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, leaves), at.x, at.y + 3.0, at.z, 6, 1.2, 0.4, 1.2, 0.02);
    }

    static void series(ServerPlayer p, Session s) {
        long now = p.level().getGameTime();
        boolean honest = s.hits >= STRIKES && s.seriesStart >= 0 && now - s.seriesStart >= (long) (ServerConfig.treeMinSeries() * 20);
        s.hits = 0;
        s.seriesStart = -1;
        if (!honest) return;
        s.clean++;
        p.getData(ModAttachments.CHAKRA).trainStrength(ServerConfig.treeStrength());
        p.causeFoodExhaustion(ServerConfig.treeExhaustion());
        SEEN.merge(p.getUUID(), 1, Integer::sum);
    }

    public static void stop(ServerPlayer p, int reason) {
        if (SESSIONS.remove(p.getUUID()) == null) return;
        PacketDistributor.sendToPlayer(p, new TreePayload(TreePayload.STOP, BlockPos.ZERO, reason, 0));
    }

    static void tick(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        Vec3 d = p.position().subtract(s.from);
        if (d.x * d.x + d.z * d.z > 1.5 * 1.5) { stop(p, MOVED); return; }
        if (!p.getMainHandItem().isEmpty()) { stop(p, BY_PLAYER); return; }
        if (p.level().getGameTime() % 10 == 0 && !trunk(p.level(), s.pos)) stop(p, GONE);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p) && event.getNewDamage() > 0f) stop(p, HURT);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, BY_PLAYER);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, HURT);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, MOVED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }
}
