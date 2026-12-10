package net.narutomod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.narutomod.NarutoMod;
import net.narutomod.chakra.Limbs;
import net.narutomod.network.MoveBoostPayload;
import net.narutomod.network.MovementStatePayload;
import net.minecraft.tags.FluidTags;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Движения на чакре ног — на стороне клиента (движение игрока в Minecraft считает клиент):
 * усиленный прыжок (с направлением — под 45°), рывок в воздухе при отпускании R,
 * отталкивание от стены прыжком, хождение по воде и по стенам. Сервер списывает чакру по пакетам.
 * Ужас: тело не слушается — ввод движения обнуляется.
 */
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientMovement {
    private static boolean water, wall, wasJump, sentAny;
    private static int sentFlags = -1;
    /** Чтобы не тратить чакру дважды, пока сервер не прислал новое значение. */
    private static float spent;
    private static float lastSyncedLegs = -1f;

    private static float legs() {
        if (ClientState.legs != lastSyncedLegs) {
            lastSyncedLegs = ClientState.legs;
            spent = 0f;
        }
        return Math.max(0f, ClientState.legs - spent);
    }

    private static boolean canSurf() {
        return Limbs.canWalkOnSurfaces(ClientState.control, ClientState.concentration);
    }

    @SubscribeEvent
    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
        if (p.isSpectator() || p.getAbilities().flying || p.isPassenger()) {
            water = wall = false;
            sendState();
            return;
        }
        boolean jump = p.input.jumping;
        tickWater(p);
        tickWall(p, jump);
        wasJump = jump;
        sendState();
    }

    /** Хождение по воде: в ногах от WATER_MIN (встать можно только до WATER_MAX); шифт — нырнуть. */
    private static void tickWater(LocalPlayer p) {
        float legs = legs();
        boolean able = legs >= Limbs.WATER_MIN && canSurf() && !p.input.shiftKeyDown;
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        BlockPos below = feet.below();
        double surface = Double.NaN;
        FluidState f = p.level().getFluidState(feet);
        if (f.is(FluidTags.WATER)) {
            surface = feet.getY() + f.getHeight(p.level(), feet);
            // Глубоко под водой: держишь R — чакра выталкивает к поверхности.
            if (p.level().getFluidState(feet.above()).is(FluidTags.WATER)) {
                if (able && ClientEvents.charging()) {
                    Vec3 v = p.getDeltaMovement();
                    p.setDeltaMovement(v.x, Math.max(v.y, 0.22), v.z);
                }
                water = false;
                return;
            }
        } else {
            FluidState fb = p.level().getFluidState(below);
            if (fb.is(FluidTags.WATER) && p.level().getBlockState(feet).isAir()) surface = below.getY() + fb.getHeight(p.level(), below);
        }
        if (!Double.isNaN(surface) && legs >= Limbs.WATER_MIN && !canSurf() && p.tickCount % 60 == 0) {
            p.displayClientMessage(net.minecraft.network.chat.Component.translatable("msg.narutomod.need_concentration"), true);
        }
        if (Double.isNaN(surface) || !able) {
            water = false;
            return;
        }
        double gap = p.getY() - surface;
        // Встать: идёшь уже по воде, или опускаешься на неё, или поднялся из-под неё (окно WATER_MIN…WATER_MAX).
        boolean landing = !water && legs <= Limbs.WATER_MAX && p.getDeltaMovement().y <= 0.05;
        if ((water || landing) && gap > -0.7 && gap < 0.12 && p.getDeltaMovement().y <= 0.05) {
            Vec3 v = p.getDeltaMovement();
            p.setPos(p.getX(), surface, p.getZ());
            p.setDeltaMovement(v.x, 0, v.z);
            p.setOnGround(true);
            p.resetFallDistance();
            if (!water) splash(p, 8);
            water = true;
            if (p.tickCount % 6 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.004) splash(p, 2);
        } else if (gap >= 0.12 || p.getDeltaMovement().y > 0.05) {
            water = false; // прыгнул с воды
        }
    }

    /** Хождение по стене: упрись в стену и иди вперёд — поднимаешься; с шифтом — висишь. */
    private static void tickWall(LocalPlayer p, boolean jump) {
        float legs = legs();
        boolean into = p.horizontalCollision && p.input.forwardImpulse > 0;
        if (into && !water && legs >= Limbs.WALL_MIN && canSurf()) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, p.input.shiftKeyDown ? 0 : 0.2, v.z);
            p.resetFallDistance();
            wall = true;
        } else {
            wall = false;
        }
        // Отталкивание от стены: в воздухе, упёрся в стену, нажал прыжок — летишь туда, куда смотришь.
        if (jump && !wasJump && !p.onGround() && p.horizontalCollision && legs >= Limbs.BOOST_MIN) {
            float used = Math.min(legs, Limbs.BOOST_USE);
            float k = used / Limbs.BOOST_USE;
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.scale(0.7 + 0.8 * k).add(0, 0.3, 0));
            boost(p, MoveBoostPayload.WALL_JUMP, used);
            wall = false;
        }
    }

    /** Усиленный прыжок: с направлением — под 45° туда, куда жмёшь; без — вверх. */
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
        float legs = legs();
        if (legs < Limbs.BOOST_MIN) return;
        float used = Math.min(legs, Limbs.BOOST_USE);
        float k = used / Limbs.BOOST_USE;
        float strafe = p.input.leftImpulse, forward = p.input.forwardImpulse;
        Vec3 v = p.getDeltaMovement();
        if (strafe * strafe + forward * forward > 0.01f) {
            float yaw = p.getYRot() * Mth.DEG_TO_RAD;
            double sin = Mth.sin(yaw), cos = Mth.cos(yaw);
            double dx = strafe * cos - forward * sin, dz = forward * cos + strafe * sin;
            double len = Math.sqrt(dx * dx + dz * dz);
            double speed = 0.55 + 0.75 * k; // под 45°: горизонталь = вертикаль
            p.setDeltaMovement(dx / len * speed, Math.max(v.y, speed), dz / len * speed);
        } else {
            p.setDeltaMovement(v.x, v.y + 0.3 + 0.6 * k, v.z);
        }
        water = false;
        boost(p, MoveBoostPayload.JUMP, used);
    }

    /** Отпустил R без сложенной техники в воздухе — рывок туда, куда смотришь. */
    static void onChargeRelease(LocalPlayer p) {
        if (ClientState.prepared != null || p.onGround() || water || wall) return;
        float legs = legs();
        if (legs < Limbs.BOOST_MIN) return;
        float used = Math.min(legs, Limbs.BOOST_USE);
        float k = used / Limbs.BOOST_USE;
        p.setDeltaMovement(p.getLookAngle().scale(0.8 + 1.0 * k));
        boost(p, MoveBoostPayload.DASH, used);
    }

    private static void boost(Player p, int kind, float used) {
        spent += used;
        PacketDistributor.sendToServer(new MoveBoostPayload(kind, used));
        for (int i = 0; i < 6; i++) {
            p.level().addParticle(ParticleTypes.CLOUD, p.getX(), p.getY() + 0.1, p.getZ(),
                    (p.getRandom().nextDouble() - 0.5) * 0.2, 0.02, (p.getRandom().nextDouble() - 0.5) * 0.2);
        }
    }

    private static void splash(Player p, int n) {
        for (int i = 0; i < n; i++) {
            p.level().addParticle(ParticleTypes.SPLASH, p.getX() + (p.getRandom().nextDouble() - 0.5) * 0.8, p.getY(),
                    p.getZ() + (p.getRandom().nextDouble() - 0.5) * 0.8, 0, 0.1, 0);
        }
    }

    private static void sendState() {
        int flags = (ClientState.concentration ? MovementStatePayload.CONCENTRATION : 0)
                | (water ? MovementStatePayload.WATER : 0) | (wall ? MovementStatePayload.WALL : 0);
        if (flags != sentFlags || !sentAny) {
            sentFlags = flags;
            sentAny = true;
            PacketDistributor.sendToServer(new MovementStatePayload(flags));
        }
    }

    /** Ужас: тело не слушается. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        if (!ClientState.horror) return;
        var in = event.getInput();
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    private ClientMovement() {}
}
