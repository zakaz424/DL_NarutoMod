package net.narutomod.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.narutomod.NarutoMod;
import net.narutomod.chakra.Limbs;
import net.narutomod.network.MoveBoostPayload;
import net.narutomod.network.MovementStatePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Движения на чакре ног — на стороне клиента (движение игрока в Minecraft считает клиент, сервер списывает чакру):
 * усиленный прыжок (только с зажатым Ctrl; с направлением — под 45°), рывок в воздухе при отпускании R,
 * отталкивание от стены прыжком, хождение по воде и по стенам. Ужас: ввод движения обнуляется.
 */
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientMovement {
    private static boolean water, wall, wasJump, sentAny;
    private static int sentFlags = -1;
    /** Потрачено локально, пока сервер не прислал новое значение (чтобы не потратить дважды). */
    private static float spent;
    private static float lastSyncedLegs = -1f;
    private static long lastHintTick;

    static float legs() {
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

    /** Подсказка без цифр: чакры хватает, но контроля мало — нужна печать концентрации. */
    private static void hintConcentration(LocalPlayer p) {
        if (p.tickCount - lastHintTick < 60) return;
        lastHintTick = p.tickCount;
        p.displayClientMessage(Component.translatable("msg.narutomod.need_concentration"), true);
    }

    /** Хождение по воде: в ногах не меньше WATER_MIN; шифт — нырнуть. Под водой с зажатой R — всплываешь. */
    private static void tickWater(LocalPlayer p) {
        float legs = legs();
        boolean enough = legs >= Limbs.WATER_MIN;
        boolean able = enough && canSurf() && !p.input.shiftKeyDown;
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.05, p.getZ());
        double surface = Double.NaN;
        boolean deep = false;
        FluidState f = p.level().getFluidState(feet);
        if (f.is(FluidTags.WATER)) {
            BlockPos top = feet;
            // Поверхность — верх самого верхнего блока воды над ногами (до 2 блоков).
            for (int i = 0; i < 2 && p.level().getFluidState(top.above()).is(FluidTags.WATER); i++) {
                top = top.above();
                deep = true;
            }
            if (p.level().getFluidState(top.above()).is(FluidTags.WATER)) {
                deep = true;
                surface = Double.NaN; // слишком глубоко — только всплывать
            } else {
                surface = top.getY() + p.level().getFluidState(top).getHeight(p.level(), top);
            }
        } else {
            BlockPos below = feet.below();
            FluidState fb = p.level().getFluidState(below);
            if (fb.is(FluidTags.WATER) && p.level().getBlockState(feet).getCollisionShape(p.level(), feet).isEmpty()) {
                surface = below.getY() + fb.getHeight(p.level(), below);
            }
        }

        boolean nearWater = deep || !Double.isNaN(surface);
        if (nearWater && enough && !canSurf()) hintConcentration(p);

        // Под водой: зажатая R (копишь чакру в ногах) выталкивает к поверхности.
        if (deep && able && ClientEvents.charging()) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, Math.max(v.y, 0.25), v.z);
        }
        if (Double.isNaN(surface) || !able) {
            if (water) sink(p);
            water = false;
            return;
        }
        double gap = p.getY() - surface;
        double vy = p.getDeltaMovement().y;
        // Стоим, опускаемся на воду или поднялись из-под неё к поверхности.
        boolean snap = gap > -1.2 && gap < 0.15 && (water || vy <= 0.05 || gap < 0);
        if (snap && vy <= 0.3) {
            Vec3 v = p.getDeltaMovement();
            p.setPos(p.getX(), surface, p.getZ());
            p.setDeltaMovement(v.x, 0, v.z);
            p.setOnGround(true);
            p.resetFallDistance();
            p.setSwimming(false);
            if (!water) {
                splash(p, 10);
                p.playSound(SoundEvents.PLAYER_SPLASH, 0.35f, 1.6f);
            }
            water = true;
            chakraFeet(p, 0.15);
            if (p.tickCount % 5 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.003) splash(p, 3);
            if (p.tickCount % 14 == 0 && p.getDeltaMovement().horizontalDistanceSqr() > 0.003) {
                p.playSound(SoundEvents.GENERIC_SPLASH, 0.15f, 1.8f);
            }
        } else if (gap >= 0.15 || vy > 0.3) {
            water = false; // прыгнул с воды
        }
    }

    private static void sink(LocalPlayer p) {
        splash(p, 6);
        p.playSound(SoundEvents.PLAYER_SPLASH, 0.3f, 0.8f);
    }

    /** Хождение по стене: упрись в стену и иди вперёд — поднимаешься; с шифтом — висишь. */
    private static void tickWall(LocalPlayer p, boolean jump) {
        float legs = legs();
        boolean into = p.horizontalCollision && p.input.forwardImpulse > 0 && !water;
        if (into && legs >= Limbs.WALL_MIN && !canSurf()) hintConcentration(p);
        if (into && legs >= Limbs.WALL_MIN && canSurf()) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, p.input.shiftKeyDown ? 0 : 0.2, v.z);
            p.resetFallDistance();
            if (!wall) p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
            wall = true;
            wallFeedback(p);
        } else {
            wall = false;
        }
        // Отталкивание от стены: в воздухе, упёрся в стену, нажал прыжок — летишь туда, куда смотришь.
        if (jump && !wasJump && !p.onGround() && p.horizontalCollision && legs >= Limbs.BOOST_MIN) {
            double speed = Limbs.boostedJumpVelocity(legs);
            Vec3 look = p.getLookAngle();
            p.setDeltaMovement(look.scale(speed * 0.8).add(0, speed * 0.4, 0));
            boost(p, MoveBoostPayload.WALL_JUMP, legs);
            wall = false;
        }
    }

    /** Частицы блока стены и чакры под ногами, шаги по стене. */
    private static void wallFeedback(LocalPlayer p) {
        Direction facing = p.getDirection();
        BlockPos wallPos = BlockPos.containing(p.getX(), p.getY() + 0.3, p.getZ()).relative(facing);
        BlockState state = p.level().getBlockState(wallPos);
        if (p.tickCount % 3 == 0 && !state.isAir()) {
            p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state),
                    p.getX() + facing.getStepX() * 0.35, p.getY() + 0.1, p.getZ() + facing.getStepZ() * 0.35, 0, 0, 0);
        }
        chakraFeet(p, 0.3);
        if (p.tickCount % 8 == 0 && p.getDeltaMovement().y > 0.01) {
            p.playSound(state.getSoundType(p.level(), wallPos, p).getStepSound(), 0.25f, 1.1f);
        }
    }

    /** Синие искры у ступней — видно, что держит чакра. */
    private static void chakraFeet(Player p, double chance) {
        if (p.getRandom().nextDouble() > chance * 2) return;
        double a = p.getRandom().nextDouble() * Math.PI * 2;
        p.level().addParticle(ParticleTypes.DOLPHIN, p.getX() + Math.cos(a) * 0.35, p.getY() + 0.05,
                p.getZ() + Math.sin(a) * 0.35, 0, 0.01, 0);
    }

    /** Усиленный прыжок: только с зажатым Ctrl (бег) и чакрой в ногах. С направлением — под 45° туда, куда жмёшь. */
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player) return;
        if (!Minecraft.getInstance().options.keySprint.isDown()) return;
        float legs = legs();
        if (legs < Limbs.BOOST_MIN) return;
        double v0 = Limbs.boostedJumpVelocity(legs);
        float strafe = p.input.leftImpulse, forward = p.input.forwardImpulse;
        Vec3 v = p.getDeltaMovement();
        if (strafe * strafe + forward * forward > 0.01f) {
            float yaw = p.getYRot() * Mth.DEG_TO_RAD;
            double sin = Mth.sin(yaw), cos = Mth.cos(yaw);
            double dx = strafe * cos - forward * sin, dz = forward * cos + strafe * sin;
            double len = Math.sqrt(dx * dx + dz * dz);
            // Та же энергия, но под 45°: скорость делится поровну между вертикалью и горизонталью.
            double c = v0 * Math.sqrt(0.5);
            p.setDeltaMovement(dx / len * c, c, dz / len * c);
        } else {
            p.setDeltaMovement(v.x, v0, v.z);
        }
        water = false;
        boost(p, MoveBoostPayload.JUMP, legs);
    }

    /** Отпустил R без сложенной техники в воздухе — рывок туда, куда смотришь. */
    static void onChargeRelease(LocalPlayer p) {
        if (ClientState.prepared != null || p.onGround() || water || wall) return;
        float legs = legs();
        if (legs < Limbs.BOOST_MIN) return;
        p.setDeltaMovement(p.getLookAngle().scale(Limbs.boostedJumpVelocity(legs)));
        boost(p, MoveBoostPayload.DASH, legs);
    }

    private static void boost(Player p, int kind, float used) {
        spent += used;
        PacketDistributor.sendToServer(new MoveBoostPayload(kind, used));
        p.playSound(SoundEvents.BREEZE_JUMP, 0.5f, 1.2f);
        for (int i = 0; i < 8; i++) {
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

    static void reset() {
        water = wall = false;
        sentAny = false;
        spent = 0;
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
