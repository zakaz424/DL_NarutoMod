package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ServerConfig;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * 0.9.1.9: упражнения на контроль чакры — листик на лбу, дерево, вода (автор 27.12). Пока только сервер: как ими управлять, автор ещё не решил,
 * поэтому ни клавиш, ни прилипания листа, ни вида здесь нет. Игрок держит поток чакры (0…1) у нужного уровня, а нужный уровень медленно гуляет.
 * Пока поток близко к нему и игрок его правда ведёт (поток менялся за последние IDLE секунд), растут контроль и объём инь: drillGrowth в секунду,
 * после CLEAN_AFTER секунд подряд без ошибки — × drillClean. Ушёл слишком далеко и держится там FAIL_HOLD тиков — упражнение срывается.
 * Пока идёт упражнение, обычный прирост контроля и объёма от воды, снега и стен не складывается с ним (ловкость от них растёт как была).
 * Состояние не сохраняется: выход, смерть и смена измерения его снимают.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ControlDrill {
    private ControlDrill() {
    }

    public enum Kind {
        LEAF(0.9), TREE(0.6), WATER(1.2);

        /** Насколько быстро гуляет нужный уровень: лист самый непоседливый после воды, дерево спокойнее. */
        final double wander;

        Kind(double wander) {
            this.wander = wander;
        }
    }

    public enum End {
        STOPPED, FAILED
    }

    /** Ошибка (|поток − нужный|), до которой упражнение идёт чисто, и та, на которой оно срывается, если держится FAIL_HOLD тиков. */
    public static final float CLEAN = 0.12f, FAIL = 0.35f;
    public static final int FAIL_HOLD = 20;
    /** Столько секунд подряд без ошибки — и рост ускоряется. Поток не менялся дольше IDLE секунд — роста нет: стоять, не ведя поток, нельзя. */
    public static final float CLEAN_AFTER = 10f, IDLE = 3f;
    /** Сдвиг потока меньше этого (от места прошлого сдвига) — не сдвиг. */
    public static final float MOVE_EPS = 0.002f;

    /** Ход одного упражнения. */
    public static final class Drill {
        public final Kind kind;
        private float flow = 0.5f, target = 0.5f, error, cleanSeconds, idleSeconds, anchor = 0.5f;
        private int over, age;
        private final double phaseA, phaseB;

        Drill(Kind kind, long seed) {
            this.kind = kind;
            java.util.Random r = new java.util.Random(seed);
            phaseA = r.nextDouble() * Math.PI * 2;
            phaseB = r.nextDouble() * Math.PI * 2;
            target = level(0);
            idleSeconds = IDLE; // пока игрок не тронул поток — роста нет
        }

        /** Нужный уровень в тик t: две медленные волны (период ~25 и ~9 секунд при wander 1), не выходит за 0,1…0,9. */
        float level(int t) {
            double s = t / 20.0 * kind.wander;
            double v = 0.5 + 0.28 * Math.sin(phaseA + s * 2 * Math.PI / 25.0) + 0.1 * Math.sin(phaseB + s * 2 * Math.PI / 9.0);
            return (float) Math.max(0.1, Math.min(0.9, v));
        }

        public float flow() { return flow; }
        public float target() { return target; }
        public float error() { return error; }
        /** Секунд подряд без ошибки. */
        public float cleanSeconds() { return cleanSeconds; }
        public float idleSeconds() { return idleSeconds; }
    }

    private static final Map<UUID, Drill> DRILLS = new HashMap<>();

    public static Drill of(Player p) {
        return DRILLS.get(p.getUUID());
    }

    public static boolean active(Player p) {
        return DRILLS.containsKey(p.getUUID());
    }

    /** Начать упражнение. false — уже идёт другое (или мёртв). */
    public static boolean start(ServerPlayer p, Kind kind) {
        if (!p.isAlive() || active(p)) return false;
        DRILLS.put(p.getUUID(), new Drill(kind, p.getRandom().nextLong()));
        return true;
    }

    public static End stop(ServerPlayer p, End why) {
        DRILLS.remove(p.getUUID());
        return why;
    }

    /** Игрок ведёт поток (сюда придёт управление, когда автор его утвердит). */
    public static void setFlow(ServerPlayer p, float flow) {
        Drill d = of(p);
        if (d == null) return;
        flow = Math.max(0f, Math.min(1f, flow));
        // Ведёт поток — он сдвинулся от места, где был при прошлом сдвиге (медленное плавное ведение тоже считается).
        if (Math.abs(flow - d.anchor) >= MOVE_EPS) {
            d.idleSeconds = 0f;
            d.anchor = flow;
        }
        d.flow = flow;
    }

    /** Сколько роста за тик дал бы ход упражнения при такой серии без ошибок (0, если сейчас ошибка или поток не ведут). */
    static float step(Drill d) {
        if (d.error > CLEAN || d.idleSeconds >= IDLE) return 0f;
        float perSecond = ServerConfig.drillGrowth() * (d.cleanSeconds >= CLEAN_AFTER ? ServerConfig.drillClean() : 1f);
        return perSecond / 20f;
    }

    /** Раз в тик на сервере. Возвращает End.FAILED, если упражнение сорвалось в этот тик, иначе null. */
    public static End tick(ServerPlayer p, ChakraData chakra) {
        Drill d = of(p);
        if (d == null) return null;
        d.age++;
        d.target = d.level(d.age);
        d.error = Math.abs(d.flow - d.target);
        d.idleSeconds += 0.05f;
        if (d.error > FAIL) {
            if (++d.over >= FAIL_HOLD) return stop(p, End.FAILED);
        } else d.over = 0;
        d.cleanSeconds = d.error <= CLEAN ? d.cleanSeconds + 0.05f : 0f;
        float a = step(d);
        if (a > 0f) {
            chakra.trainControl(a);
            chakra.practiceVolume(a);
        }
        return null;
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        DRILLS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player p) DRILLS.remove(p.getUUID());
    }

    @SubscribeEvent
    public static void onDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        DRILLS.remove(event.getEntity().getUUID());
    }
}