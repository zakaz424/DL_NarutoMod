package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.KunaiVolley;
import net.chakrajutsu.network.KunaiWavePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Бросок Итачи в прыжке на клиенте (0.9.1.7). Хранит по игрокам всё, что нужно анимации (State): начало переворота, план волн, поправки,
 * вылеты, приземление, обрыв. Своё падение замедлено от начала переворота до последней волны + CROUCH, не дольше SLOW_MOST, без набора высоты.
 * Взмах пока нынешней позой броска (KunaiStance.thrown); новую анимацию нарисует аниматор по itachi-throw-spec.md.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class KunaiWaves {
    /** Скорость падения во время переворота и волн не больше этой (блоков за тик). */
    private static final double SLOW_FALL = 0.06;

    public static final class State {
        /** Игровые тики клиента: начало переворота; когда кончится замедление. */
        public long flipAt, slowUntil;
        public int gap, waves;
        /** По волнам: угол относительно тела, число кунаев, тик вылета (план), сколько вылетело на деле (−1 — ещё нет). */
        public int[] yaw = new int[0], count = new int[0], thrown = new int[0];
        public long[] due = new long[0];
        public int lastWave = -1;
        public boolean planned, landed, broken;
    }

    private static final Map<Integer, State> STATES = new HashMap<>();

    public static State state(int entityId) {
        return STATES.get(entityId);
    }

    private static long now() {
        var level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }

    public static void on(KunaiWavePayload m) {
        long now = now();
        State s = STATES.get(m.entityId());
        switch (m.kind()) {
            case KunaiWavePayload.FLIP -> {
                s = new State();
                s.flipAt = now;
                s.slowUntil = now + KunaiVolley.SLOW_MOST;
                STATES.put(m.entityId(), s);
            }
            case KunaiWavePayload.START -> {
                if (s == null) { s = new State(); s.flipAt = now; STATES.put(m.entityId(), s); }
                s.planned = true;
                s.gap = m.at(0);
                s.waves = m.at(1);
                s.yaw = new int[s.waves];
                s.count = new int[s.waves];
                s.thrown = new int[s.waves];
                s.due = new long[s.waves];
                long last = now;
                for (int i = 0; i < s.waves; i++) {
                    int b = 2 + i * 4;
                    s.yaw[i] = m.at(b + 1);
                    s.count[i] = m.at(b + 2);
                    s.due[i] = now + m.at(b + 3);
                    s.thrown[i] = -1;
                    last = Math.max(last, s.due[i]);
                }
                s.slowUntil = Math.min(s.flipAt + KunaiVolley.SLOW_MOST, last + KunaiVolley.CROUCH);
            }
            case KunaiWavePayload.FIX -> {
                if (s != null && m.at(0) < s.waves) s.yaw[m.at(0)] = m.at(1);
            }
            case KunaiWavePayload.WAVE -> {
                if (s != null && m.at(0) < s.waves) {
                    s.thrown[m.at(0)] = m.at(2);
                    s.lastWave = m.at(0);
                }
                if (m.at(2) > 0) KunaiStance.thrown(m.entityId(), 0); // взмах — пока нынешней позой
            }
            case KunaiWavePayload.LAND -> {
                if (s != null) { s.landed = true; s.slowUntil = now; }
            }
            default -> { // END
                if (s != null && m.at(0) == 1) s.broken = true;
                if (s == null || !s.planned || s.broken) STATES.remove(m.entityId());
                else s.slowUntil = Math.min(s.slowUntil, now + KunaiVolley.CROUCH); // кончилось — присед и всё
            }
        }
    }

    public static boolean slowing() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        State s = STATES.get(mc.player.getId());
        return s != null && !s.landed && !s.broken && now() < s.slowUntil;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        long now = now();
        STATES.values().removeIf(s -> s.planned && now > s.slowUntil + 20);
        var p = Minecraft.getInstance().player;
        if (p == null || !slowing()) return;
        Vec3 v = p.getDeltaMovement();
        if (v.y < -SLOW_FALL) p.setDeltaMovement(v.x, -SLOW_FALL, v.z); // только тормозит падение: прыжок вверх не трогает и не подбрасывает
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        STATES.clear();
    }

    private KunaiWaves() {}
}
