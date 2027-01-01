package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.YinYang;
import net.chakrajutsu.item.SecondNature;
import net.chakrajutsu.network.PaperPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.Items;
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
 * Тренировка стихии листом обычной бумаги (0.9.1.10, автор 01.01). Бумага в руке, на Alt выбрана стихия (закрытая — только для тренировки),
 * колесо, ПКМ на Обезьяне — лист перед глазами, дальше R. Сама игра идёт у клиента (client.PaperTrain, своя на каждую стихию); сервер шлёт зерно
 * листа и близость к открытию (чем ближе, тем труднее), сам снимает чакру и бумагу и засчитывает удачный лист (SecondNature.sheetDone), только если
 * он длился не меньше paperMinSeconds, чакра на него правда ушла и попаданий хватает. Неудачный лист не в счёт и прогресса не отнимает; бумага
 * тратится в обоих случаях; итог виден ~2 с, потом следующий лист. Выход: снова ПКМ на Обезьяне (клиент), удар, урон, шаг в сторону, кончилась
 * чакра или бумага, смерть, смена измерения, выход из игры. Игры: ветер, вода, огонь, молния, земля (client.*Game).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class PaperTraining {
    private PaperTraining() {}

    /** Пауза после листа, в тиках: столько виден итог; после первого листа и после неудачного — дольше, чтобы рассмотреть (координатор 01.01). */
    public static final int RESULT_TICKS = 40, RESULT_LONG_TICKS = 60;
    /** Насколько можно сместиться от места, где начал, в блоках. */
    static final double MOVE_LIMIT = 1.0;

    static final class Session {
        Nature nature;
        Vec3 from;
        long sheetStart, nextAt = -1, stopAt = -1;
        int presses, sheets;
        float spent;
        boolean hold;
        int stopReason;
    }

    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    /** Для автотестов. */
    static Session session(ServerPlayer p) {
        return SESSIONS.get(p.getUUID());
    }

    public static boolean active(ServerPlayer p) {
        return SESSIONS.containsKey(p.getUUID());
    }

    /** Какие стихии уже можно учить листом (остальные — следующими этапами). */
    public static boolean ready(Nature n) {
        return n == Nature.WIND || n == Nature.WATER || n == Nature.FIRE || n == Nature.LIGHTNING || n == Nature.EARTH;
    }

    /** Сколько единиц игры нужно на удачный лист (сверка с тем, что прислал клиент) и идут ли они по нажатиям. */
    static int needHits(Nature n) {
        return switch (n) {
            case WIND -> ServerConfig.paperWindHits();
            case WATER -> ServerConfig.paperWaterPasses();
            case LIGHTNING -> ServerConfig.paperLightningSparks();
            default -> 1;
        };
    }

    static boolean byPresses(Nature n) {
        return n == Nature.WIND || n == Nature.LIGHTNING;
    }

    public static void received(ServerPlayer p, PaperPayload m) {
        Session s = SESSIONS.get(p.getUUID());
        switch (m.op()) {
            case PaperPayload.START -> start(p, Nature.byId(m.value()));
            case PaperPayload.EXIT -> { if (s != null) stop(p, PaperPayload.BY_PLAYER); }
            case PaperPayload.HOLD -> { if (s != null) s.hold = m.value() != 0; }
            case PaperPayload.PRESS -> { if (s != null && s.nextAt < 0) press(p, s); }
            case PaperPayload.DONE -> { if (s != null && s.nextAt < 0) done(p, s, m.value() != 0, (int) m.seed()); }
            default -> {}
        }
    }

    static boolean holdsPaper(ServerPlayer p) {
        return p.getMainHandItem().is(Items.PAPER);
    }

    static void start(ServerPlayer p, Nature n) {
        if (active(p)) return;
        String refuse = null;
        if (!holdsPaper(p)) refuse = "msg.chakrajutsu.paper.no_paper";
        else if (n == Nature.NONE) refuse = "msg.chakrajutsu.paper.pick";
        else if (Nature.isOpen(Nature.open(p.getData(ModAttachments.NATURE)), n)) refuse = "msg.chakrajutsu.paper.known";
        else if (!ready(n)) refuse = "msg.chakrajutsu.paper.soon";
        else if (p.getData(ModAttachments.CAST).faint || ControlDrill.active(p)) refuse = "msg.chakrajutsu.paper.busy";
        if (refuse != null) {
            p.displayClientMessage(Component.translatable(refuse, n.displayName()), true);
            PacketDistributor.sendToPlayer(p, PaperPayload.of(PaperPayload.STOP, PaperPayload.REFUSED));
            return;
        }
        Session s = new Session();
        s.nature = n;
        s.from = p.position();
        SESSIONS.put(p.getUUID(), s);
        pose(p, true);
        sheet(p, s);
    }

    /** Новый лист: зерно, близость к открытию и подсказка — на первых трёх листах вообще. */
    static void sheet(ServerPlayer p, Session s) {
        s.sheetStart = p.level().getGameTime();
        s.nextAt = -1;
        s.presses = 0;
        s.spent = 0f;
        int total = 0;
        for (Nature o : Nature.values()) if (o != Nature.NONE) total += SecondNature.done(p, o);
        PacketDistributor.sendToPlayer(p, new PaperPayload(PaperPayload.SHEET, s.nature.ordinal(), p.getRandom().nextLong(), SecondNature.closeness(p, s.nature), total < 3 ? 1 : 0));
    }

    static boolean pay(ServerPlayer p, Session s, float cost) {
        if (p.getAbilities().instabuild) return true;
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        if (!c.canGather(cost, YinYang.HAND)) return false;
        s.spent += c.drainChakra(cost, YinYang.HAND);
        return true;
    }

    static void press(ServerPlayer p, Session s) {
        s.presses++;
        if (!pay(p, s, ServerConfig.paperPressCost())) stop(p, PaperPayload.NO_CHAKRA);
    }

    static void done(ServerPlayer p, Session s, boolean success, int hits) {
        long now = p.level().getGameTime();
        if (!p.getAbilities().instabuild && holdsPaper(p)) p.getMainHandItem().shrink(1);
        boolean honest = now - s.sheetStart >= ServerConfig.paperMinSeconds() * 20L && hits >= needHits(s.nature) && (!byPresses(s.nature) || s.presses >= hits)
                && (s.spent > 0f || p.getAbilities().instabuild);
        s.nextAt = now + (s.sheets++ == 0 || !success || !honest ? RESULT_LONG_TICKS : RESULT_TICKS);
        if (!success || !honest) return;
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 1.4f);
        if (SecondNature.sheetDone(p, s.nature)) {
            StanceServer.syncNature(p);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.4f, 1.6f);
            p.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.opened", s.nature.displayName()), true);
            s.stopReason = PaperPayload.OPENED;
            s.stopAt = s.nextAt;
        }
    }

    public static void stop(ServerPlayer p, int reason) {
        if (SESSIONS.remove(p.getUUID()) == null) return;
        pose(p, false);
        PacketDistributor.sendToPlayer(p, PaperPayload.of(PaperPayload.STOP, reason));
        if (reason == PaperPayload.NO_CHAKRA) p.displayClientMessage(Component.translatable("msg.chakrajutsu.paper.no_chakra"), true);
        else if (reason == PaperPayload.NO_PAPER) p.displayClientMessage(Component.translatable("msg.chakrajutsu.paper.no_paper"), true);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p) tick(p);
    }

    static void tick(ServerPlayer p) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null) return;
        long now = p.level().getGameTime();
        if (s.stopAt >= 0 && now >= s.stopAt) { stop(p, s.stopReason); return; }
        Vec3 d = p.position().subtract(s.from);
        if (d.x * d.x + d.z * d.z > MOVE_LIMIT * MOVE_LIMIT) { stop(p, PaperPayload.MOVED); return; }
        if (s.nextAt >= 0) {
            if (now < s.nextAt) return;
            if (!holdsPaper(p)) { stop(p, PaperPayload.NO_PAPER); return; }
            sheet(p, s);
            return;
        }
        if (!holdsPaper(p)) { stop(p, PaperPayload.NO_PAPER); return; }
        if (s.hold && !pay(p, s, ServerConfig.paperFlowCost() / 20f)) stop(p, PaperPayload.NO_CHAKRA);
    }

    /** Лист перед глазами видят и другие: обе руки подняты (client.PaperTrain, поза предмета бумаги). */
    static void pose(ServerPlayer p, boolean on) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new PaperPayload(PaperPayload.POSE, p.getId(), 0L, 0f, on ? 1 : 0));
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer t && active(t) && event.getEntity() instanceof ServerPlayer viewer)
            PacketDistributor.sendToPlayer(viewer, new PaperPayload(PaperPayload.POSE, t.getId(), 0L, 0f, 1));
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p) && event.getNewDamage() > 0f) stop(p, PaperPayload.HURT);
    }

    @SubscribeEvent
    public static void onAttack(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, PaperPayload.BY_PLAYER);
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, PaperPayload.HURT);
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) stop(p, PaperPayload.MOVED);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && active(p)) pose(p, false);
        SESSIONS.remove(event.getEntity().getUUID());
    }
}
