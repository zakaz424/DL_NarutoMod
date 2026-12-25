package net.chakrajutsu.item;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.network.WeightDropPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Сброс гирь (0.9.1.3, хозяин утвердил все 8 пунктов монтажёра, числа ускорения — 25.12):
 * <ol>
 *   <li>отдельная клавиша (B), а не снятие в инвентаре: наклон, отстегнул, держит перед собой, роняет (поза — client.WeightDropClient);</li>
 *   <li>удар о землю: глухой звук, столб пыли, трещины на блоках вокруг (только вид, блоки целы);</li>
 *   <li>дрожь камеры у всех рядом, вблизи сильнее, без урона и отброса, по той же настройке, что приземление;</li>
 *   <li>гири остаются лежать предметом;</li>
 *   <li>с высоты удар сильнее (дальше дрожь, гуще пыль);</li>
 *   <li>ускорение +30% на 10 с, только если гири носили 5 минут подряд (всё в серверном конфиге): снять-надеть его не копит;</li>
 *   <li>дрожь не чаще раза в 10 с на игрока, гири сбросить можно и раньше — просто без тряски.</li>
 * </ol>
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class WeightDrop {
    /** Тиков от нажатия до того, как гири выпали из рук. */
    public static final int HOLD = 22;
    private static final ResourceLocation BOOST = ChakraJutsuMod.id("weights_dropped");
    /** Трещины держатся столько тиков. */
    private static final int CRACK_TICKS = 70;

    private record Fall(ItemEntity item, double fromY, long at) {}

    private static final Map<UUID, Long> STARTED = new HashMap<>(), WORN_SINCE = new HashMap<>(), SHOOK = new HashMap<>(), BOOST_UNTIL = new HashMap<>();
    private static final Map<UUID, Fall> FALLING = new HashMap<>();
    private static final Map<UUID, Boolean> EARNED = new HashMap<>();
    private static final java.util.List<long[]> CRACKS = new java.util.ArrayList<>(); // {fakeId, x, y, z, until, levelHash}

    private WeightDrop() {}

    /** Нажата клавиша сброса. */
    public static void request(ServerPlayer p) {
        if (!LegWeights.worn(p) || STARTED.containsKey(p.getUUID()) || !p.isAlive() || p.isSpectator()) return;
        long now = p.level().getGameTime();
        STARTED.put(p.getUUID(), now);
        Long since = WORN_SINCE.get(p.getUUID());
        EARNED.put(p.getUUID(), since != null && now - since >= ServerConfig.weightsWornMinutes() * 1200L);
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(p, new WeightDropPayload(p.getId(), WeightDropPayload.START, 0, 0, 0, 0f));
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_CHAIN.value(), SoundSource.PLAYERS, 0.8f, 0.7f);
    }

    /** Сколько ещё тиков ускорения (для тестов). */
    public static long boostLeft(ServerPlayer p) {
        return Math.max(0, BOOST_UNTIL.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime());
    }

    /** Для тестов: гири надеты столько тиков назад. */
    public static void wornFor(ServerPlayer p, long ticks) {
        WORN_SINCE.put(p.getUUID(), p.level().getGameTime() - ticks);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        UUID id = p.getUUID();
        long now = p.level().getGameTime();
        // Сколько носит подряд.
        if (LegWeights.worn(p)) WORN_SINCE.putIfAbsent(id, now);
        else WORN_SINCE.remove(id);
        Long start = STARTED.get(id);
        if (start != null && now - start >= HOLD) {
            STARTED.remove(id);
            if (LegWeights.worn(p)) release(p);
        }
        Fall f = FALLING.get(id);
        if (f != null && (f.item.onGround() || f.item.isInWater() || f.item.isRemoved() || now - f.at > 100)) {
            FALLING.remove(id);
            thud(p, f);
        }
        // Ускорение после сброса.
        AttributeInstance speed = p.getAttribute(Attributes.MOVEMENT_SPEED);
        boolean on = now < BOOST_UNTIL.getOrDefault(id, 0L) && !LegWeights.worn(p);
        if (speed != null && on != speed.hasModifier(BOOST)) {
            if (on) speed.addTransientModifier(new AttributeModifier(BOOST, ServerConfig.weightsBoost(), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            else speed.removeModifier(BOOST);
        }
    }

    /** Гири выпали из рук: предмет на землю под ноги, дальше он падает сам. */
    private static void release(ServerPlayer p) {
        ItemStack weights = p.getItemBySlot(EquipmentSlot.LEGS).copy();
        p.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
        WORN_SINCE.remove(p.getUUID());
        ItemEntity item = new ItemEntity(p.level(), p.getX(), p.getY() + 0.2, p.getZ(), weights, 0, -0.1, 0);
        item.setPickUpDelay(30);
        p.level().addFreshEntity(item);
        FALLING.put(p.getUUID(), new Fall(item, item.getY(), p.level().getGameTime()));
        if (Boolean.TRUE.equals(EARNED.remove(p.getUUID())) && ServerConfig.weightsBoost() > 0f) {
            BOOST_UNTIL.put(p.getUUID(), p.level().getGameTime() + ServerConfig.weightsBoostSeconds() * 20L);
            p.displayClientMessage(Component.translatable("msg.chakrajutsu.weights_light"), true);
        }
    }

    /** Сила удара от высоты падения гирь: 1 с земли, до 3 с высоты 16 блоков и выше. */
    public static float power(double fell) {
        return (float) (1.0 + Math.min(2.0, Math.max(0.0, fell - 0.5) / 8.0));
    }

    private static void thud(ServerPlayer p, Fall f) {
        if (!(p.level() instanceof ServerLevel level)) return;
        double x = f.item.getX(), y = f.item.getY(), z = f.item.getZ();
        float power = power(f.fromY - y);
        long now = level.getGameTime();
        boolean shake = now - SHOOK.getOrDefault(p.getUUID(), -100000L) >= ServerConfig.weightsShakeCooldown() * 20L;
        BlockPos under = BlockPos.containing(x, y - 0.2, z);
        BlockState ground = level.getBlockState(under);
        level.playSound(null, x, y, z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f + 0.25f * power, 0.5f);
        if (!shake) return;
        SHOOK.put(p.getUUID(), now);
        level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.35f * power, 0.45f);
        if (!ground.isAir()) {
            BlockParticleOption dust = new BlockParticleOption(ParticleTypes.BLOCK, ground);
            level.sendParticles(dust, x, y + 0.1, z, (int) (30 * power), 0.4 * power, 0.1, 0.4 * power, 0.15);
            for (int i = 0; i < 6 * power; i++) level.sendParticles(dust, x, y + 0.3 + i * 0.25, z, 4, 0.2, 0.1, 0.2, 0.02); // столб
        }
        level.sendParticles(ParticleTypes.POOF, x, y + 0.2, z, (int) (10 * power), 0.6 * power, 0.05, 0.6 * power, 0.03);
        // Трещины: вид разрушения на блоках вокруг (блоки целы), гаснут через CRACK_TICKS.
        int reach = Math.round(power);
        int n = 0;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (dx * dx + dz * dz > reach * reach + 1) continue;
            BlockPos at = under.offset(dx, 0, dz);
            if (level.getBlockState(at).isAir()) continue;
            int stage = Math.max(1, (int) (5 * power) - 2 * (Math.abs(dx) + Math.abs(dz)));
            int fake = -0x5EED - p.getId() * 64 - n++;
            level.destroyBlockProgress(fake, at, Math.min(9, stage));
            CRACKS.add(new long[]{fake, at.getX(), at.getY(), at.getZ(), now + CRACK_TICKS, level.dimension().location().hashCode()});
        }
        PacketDistributor.sendToPlayersNear(level, null, x, y, z, 64, new WeightDropPayload(p.getId(), WeightDropPayload.THUD, x, y, z, power));
    }

    @SubscribeEvent
    public static void onServerTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        if (CRACKS.isEmpty()) return;
        var server = event.getServer();
        long now = server.overworld().getGameTime();
        CRACKS.removeIf(c -> {
            if (now < c[4]) return false;
            for (ServerLevel l : server.getAllLevels()) if (l.dimension().location().hashCode() == (int) c[5]) l.destroyBlockProgress((int) c[0], new BlockPos((int) c[1], (int) c[2], (int) c[3]), -1);
            return true;
        });
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        STARTED.remove(id);
        FALLING.remove(id);
        WORN_SINCE.remove(id);
        BOOST_UNTIL.remove(id);
        EARNED.remove(id);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        STARTED.clear(); FALLING.clear(); WORN_SINCE.clear(); SHOOK.clear(); BOOST_UNTIL.clear(); EARNED.clear(); CRACKS.clear();
    }
}