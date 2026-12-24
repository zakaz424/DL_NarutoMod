package net.chakrajutsu.jutsu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.network.FlashPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Рассылает вспышки чакры (FlashPayload): щит Собаки, удар по покрову Быка, толчок прыжка, удар насквозь. Только вид, на бой не влияет. */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ChakraFlashes {
    private ChakraFlashes() {}

    private static void send(ServerPlayer p, int kind, Vec3 at, Vec3 to, float power) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new FlashPayload(kind, p.getId(), at.x, at.y, at.z, (float) to.x, (float) to.y, (float) to.z, power));
    }

    /** Откуда пришёл удар, от середины тела: единичный вектор; без источника (падение) — снизу. */
    private static Vec3 from(ServerPlayer p, DamageSource src) {
        Entity e = src.getDirectEntity();
        Vec3 at = e instanceof LivingEntity l ? l.getEyePosition().add(0, -0.3, 0) : e != null ? e.position() : src.getSourcePosition();
        if (at == null || e == p) return new Vec3(0, -1, 0);
        Vec3 to = at.subtract(p.position().add(0, p.getBbHeight() * 0.6, 0));
        to = new Vec3(to.x, Math.max(-0.5, Math.min(0.5, to.y)), to.z);
        return to.lengthSqr() < 1e-4 ? p.getLookAngle() : to.normalize();
    }

    /** Щит Собаки принял удар; left — сколько его осталось, full — сколько вмещает. */
    static void shield(ServerPlayer p, DamageSource src, float left, float full) {
        Vec3 n = from(p, src);
        send(p, FlashPayload.SHIELD, new Vec3(0, p.getBbHeight() * 0.6, 0).add(n.scale(n.y < -0.9 ? p.getBbHeight() * 0.6 : 0.55)), n, left < 0.05f ? 0f : Math.max(0.01f, Math.min(1f, left / Math.max(1f, full))));
    }

    /** Ударили того, на ком покров Быка. */
    @SubscribeEvent
    public static void onHurt(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0f || !(event.getEntity() instanceof ServerPlayer p) || net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.points[HandSeal.OX.ordinal()] < 1f || event.getSource().getEntity() == null || !StanceServer.stance(p).contains(HandSeal.OX)) return;
        Vec3 n = from(p, event.getSource());
        send(p, FlashPayload.OX, new Vec3(0, p.getBbHeight() * 0.6, 0).add(n.scale(0.45)), n, 1f);
    }

    /** Прыжок на чакре: толчок по земле или воде под ногами, taken — сколько чакры ушло. */
    static void push(ServerPlayer p, float taken, float control) {
        if (taken < 0.5f) return;
        Vec3 top = p.position().add(0, 0.3, 0);
        HitResult hit = p.level().clip(new ClipContext(top, top.add(0, -3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        boolean ground = hit.getType() != HitResult.Type.MISS;
        send(p, FlashPayload.PUSH, ground ? hit.getLocation() : p.position(), ground ? new Vec3(0, 1, 0) : Vec3.ZERO, Math.min(1f, 0.15f + 0.85f * taken / Limbs.capacity(control)));
    }

    /** Удар Кабана насквозь попал. */
    static void pierce(ServerPlayer p, LivingEntity target) {
        Vec3 to = target.position().subtract(p.position()), c = target.position().add(0, target.getBbHeight() * 0.55, 0);
        send(p, FlashPayload.PIERCE, c, to.lengthSqr() < 1e-4 ? p.getLookAngle() : to.normalize(), 1f);
    }
}
