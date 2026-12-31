package net.chakrajutsu.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/**
 * Превращение (0.9.1.9) на клиенте: вместо игрока рисуется существо его облика, повторяя поворот, шаг и взмах руки.
 * Не вышло нарисовать (существо из другого мода не рисуется отдельно) — рисуется обычный игрок, одна строка в лог на тип.
 */
@EventBusSubscriber(modid = net.chakrajutsu.ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class TransformRender {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final Map<Integer, String> FORMS = new HashMap<>();
    private static final Map<Integer, Entity> SHOWN = new HashMap<>();
    private static final Set<String> BROKEN = new HashSet<>();

    private TransformRender() {}

    public static void set(int entityId, String form) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        // Первые удачные превращения (0.9.1.10): подсказать, где выбрать другой облик — автор не нашёл список.
        if (!form.isEmpty() && !FORMS.containsKey(entityId) && mc.player != null && mc.player.getId() == entityId && ClientConfig.transformSeen() < 3) {
            ClientConfig.transformSeen(ClientConfig.transformSeen() + 1);
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.chakrajutsu.transform_where", ClientSetup.CLAN.getTranslatedKeyMessage()), false);
        }
        SHOWN.remove(entityId);
        if (form.isEmpty()) FORMS.remove(entityId);
        else FORMS.put(entityId, form);
    }

    /** Облики для списка техник и выбранный (с сервера). */
    public static java.util.List<String> killed = java.util.List.of();
    public static String chosen = "";

    public static void forms(java.util.List<String> forms, String now) {
        killed = java.util.List.copyOf(forms);
        chosen = now;
    }

    public static String form(int entityId) {
        return FORMS.getOrDefault(entityId, "");
    }

    /** Двойник-существо для игрока: создаётся один раз на облик. */
    static Entity shown(Player p) {
        String form = FORMS.get(p.getId());
        if (form == null || BROKEN.contains(form)) return null;
        Entity e = SHOWN.get(p.getId());
        if (e != null) return e;
        try {
            ResourceLocation rl = ResourceLocation.tryParse(form);
            EntityType<?> type = rl == null ? null : BuiltInRegistries.ENTITY_TYPE.get(rl);
            e = type == null ? null : type.create(p.level());
        } catch (Throwable x) {
            e = null;
        }
        if (e == null) { broken(form, "could not be created"); return null; }
        if (e instanceof Mob m) m.setNoAi(true);
        e.noPhysics = true;
        SHOWN.put(p.getId(), e);
        return e;
    }

    private static void broken(String form, String why) {
        if (BROKEN.add(form)) LOG.warn("Transformation: {} {}, drawing the player instead", form, why);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        var level = Minecraft.getInstance().level;
        if (level == null) { FORMS.clear(); SHOWN.clear(); return; }
        SHOWN.entrySet().removeIf(en -> !(level.getEntity(en.getKey()) instanceof Player));
        for (var en : SHOWN.entrySet()) {
            if (!(level.getEntity(en.getKey()) instanceof Player p)) continue;
            Entity m = en.getValue();
            m.tickCount = p.tickCount;
            if (m instanceof LivingEntity l) {
                float moved = (float) Math.min(1.0, Math.hypot(p.getX() - p.xo, p.getZ() - p.zo) * 4.0);
                l.walkAnimation.update(moved, 0.4f);
            }
        }
    }

    @SubscribeEvent
    public static void render(RenderPlayerEvent.Pre e) {
        Player p = e.getEntity();
        Entity m = shown(p);
        if (m == null) return;
        float pt = e.getPartialTick();
        m.setPos(p.getX(), p.getY(), p.getZ());
        m.xo = p.xo; m.yo = p.yo; m.zo = p.zo;
        m.setYRot(p.getYRot()); m.yRotO = p.yRotO;
        m.setXRot(p.getXRot()); m.xRotO = p.xRotO;
        m.setOnGround(p.onGround());
        if (m instanceof LivingEntity l) {
            l.yBodyRot = p.yBodyRot; l.yBodyRotO = p.yBodyRotO;
            l.yHeadRot = p.yHeadRot; l.yHeadRotO = p.yHeadRotO;
            l.swinging = p.swinging; l.attackAnim = p.attackAnim; l.oAttackAnim = p.oAttackAnim;
            l.hurtTime = p.hurtTime;
        }
        try {
            var renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(m);
            renderer.render(m, net.minecraft.util.Mth.lerp(pt, p.yRotO, p.getYRot()), pt, e.getPoseStack(), e.getMultiBufferSource(), e.getPackedLight());
            e.setCanceled(true);
        } catch (Throwable x) {
            SHOWN.remove(p.getId());
            broken(FORMS.get(p.getId()), "failed to render (" + x + ")");
        }
    }
}