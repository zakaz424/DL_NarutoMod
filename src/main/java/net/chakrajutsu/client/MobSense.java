package net.chakrajutsu.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.MobChakra;
import net.chakrajutsu.jutsu.HandSeal;
import net.chakrajutsu.jutsu.Mobility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Чакра мобов глазами Птицы (хозяин 24.12, 0.9.0.11): одно тусклое пятно у сердца, крупнее — чем больше запас (MobChakra). Вид пятна — тот же,
 * что у игроков (ChakraSpots художника). Правила как у игроков: Птица в стойке, только в радиусе чутья и куда смотришь; сквозь стены — только
 * с чакрой в глазах и только вблизи. За кадр рисуется не больше MOST мобов.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class MobSense {
    /** Как у игроков: конус взгляда (градусы), тусклость у края чутья, «вблизи» для стен — доля радиуса чутья; сколько мобов за кадр. */
    private static final float DIM = 0.8f;
    /** Самое маленькое пятно (запас около нуля): иначе у коровы его не разглядеть; у босса — как у полного игрока. */
    private static final float LEAST = 0.4f;
    private static final int MOST = 32;
    /** Пятно при импульсе Птицы: не меньше этого (1 — как у полного игрока). */
    private static final float PULSE_SIZE = 1f;
    private static final RenderType SPOTS = type("chakrajutsu_mob_spots", RenderStateShard.LEQUAL_DEPTH_TEST),
            SPOTS_WALL = type("chakrajutsu_mob_spots_wall", RenderStateShard.GREATER_DEPTH_TEST);
    private static long frame = -1;
    private static int drawn;
    /** Кого рисовать в этом кадре: MOST ближайших (0.9.1.6) — раньше брались первые попавшиеся в порядке рендера, и толпа вдали съедала ближних. */
    private static java.util.Set<Integer> CHOSEN;

    private static void nearest(Minecraft mc) {
        if (mc.level == null || mc.player == null) { CHOSEN = null; return; }
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double far = Math.max(range(), SoloSeal.on(HandSeal.BIRD) ? SoloSeal.extra(HandSeal.BIRD) : 0);
        java.util.List<LivingEntity> near = new java.util.ArrayList<>();
        for (var en : mc.level.entitiesForRendering())
            if (en instanceof LivingEntity l && l != mc.player && !l.isInvisible() && (MobChakra.of(l) > 0f || SoloSeal.on(HandSeal.BIRD)) && l.position().distanceToSqr(eye) <= far * far) near.add(l);
        if (near.size() <= MOST) { CHOSEN = null; return; }
        near.sort(java.util.Comparator.comparingDouble(l -> l.position().distanceToSqr(eye)));
        CHOSEN = new java.util.HashSet<>();
        for (int i = 0; i < MOST; i++) CHOSEN.add(near.get(i).getId());
    }

    private MobSense() {}

    /** С какого расстояния Птица видит чакру моба (то же считает onRender; /dev sense показывает это). */
    public static double range() {
        return Mobility.sight(ClientState.sense, ClientState.eyes, ClientState.control);
    }

    /** Сквозь стену — ближе этого и только с чакрой в глазах. */
    public static double wallRange() {
        return ClientState.eyes >= Mobility.EYES_MIN ? Mobility.SIGHT_WALL * range() : 0;
    }

    /** Видна ли сейчас чакра моба: Птица в стойке, чакра у моба есть, в радиусе и в конусе взгляда (те же условия, что у пятна). */
    public static boolean sees(LivingEntity e, Vec3 eye, Vec3 look) {
        if (ClientState.legacyKeys || !StanceMove.has(HandSeal.BIRD) || MobChakra.of(e) <= 0f || e.isInvisible()) return false;
        Vec3 to = e.position().add(0, e.getBbHeight() * 0.55, 0).subtract(eye);
        double dist = to.length();
        float deg = dist < 1.0E-3 ? 0f : (float) Math.toDegrees(Math.acos(Mth.clamp(to.normalize().dot(look), -1.0, 1.0)));
        return MobChakra.seen(dist, range(), deg) * DIM > 0f;
    }

    private static RenderType type(String name, RenderStateShard.DepthTestStateShard depth) {
        return RenderType.create(name, DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14, false, true,
                RenderType.CompositeState.builder().setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY).setCullState(RenderStateShard.NO_CULL)
                        .setDepthTestState(depth).setWriteMaskState(RenderStateShard.COLOR_WRITE).createCompositeState(false));
    }

    @SubscribeEvent
    public static void onRender(RenderLivingEvent.Post<?, ?> event) {
        LivingEntity e = event.getEntity();
        Minecraft mc = Minecraft.getInstance();
        // Импульс одиночной Птицы (ЛКМ): все живые в радиусе видны пятном и сквозь стены, кроме спрятанных Крысой.
        boolean pulse = mc.player != null && e != mc.player && SoloSeal.on(HandSeal.BIRD) && !SoloSkills.hiddenFromPulse(e);
        if (mc.player == null || e.isInvisible() || !pulse && (ClientState.legacyKeys || !StanceMove.has(HandSeal.BIRD))) return;
        float chakra = MobChakra.of(e);
        if (chakra <= 0f && !pulse) return;
        long now = net.minecraft.Util.getMillis() / 8; // один кадр — примерно один отсчёт
        if (now != frame) { frame = now; drawn = 0; nearest(mc); }
        if (drawn >= MOST || CHOSEN != null && !CHOSEN.contains(e.getId())) return;
        var cam = mc.gameRenderer.getMainCamera();
        Vec3 center = e.getPosition(event.getPartialTick()).add(0, e.getBbHeight() * 0.55, 0), to = center.subtract(cam.getPosition());
        double dist = to.length();
        float deg = dist < 1.0E-3 ? 0f : (float) Math.toDegrees(Math.acos(Mth.clamp(to.normalize().dot(new Vec3(cam.getLookVector())), -1.0, 1.0)));
        float seen = pulse && dist <= SoloSeal.extra(HandSeal.BIRD) ? DIM : MobChakra.seen(dist, range(), deg) * DIM;
        if (seen <= 0f) return;
        drawn++;
        // Пятно Лошади (у сердца, часть «туловище»): ставим туловище так, чтобы оно легло в середину моба.
        Matrix4f[] parts = new Matrix4f[6];
        // От той же точки, что и сам моб (PoseStack рендера уже сдвинут к нему от камеры): пятно Лошади (3 пикселя ниже верха туловища) — в середине моба.
        Matrix4f torso = new Matrix4f(event.getPoseStack().last().pose()).translate(0, e.getBbHeight() * 0.55f + 3f / 16, 0).scale(1, -1, 1);
        for (int i = 0; i < parts.length; i++) parts[i] = torso;
        float[] q = new float[ChakraSpots.SEALS];
        // Импульс показывает всех одинаково крупно и ярко: малое тусклое пятно мелкого моба за стеной в 10 блоках было не разглядеть.
        q[HandSeal.HORSE.ordinal()] = pulse ? Math.max(PULSE_SIZE, LEAST + (1f - LEAST) * MobChakra.share(chakra)) : LEAST + (1f - LEAST) * MobChakra.share(chakra);
        Vector3f up = cam.getUpVector();
        float bright = pulse ? 1f : Mobility.eyesBright(ClientState.eyes, ClientState.control) * seen;
        float grow = ChakraSpots.grow(dist);
        boolean walls = dist <= wallRange() || pulse;
        var buffers = event.getMultiBufferSource();
        ChakraSpots.draw(buffers.getBuffer(SPOTS), parts, q, up, bright, false, false, grow, ShieldAura.clock(e.getId()), false);
        if (walls) ChakraSpots.draw(buffers.getBuffer(SPOTS_WALL), parts, q, up, bright, false, false, grow, ShieldAura.clock(e.getId()), true);
    }
}