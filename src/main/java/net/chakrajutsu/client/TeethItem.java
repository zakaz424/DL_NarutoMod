package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.chakrajutsu.item.KunaiItem;
import net.chakrajutsu.network.HandPosePayload;

/**
 * Предмет в зубах: пока обе руки (или ведущая) заняты печатью, предмет из руки зажат во рту, а руки свободны. Так же в
 * движении на чакре: бег, прыжки, рывки, отскоки, стена, зацеп. Бьёт, копает или пользуется предметом — он снова в руке. Оружие, в которое
 * течёт чакра (HandAnimation.charges), в зубы не берёт. Только картинка — в инвентаре предмет остаётся в руке. Если в зубах уже
 * лежит предмет из слота (item.Teeth), виден он, а предмет из руки остаётся в руке. Блоки в зубы не берут: их сервер бросает перед игроком.
 */
public final class TeethItem {
    /** Заняты ли руки печатью (зацеп за стену — не печать). */
    static boolean busy(AbstractClientPlayer p) {
        int mode = HandAnimation.poseOf(p)[0];
        return mode != HandPosePayload.NONE && mode != HandPosePayload.GRAB;
    }

    /**
     * Взял в зубы — там и держит: пока движение продолжается, предмет не перекладывается туда-обратно, а без движения висит в зубах
     * ещё 15 секунд (KEEP_MS) и только потом возвращается в руку. Ударил, копнул, использовал — сразу в руке, и HAND_MS после этого тоже.
     */
    private static final long KEEP_MS = 15_000, HAND_MS = 400;

    /** До какого времени (мс) предмет остаётся в зубах и до какого — в руке, по игрокам. */
    private static final Map<Integer, long[]> UNTIL = new HashMap<>();

    /** Движется на чакре, руки ничем не заняты: предмет в зубах. */
    static boolean carries(AbstractClientPlayer p) {
        ItemStack s = stack(p);
        if (s.isEmpty() || !slot(p).isEmpty() || s.getItem() instanceof BlockItem b && b.getBlock().defaultBlockState().blocksMotion()) return false;
        long now = Util.getMillis();
        long[] until = UNTIL.computeIfAbsent(p.getId(), k -> new long[2]);
        if (KunaiStance.active(p) || HandAnimation.charges(p)) { // достал оружие в руку — из зубов
            until[0] = 0;
            return false;
        }
        if (p.swinging || p.isUsingItem() || p == Minecraft.getInstance().player && MoveAnim.hitting()) {
            until[0] = 0;
            until[1] = now + HAND_MS;
        } else if (moves(p)) {
            until[0] = now + KEEP_MS;
        }
        return now >= until[1] && now < until[0];
    }

    private static boolean moves(AbstractClientPlayer p) {
        if (BodyPose.run(p) > 0.3f || HandAnimation.grabSide(p) >= 0 || BodyPose.onWall(p)) return true;
        return switch (MoveAnim.moveOf(p)) {
            case MoveAnim.JUMP, MoveAnim.DASH, MoveAnim.HOP, MoveAnim.FLIP, MoveAnim.KICK, MoveAnim.DIVE,
                    MoveAnim.PUSH, MoveAnim.PUSH + 1, MoveAnim.PUSH + 2, MoveAnim.PUSH + 3, MoveAnim.PUSH + 4 -> true;
            default -> false;
        };
    }

    static void reset() {
        UNTIL.clear();
        SLOTS.clear();
    }

    /** Слот «в зубах» игроков — с сервера. */
    private static final Map<Integer, ItemStack> SLOTS = new HashMap<>();

    public static void setSlot(int entity, ItemStack s) {
        if (s.isEmpty()) SLOTS.remove(entity);
        else SLOTS.put(entity, s);
    }

    static ItemStack slot(net.minecraft.world.entity.Entity e) {
        return e == null ? ItemStack.EMPTY : SLOTS.getOrDefault(e.getId(), ItemStack.EMPTY);
    }

