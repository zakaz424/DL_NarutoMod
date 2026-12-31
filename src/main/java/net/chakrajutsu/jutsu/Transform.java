package net.chakrajutsu.jutsu;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.chakrajutsu.network.TransformPayload;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Хенге: Превращение (0.9.1.9). Собака → Кабан → Баран; ранг E, порог 0, N20; чакра 10–30 — облик на 60–180 с.
 * Облик моба под прицелом, если игрок убивал таких (статистика ENTITY_KILLED); иначе — прошлый облик. Боссов нет.
 * Только вид: размер, удар и здоровье прежние. Мобы не нападают, пока не ударишь (удар и так снимает облик).
 * Снимают: свой удар, полученный урон, другая техника, клавиша рассеивания, смерть, выход, смена мира. Дым в начале и в конце, как у клонов; облик видят все.
 */
@EventBusSubscriber(modid = net.chakrajutsu.ChakraJutsuMod.MODID)
public final class Transform {
    /** Как далеко ищется существо под прицелом. */
    static final double REACH = 24;
    static final float MIN_SECONDS = 60f, MAX_SECONDS = 180f;
    static final String LAST = "chakrajutsu:last_form";

    record Form(String type, long until) {}

    private static final Map<UUID, Form> FORMS = new ConcurrentHashMap<>();

    private Transform() {}

    /** Эффект техники: t — 0…1 от влитой чакры. */
    static void cast(ServerPlayer p, float t) {
        EntityType<?> type = aimed(p);
        String id = type != null ? BuiltInRegistries.ENTITY_TYPE.getKey(type).toString() : p.getPersistentData().getString(LAST);
        if (id.isEmpty() || !allowed(p, id)) {
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.transform_none"), true);
            CloneEcho.particles(p, ParticleTypes.SMOKE, p.getX(), p.getY() + 1, p.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
            return;
        }
        boolean fresh = !id.equals(p.getPersistentData().getString(LAST));
        p.getPersistentData().putString(LAST, id);
        if (fresh) sendForms(p);
        long until = p.level().getGameTime() + Math.round(Mth.lerp(t, MIN_SECONDS, MAX_SECONDS) * 20);
        FORMS.put(p.getUUID(), new Form(id, until));
        puff(p);
        // Кто уже гнался не за обидчиком — теряет цель.
        for (Mob m : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(32), m -> m.getTarget() == p && m.getLastHurtByMob() != p)) m.setTarget(null);
        send(p, id);
    }

    /** Существо под прицелом, в которое можно превратиться, или null. */
    static EntityType<?> aimed(ServerPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getViewVector(1f), end = eye.add(look.scale(REACH));
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(p, eye, end, p.getBoundingBox().expandTowards(look.scale(REACH)).inflate(1),
                e -> e instanceof LivingEntity && !(e instanceof Player) && !e.isSpectator(), REACH * REACH);
        if (hit == null) return null;
        EntityType<?> type = hit.getEntity().getType();
        return allowed(p, BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()) ? type : null;
    }

    /** Убивал ли игрок таких и не босс ли это. */
    public static boolean allowed(ServerPlayer p, String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ENTITY_TYPE.containsKey(rl)) return false;
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(rl);
        if (type.is(Tags.EntityTypes.BOSSES) || type == EntityType.PLAYER) return false;
        return p.getStats().getValue(Stats.ENTITY_KILLED.get(type)) > 0;
    }

    /** Все облики, доступные игроку: живые существа, которых он убивал, без боссов. По порядку реестра. */
    public static java.util.List<String> forms(ServerPlayer p) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(type)) continue; // только живые
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(type).toString();
            if (allowed(p, id)) out.add(id);
        }
        return out;
    }

    public static void sendForms(ServerPlayer p) {
        PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.TransformFormsPayload(forms(p), p.getPersistentData().getString(LAST)));
    }

    /** Выбрал облик в списке техник: запоминается (и после выхода), берётся, когда под прицелом никого. */
    public static void choose(ServerPlayer p, String id) {
        if (!allowed(p, id)) return;
        p.getPersistentData().putString(LAST, id);
        sendForms(p);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) sendForms(p);
    }

    /** После смерти выбранный облик остаётся. */
    @SubscribeEvent
    public static void copy(PlayerEvent.Clone e) {
        String last = e.getOriginal().getPersistentData().getString(LAST);
        if (!last.isEmpty()) e.getEntity().getPersistentData().putString(LAST, last);
    }

    /** Убил новое существо — список обликов обновится (статистика начисляется уже после события). */
    @SubscribeEvent
    public static void killed(LivingDeathEvent e) {
        if (e.getSource().getEntity() instanceof ServerPlayer p && !(e.getEntity() instanceof Player)) p.server.execute(() -> sendForms(p));
    }

    public static boolean active(Player p) {
        return FORMS.containsKey(p.getUUID());
    }

    public static String form(Player p) {
        Form f = FORMS.get(p.getUUID());
        return f == null ? "" : f.type;
    }

    /** Снять облик (с дымом). */
    public static void end(ServerPlayer p) {
        if (FORMS.remove(p.getUUID()) == null) return;
        puff(p);
        send(p, "");
    }

    private static void puff(ServerPlayer p) {
        CloneEcho.particles(p, ParticleTypes.POOF, p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ(), 24, 0.4, 0.6, 0.4, 0.03);
        CloneEcho.particles(p, ParticleTypes.CLOUD, p.getX(), p.getY() + p.getBbHeight() * 0.5, p.getZ(), 12, 0.35, 0.5, 0.35, 0.02);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PUFFER_FISH_BLOW_UP, SoundSource.PLAYERS, 0.6f, 1.4f);
    }

    private static void send(ServerPlayer p, String id) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new TransformPayload(p.getId(), id));
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Form f = FORMS.get(p.getUUID());
        if (f != null && p.level().getGameTime() >= f.until) end(p);
    }

    /** Мобы не замечают превращённого, пока он их не ударил (а удар облик снимает). */
    @SubscribeEvent
    public static void target(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() instanceof Player p && active(p) && e.getEntity().getLastHurtByMob() != p) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void hurt(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && active(p)) end(p);
        if (e.getSource().getEntity() instanceof ServerPlayer a && active(a)) end(a);
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p);
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        FORMS.remove(e.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) end(p);
    }

    /** Кто начал видеть превращённого — получает его облик. */
    @SubscribeEvent
    public static void tracking(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof Player t && e.getEntity() instanceof ServerPlayer viewer && active(t))
            PacketDistributor.sendToPlayer(viewer, new TransformPayload(t.getId(), form(t)));
    }
}
