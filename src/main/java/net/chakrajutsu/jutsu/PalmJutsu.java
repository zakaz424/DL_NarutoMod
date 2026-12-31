package net.chakrajutsu.jutsu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.JutsuSkill;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Rank;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Расенган и Чидори (0.9.1, хозяин 25.12): ПКМ на Обезьяне в колесе с пустой рукой.
 * <ul>
 *   <li>Без стихии — Расенган: сам — от контроля Джонина (до Саннина может сорваться), ниже Джонина — только с теневым клоном рядом.
 *       Молния — Чидори: контроль Джонина. Другая стихия, техника не выучена или клона нет — просто заряд ладони.</li>
 *   <li>Пока держишь ПКМ — растёт (чакра течёт, как в технику, сверх обычного предела — перелив, Overfill). Отпустил до порога — рассеялся;
 *       после порога шар держится в руке (понемногу тает, недолго), удар ЛКМ — техника, кнопка рассеивания — отмена.</li>
 *   <li>Удар — урон техники (не тайдзюцу): в поединке не отбивается, но Змея уклоняется. Начать можно рывком к цели (рывок с ударом).</li>
 *   <li>Учатся по свитку, как все: удачный удар — повторение; ранние срывы, пока свиток развёрнут, тоже засчитываются.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class PalmJutsu {
    public static final int PALM = 0, RASENGAN = 1, CHIDORI = 2;

    /** Урон у порога и у обычного предела (× перелив и правило мира). */
    static final float RASENGAN_MIN = 14f, RASENGAN_MAX = 32f, CHIDORI_MIN = 16f, CHIDORI_MAX = 36f;
    /** Отброс Расенгана; Чидори пробивает, а не отбрасывает. */
    static final float RASENGAN_KNOCK = 2.2f, CHIDORI_KNOCK = 0.4f;
    /** Сколько (тиков) готовый шар держится в руке без удара. Чидори короче. */
    static final int HOLD_RASENGAN = 240, HOLD_CHIDORI = 120;
    /** Готовый шар тает за тик на такую долю. */
    static final float UPKEEP = 0.002f;
    /** Теневой клон, который помогает Расенгану, должен стоять не дальше (блоки). */
    public static final double HELPER = 4.0;
    /** Ранние срывы засчитываются в обучение, пока выучено меньше этой доли повторений. */
    static final float EARLY = 0.5f;

    static final class Held {
        final Jutsu jutsu;
        final boolean helped;
        float infused;
        boolean formed, ready, charging = true;
        long readyAt;

        Held(Jutsu jutsu, boolean helped) {
            this.jutsu = jutsu;
            this.helped = helped;
        }
    }

    private static final Map<UUID, Held> HELD = new HashMap<>();
    /** Ладонь наполняется обычной чакрой (другая стихия, техника не выучена, клона нет): Mobility.tickHand льёт в руку. */
    private static final Set<UUID> PALM_FILL = new HashSet<>();

    private PalmJutsu() {}

    public static int kind(Jutsu j) {
        return j == Jutsu.CHIDORI ? CHIDORI : j == Jutsu.RASENGAN ? RASENGAN : PALM;
    }

    /** Какая техника получилась бы с этой стихией. null — только заряд ладони. */
    public static Jutsu forNature(Nature n) {
        return n == Nature.NONE ? Jutsu.RASENGAN : null; // Чидори с 0.9.1.9 — цепочкой из 11 печатей, не Обезьяной
    }

    /** Зажата ПКМ на Обезьяне с пустой рукой (Mobility.onHandPose). */
    public static void begin(ServerPlayer p) {
        Transform.end(p);
        Held h = HELD.get(p.getUUID());
        if (h != null) { // шар уже в руке — ПКМ снова растит его (только Расенган: Чидори вливается печатями)
            if (h.jutsu == Jutsu.RASENGAN) h.charging = true;
            return;
        }
        Jutsu j = forNature(StanceServer.nature(p));
        if (j == null) {
            // Расенган выучен, но выбрана стихия: подсказать, почему вышел только заряд ладони (0.9.1.10).
            if (p.getData(ModAttachments.SKILL).isUnlocked(Jutsu.RASENGAN))
                p.displayClientMessage(Component.translatable("msg.chakrajutsu.rasengan_nature"), true);
            PALM_FILL.add(p.getUUID());
            return;
        }
        JutsuSkill skill = p.getData(ModAttachments.SKILL);
        if (!skill.isUnlocked(j)) {
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.palm_unknown"), true);
            PALM_FILL.add(p.getUUID());
            return;
        }
        boolean helped = false;
        if (j == Jutsu.RASENGAN && p.getData(ModAttachments.CHAKRA).control() < Rank.controlMark(Rank.JONIN)) {
            if (!ShadowClones.near(p, HELPER)) {
                p.displayClientMessage(Component.translatable("msg.chakrajutsu.rasengan_clone"), true);
                PALM_FILL.add(p.getUUID());
                return;
            }
            helped = true;
        }
        HELD.put(p.getUUID(), new Held(j, helped));
    }

    /** Льётся ли сейчас простой заряд ладони вместо техники. */
    public static boolean palm(ServerPlayer p) {
        return PALM_FILL.contains(p.getUUID());
    }

    /** Есть ли шар в руке (растёт или готов). */
    public static boolean holding(ServerPlayer p) {
        return HELD.containsKey(p.getUUID());
    }

    /** Готов ли шар к удару. */
    public static boolean ready(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        return h != null && h.ready;
    }

    public static float infused(ServerPlayer p) {
        Held h = HELD.get(p.getUUID());
        return h == null ? 0f : h.infused;
    }

    /** Для команд и тестов: сразу готовый шар с такой чакрой. */
    public static void grant(ServerPlayer p, Jutsu j, float infused) {
        Held h = new Held(j, false);
        h.infused = infused;
        h.formed = h.ready = true;
        h.charging = false;
        h.readyAt = p.level().getGameTime();
        HELD.put(p.getUUID(), h);
        PalmLook.show(p, kind(j), look(p, h));
    }

    /** Кнопка рассеивания: шар гаснет, влитая чакра не возвращается. */
    public static void cancel(ServerPlayer p) {
        PALM_FILL.remove(p.getUUID());
        if (HELD.remove(p.getUUID()) != null) {
            PalmLook.hide(p);
            p.serverLevel().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.4f);
        }
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (!st.handCharging) PALM_FILL.remove(p.getUUID());
        Held h = HELD.get(p.getUUID());
        if (h == null) return;
        if (!p.isAlive() || st.faint || !p.getMainHandItem().isEmpty()) {
            fizzle(p, h, false);
            return;
        }
        ServerLevel level = p.serverLevel();
        long now = level.getGameTime();
        h.charging = h.charging && st.handCharging;
        if (h.charging) {
            if (!grow(p, st, h)) return;
        } else if (!h.ready) {
            fizzle(p, h, true); // отпустил до порога
            return;
        } else {
            h.infused -= h.infused * UPKEEP;
            if (now - h.readyAt > (h.jutsu == Jutsu.CHIDORI ? HOLD_CHIDORI : HOLD_RASENGAN) || h.infused < h.jutsu.minChakra * 0.8f) {
                fizzle(p, h, false);
                return;
            }
        }
        PalmLook.show(p, kind(h.jutsu), look(p, h));
        if (h.jutsu == Jutsu.CHIDORI && now % 6 == 0)
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BEEHIVE_WORK, SoundSource.PLAYERS, 0.9f, 1.8f + p.getRandom().nextFloat() * 0.2f);
        else if (h.jutsu == Jutsu.RASENGAN && now % 10 == 0)
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.25f, 1.6f);
    }

    /** Тик роста. false — сорвалось (шара больше нет). */
    private static boolean grow(ServerPlayer p, CastState st, Held h) {
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        Jutsu j = h.jutsu;
        float room = Math.max(0f, Overfill.limit(j, p) - h.infused);
        float k = j.costFactor(p);
        float flow = Math.min(Limbs.fillRate(chakra.controlNow()) * j.fillMult(), room);
        float got = chakra.drainChakra(flow * k, net.chakrajutsu.chakra.YinYang.jutsu(j));
        h.infused += k > 0f ? got / k : flow;
        ServerLevel level = p.serverLevel();
        if (!h.formed && h.infused >= j.minChakra * 0.5f) {
            h.formed = true;
            // Клон держит форму: с ним хватает контроля Джонина, без него Расенгану нужен Саннин.
            float need = h.helped && j == Jutsu.RASENGAN ? net.chakrajutsu.chakra.ServerConfig.rasenganHelpedControl() : j.controlNeed();
            if (!JutsuServer.controlEnough(p, j, need)) { // 0.9.1.9: порог жёсткий
                // Одному Расенгану нужен Саннин; с клоном хватает Джонина — сказать об этом, а не только «нужен Саннин» (0.9.1.10).
                if (j == Jutsu.RASENGAN && !h.helped) p.displayClientMessage(Component.translatable("msg.chakrajutsu.rasengan_alone"), true);
                level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.8f, 0.7f);
                fizzle(p, h, true);
                return false;
            }
        }
        if (!h.ready && h.infused >= j.minChakra) {
            h.ready = true;
            h.readyAt = level.getGameTime();
            level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.6f, 1.3f);
            net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.InfuseMarkPayload(net.chakrajutsu.network.InfuseMarkPayload.THRESHOLD));
        }
        if (h.ready) h.readyAt = level.getGameTime(); // пока растёт, не тает
        return true;
    }

    /** Сила вида 0…1: до порога растёт к 0,35, от порога к обычному пределу — до 1; перелив сверх предела вид не раздувает (он у художника до 1). */
    static float look(ServerPlayer p, Held h) {
        Jutsu j = h.jutsu;
        if (h.infused < j.minChakra) return Mth.clamp(0.35f * h.infused / j.minChakra, 0.05f, 0.35f);
        return Mth.clamp(0.35f + 0.65f * j.power(h.infused), 0.35f, 1f);
    }

    private static final DustParticleOptions BLUE = new DustParticleOptions(new org.joml.Vector3f(0.35f, 0.7f, 1f), 0.8f),
            WHITE = new DustParticleOptions(new org.joml.Vector3f(0.85f, 0.92f, 1f), 0.6f);

    /** Временные частицы у ладони, пока вида художника не было; с HandJutsu (0.9.1.2) не зовутся: от первого лица крупные квадраты заслоняли шар. */
    static void sparks(ServerPlayer p, Held h) {
        Vec3 at = Mobility.hand(p, true);
        float s = look(p, h);
        ServerLevel level = p.serverLevel();
        if (h.jutsu == Jutsu.CHIDORI) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 2 + (int) (4 * s), 0.12 + 0.15 * s, 0.12 + 0.15 * s, 0.12 + 0.15 * s, 0.05);
            level.sendParticles(WHITE, at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
        } else {
            level.sendParticles(BLUE, at.x, at.y, at.z, 2 + (int) (4 * s), 0.08 + 0.12 * s, 0.08 + 0.12 * s, 0.08 + 0.12 * s, 0);
            level.sendParticles(WHITE, at.x, at.y, at.z, 1, 0.03, 0.03, 0.03, 0);
        }
    }

    /** Шар погас. early — сорвался или отпущен до порога: пока свиток развёрнут и выучено мало, это тоже учёба. */
    private static void fizzle(ServerPlayer p, Held h, boolean early) {
        HELD.remove(p.getUUID());
        PalmLook.hide(p);
        ServerLevel level = p.serverLevel();
        Vec3 at = Mobility.hand(p, true);
        level.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 8, 0.15, 0.15, 0.15, 0.02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.3f);
        if (early && h.formed) {
            JutsuSkill skill = p.getData(ModAttachments.SKILL);
            if (skill.training() == h.jutsu && skill.count(h.jutsu) < h.jutsu.requiredUses() * EARLY) {
                skill.setCount(h.jutsu, skill.count(h.jutsu) + 1);
                p.getData(ModAttachments.CAST).skillDirty = true;
            }
        }
    }

    /** Урон удара шаром с чакрой infused (до правила мира). */
    public static float damage(Jutsu j, float infused) {
        float power = j.power(infused);
        float base = j == Jutsu.CHIDORI ? Mth.lerp(power, CHIDORI_MIN, CHIDORI_MAX) : Mth.lerp(power, RASENGAN_MIN, RASENGAN_MAX);
        return base * Overfill.damage(Overfill.ratioOf(j, infused));
    }

    /** ЛКМ по противнику (и удар с налёта, SpeedStrike → attack): шаром, а не рукой. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Held h = HELD.get(p.getUUID());
        if (h == null) return;
        event.setCanceled(true); // пока шар в руке, рука не бьёт
        if (!h.ready || !(event.getTarget() instanceof LivingEntity e)) return;
        strike(p, h, e);
    }

    static void strike(ServerPlayer p, Held h, LivingEntity e) {
        HELD.remove(p.getUUID());
        ServerLevel level = p.serverLevel();
        Jutsu j = h.jutsu;
        float dmg = damage(j, h.infused) * net.chakrajutsu.ModGameRules.damage(level);
        float size = Overfill.size(Overfill.ratioOf(j, h.infused));
        e.invulnerableTime = 0;
        Nature n = j == Jutsu.CHIDORI ? Nature.LIGHTNING : Nature.NONE;
        Runnable hit = () -> e.hurt(level.damageSources().indirectMagic(p, p), dmg);
        if (n == Nature.NONE) hit.run();
        else ElementPierce.asJutsu(n, hit);
        Vec3 d = e.position().subtract(p.position()).multiply(1, 0, 1);
        if (d.lengthSqr() < 1e-4) d = p.getLookAngle();
        d = d.normalize();
        e.knockback((j == Jutsu.CHIDORI ? CHIDORI_KNOCK : RASENGAN_KNOCK) * Math.min(2f, size), -d.x, -d.z);
        if (j == Jutsu.RASENGAN) e.setDeltaMovement(e.getDeltaMovement().add(0, 0.25, 0));
        PalmLook.hit(p);
        PalmLook.hide(p);
        Vec3 c = e.getBoundingBox().getCenter();
        if (j == Jutsu.CHIDORI) {
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 40, 0.4, 0.5, 0.4, 0.3);
            level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.9f, 1.4f);
        } else {
            level.sendParticles(BLUE, c.x, c.y, c.z, 40, 0.5 * size, 0.5 * size, 0.5 * size, 0);
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, c.x, c.y, c.z, 3, 0.4, 0.3, 0.4, 0);
            level.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.6f, 1.6f);
        }
        p.swing(net.minecraft.world.InteractionHand.MAIN_HAND, true);
        JutsuServer.succeeded(p, j);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        HELD.remove(event.getEntity().getUUID());
        PALM_FILL.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        HELD.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        HELD.clear();
        PALM_FILL.clear();
    }

    /** Для эффекта техники в перечне (команда, тест): шар сразу готов. */
    static void castRasengan(ServerPlayer p, float power) {
        grant(p, Jutsu.RASENGAN, Mth.lerp(power, Jutsu.RASENGAN.minChakra, Jutsu.RASENGAN.maxChakra));
    }

    static void castChidori(ServerPlayer p, float power) {
        grant(p, Jutsu.CHIDORI, Mth.lerp(power, Jutsu.CHIDORI.minChakra, Jutsu.CHIDORI.maxChakra));
    }
}