    /** Что сейчас видно во рту: предмет из слота, а если там пусто — из занятой руки. */
    static ItemStack mouth(AbstractClientPlayer p) {
        ItemStack s = slot(p);
        return !s.isEmpty() ? s : inTeeth(p) ? stack(p) : ItemStack.EMPTY;
    }

    static boolean inTeeth(AbstractClientPlayer p) {
        if (busy(p)) { // складывал печати — после них предмет так и остаётся в зубах
            long[] until = UNTIL.computeIfAbsent(p.getId(), k -> new long[2]);
            until[0] = Util.getMillis() + KEEP_MS;
            return true;
        }
        return carries(p);
    }

    /** Предмет не рисуется в руке: он в зубах (или руки за спиной в зацепе/печати). */
    public static boolean hideInHand(net.minecraft.world.entity.LivingEntity e) {
        return e instanceof AbstractClientPlayer p && inTeeth(p);
    }

    static ItemStack stack(AbstractClientPlayer p) {
        return p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
    }

    /** Размер предмета в зубах от третьего и от первого лица. */
    private static final float SIZE = 0.55f, SIZE_FIRST = 0.34f;

    /**
     * Где у оружия и инструмента рукоять: сколько пикселей от середины рисунка вдоль него, к нижнему левому углу; NaN — предмет без
     * рукояти, его держат за середину.
     */
    private static float grip(ItemStack s) {
        var item = s.getItem();
        if (item instanceof KunaiItem) return 3.5f;
        if (item instanceof SwordItem) return 7f;
        if (item instanceof TridentItem) return 5f;
        return item instanceof TieredItem || item instanceof MaceItem ? 6f : Float.NaN;
    }

    /** Предмет лежит вдоль оси X, клинок — в сторону −X; сдвигает его так, чтобы у рта была рукоять. */
    private static void hold(PoseStack ps, ItemStack s) {
        float grip = grip(s);
        if (Float.isNaN(grip)) return;
        ps.translate(-grip / 16f, 0f, 0f);
    }

    /** От третьего лица: поперёк рта, рукоятью в зубах, клинком наружу. */
    static void renderOnHead(PoseStack ps, MultiBufferSource buffers, int light, net.minecraft.world.entity.LivingEntity p, ItemStack s, PlayerModel<?> m) {
        if (s.isEmpty()) return;
        ps.pushPose();
        m.head.translateAndRotate(ps);
        ps.translate(0f, -1.7f / 16f, -4.7f / 16f);
        ps.scale(SIZE, -SIZE, -SIZE);
        hold(ps, s);
        ps.mulPose(Axis.ZP.rotationDegrees(45f)); // рисунок предмета идёт по диагонали — кладём горизонтально
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    /** От первого лица: у нижнего края кадра, переносится из руки ко рту вместе с подъёмом рук (raise 0…1). low 0…1 — складываются печати: широкий предмет (книга, блок) опущен, чтобы не закрывать кисти. */
    static void renderFirstPerson(PoseStack ps, MultiBufferSource buffers, int light, AbstractClientPlayer p, ItemStack s, float raise, float low) {
        if (s.isEmpty()) return;
        float t = Math.min(1f, raise);
        ps.pushPose();
        ps.translate(0.42f * (1f - t), -0.5f + 0.31f * t - (Float.isNaN(grip(s)) ? 0.1f * low : 0f), -0.45f + 0.09f * t);
        // Во рту на него смотрят сверху: лежит почти плашмя под самым лицом, а не стоит картинкой к экрану.
        ps.mulPose(Axis.XP.rotationDegrees(-25f - 50f * t));
        ps.scale(SIZE_FIRST, SIZE_FIRST, SIZE_FIRST);
        hold(ps, s);
        ps.mulPose(Axis.ZP.rotationDegrees(45f * t));
        Minecraft.getInstance().gameRenderer.itemInHandRenderer.renderItem(p, s, ItemDisplayContext.FIXED, false, ps, buffers, light);
        ps.popPose();
    }

    private TeethItem() {}
}