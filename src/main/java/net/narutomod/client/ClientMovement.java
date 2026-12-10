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
import net.narutomod.chakra.WallState;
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
 * усиленный прыжок (только с зажатым шифтом; с направлением — под 45°), рывок в воздухе при отпускании R,
 * зацеп за стену в воздухе (Shift, смотришь на стену; отпустил Shift — рывок), хождение по воде и по стенам,
 * ловкость в полёте (дольше зависание в верхней точке, медленнее падение). Ужас: ввод движения обнуляется.
 */
@EventBusSubscriber(modid = NarutoMod.MODID, value = Dist.CLIENT)
public final class ClientMovement {
    private static boolean water, wall, wasJump, sentAny;
    /** Сторона стены, на которой стоит игрок (Direction 2D), −1 — не на стене. */
    private static int wallSide = -1;
    private static int wallCooldown;
    /** Сколько тиков подряд игрок шагом упирается в стену (на стену встают не от случайного касания). */
    private static int pushTicks;
    /** Зацеп за стену в воздухе: сторона стены (Direction 2D), −1 — нет; сколько тиков висит. Тело вертикально. */
    private static int grabSide = -1, grabTicks;
    /** Shift до того, как его сняли на зацепе (иначе ваниль присаживает персонажа в воздухе). */
    private static boolean inShift;

    static int grabSide() {
        return grabSide;
    }
    /** Сколько тиков подряд зажат шифт (на воде ныряем не сразу — шифт+прыжок прыгает с воды). */
    private static int shiftTicks;
    /** Ввод движения, снятый до того, как его обнулили на стене (ваниль не должна двигать игрока по своему yaw). */
    private static float inForward, inStrafe;

    static int wallSide() {
        return wallSide;
    }

    /** Бежит по стене: Ctrl зажат и есть ввод движения (ванильный спринт на стене сбрасывается). */
    static boolean wallRunning() {
        return wallSide >= 0 && Minecraft.getInstance().options.keySprint.isDown() && (inForward != 0 || inStrafe != 0)
                && !Minecraft.getInstance().player.input.shiftKeyDown;
    }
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
            grabSide = -1;
            if (wallSide >= 0) detach(p, p.getDeltaMovement());
            sendState();
            return;
        }
        boolean jump = p.input.jumping;
        shiftTicks = p.input.shiftKeyDown ? shiftTicks + 1 : 0;
        tickWater(p);
        tickWall(p, jump);
        agilityAir(p);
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
        // Шифт — нырнуть, но не в первые тики: шифт+прыжок — усиленный прыжок с воды.
        boolean dive = p.input.shiftKeyDown && shiftTicks > 6 && !p.input.jumping;
        boolean able = enough && canSurf() && !dive;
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

    /**
     * Хождение по стене: упрись в стену (иди в неё) — персонаж встаёт на стену ногами, горизонтально
     * (поворот модели и камеры — BodyPose). На стене W/S/A/D двигают по стене относительно взгляда,
     * шифт — висеть, прыжок — оттолкнуться от стены. Кончилась чакра или стена — падаешь;
     * дошёл до верхнего края — запрыгиваешь наверх.
     */
    private static void tickWall(LocalPlayer p, boolean jump) {
        float legs = legs();
        if (wallCooldown > 0) wallCooldown--;
        if (wallSide < 0) {
            wall = false;
            // На стену встают только шагом: подбежал спринтом — просто упёрся. На стене бежать можно.
            boolean into = grabSide < 0 && p.horizontalCollision && p.input.forwardImpulse > 0 && !water && wallCooldown == 0 && !p.isSprinting()
                    && !Minecraft.getInstance().options.keySprint.isDown();
            pushTicks = into ? pushTicks + 1 : 0;
            if (into && pushTicks >= 4 && legs >= Limbs.WALL_MIN && tallWallAt(p, p.getDirection()) && roomOnWall(p, p.getDirection())) {
                if (!canSurf()) {
                    hintConcentration(p);
                } else {
                    attach(p, p.getDirection().get2DDataValue());
                    p.playSound(SoundEvents.STONE_STEP, 0.4f, 1.2f);
                }
            }
            // Зацеп в воздухе (отдельно от хождения по стене): летишь возле стены, смотришь на неё и жмёшь Shift.
            if (grabSide >= 0) {
                tickGrab(p);
            } else if (!p.onGround() && p.input.shiftKeyDown && shiftTicks <= 6 && !water && wallCooldown == 0 && !p.isInWater()) {
                startGrab(p);
            }
            if (wallSide < 0) return;
        }

        Direction side = Direction.from2DDataValue(wallSide);
        Vec3 out = new Vec3(-side.getStepX(), 0, -side.getStepZ());
        if (legs < Limbs.WALL_MIN || !canSurf() || water) {
            detach(p, p.getDeltaMovement().add(out.scale(0.15)));
            return;
        }
        if (jump && !wasJump) {
            // Отскок от стены — по взгляду, с энергией рывка; взгляд в стену отражается наружу.
            Vec3 v;
            if (legs >= Limbs.BOOST_MIN) {
                double speed = Limbs.boostedJumpVelocity(legs);
                Vec3 look = p.getLookAngle();
                double away = look.dot(out);
                Vec3 dir = away < 0.3 ? look.add(out.scale(0.3 - away)) : look;
                v = dir.normalize().scale(speed);
                boost(p, MoveBoostPayload.WALL_JUMP, legs);
            } else {
                v = out.scale(0.3).add(0, 0.2, 0);
            }
            detach(p, v);
            wallCooldown = 10;
            return;
        }

        float f = inForward, s = inStrafe;
        if (p.input.shiftKeyDown) f = s = 0f; // висеть
        Vec3 move = BodyPose.wallMove(wallSide, p.getYRot(), p.getXRot(), f, s);
        double speed = Minecraft.getInstance().options.keySprint.isDown() ? 0.22 : 0.13;
        move = move.scale(speed);

        if (!wallAt(p, side)) {
            // Стена кончилась: наверху — запрыгнуть на край, иначе — падение.
            detach(p, move.y > 0.01 ? out.scale(-0.25).add(0, 0.45, 0) : p.getDeltaMovement());
            wallCooldown = 10;
            return;
        }
        if ((p.onGround() && move.y < -0.01) || !p.level().noCollision(p, WallState.below(p.position(), wallSide))) {
            // Спустился низко (до земли меньше 1,4 от линии тела): встаёт на землю вертикально, камера плавно возвращается.
            detach(p, new Vec3(0, -0.1, 0));
            wallCooldown = 10;
            return;
        }
        // Лёгкий прижим к стене (хитбокс и так упирается в неё); гравитацию гасит то, что скорость задаётся каждый тик.
        p.setDeltaMovement(move.add(out.scale(-0.02)));
        p.resetFallDistance();
        wall = true;
        wallFeedback(p, side, move.length() > 0.01);
    }

    /** Встал на стену: «низ» — в стену, ступни на её поверхности, хитбокс повёрнут (WallState). */
    private static void attach(LocalPlayer p, int side) {
        attach(p, side, WallState.RAISE);
    }

    private static void attach(LocalPlayer p, int side, double raise) {
        wallSide = side;
        WallState.CLIENT.put(p.getId(), side);
        p.setPos(WallState.onWall(p.position(), side, raise));
        p.setDeltaMovement(Vec3.ZERO);
    }

    private static void detach(LocalPlayer p, Vec3 v) {
        int side = wallSide;
        wallSide = -1;
        wall = false;
        if (WallState.CLIENT.remove(p.getId()) != null && side >= 0) p.setPos(WallState.offWall(p.position(), side));
        p.setDeltaMovement(v);
    }

    /**
     * Зацеп: стена в пределах блока по взгляду (угол с её нормалью меньше 60°), на уровне рук — твёрдый блок.
     * Чакра не нужна, ориентация не меняется: персонаж подтягивается к стене и висит вертикально.
     */
    private static void startGrab(LocalPlayer p) {
        Vec3 look = p.getLookAngle();
        double hl = Math.sqrt(look.x * look.x + look.z * look.z);
        if (hl < 0.2) return;
        Direction d = Direction.getNearest(look.x, 0, look.z);
        if ((look.x * d.getStepX() + look.z * d.getStepZ()) / hl < 0.5) return;
        boolean xAxis = d.getAxis() == Direction.Axis.X;
        int step = xAxis ? d.getStepX() : d.getStepZ();
        double center = xAxis ? p.getX() : p.getZ();
        double edge = center + step * 0.3;
        int first = Mth.floor(edge + step * 0.001);
        for (int k = 0; k <= 1; k++) {
            int b = first + step * k;
            double face = step > 0 ? b : b + 1;
            double gap = (face - edge) * step;
            if (gap < -0.01 || gap > 1.0) continue;
            if (!solid(p, xAxis, b, p.getY() + 1.1)) continue;
            double shift = (face - step * 0.3001) - center;
            Vec3 delta = xAxis ? new Vec3(shift, 0, 0) : new Vec3(0, 0, shift);
            if (!p.level().noCollision(p, p.getBoundingBox().move(delta).deflate(0.01))) return;
            p.setPos(p.position().add(delta));
            p.setDeltaMovement(Vec3.ZERO);
            p.resetFallDistance();
            grabSide = d.get2DDataValue();
            grabTicks = 0;
            PacketDistributor.sendToServer(new MoveBoostPayload(MoveBoostPayload.WALL_GRAB, 0f));
            BlockPos at = xAxis ? BlockPos.containing(b + 0.5, p.getY() + 1.1, p.getZ()) : BlockPos.containing(p.getX(), p.getY() + 1.1, b + 0.5);
            BlockState state = p.level().getBlockState(at);
            p.playSound(state.getSoundType(p.level(), at, p).getHitSound(), 0.8f, 0.8f);
            p.playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.5f, 1.4f);
            for (int i = 0; i < 12; i++) {
                p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), p.getX() + d.getStepX() * 0.3,
                        p.getY() + 1.6 + (p.getRandom().nextDouble() - 0.5) * 0.3, p.getZ() + d.getStepZ() * 0.3, 0, -0.05, 0);
            }
            return;
        }
    }

    /** Висит у стены до ~2,5 с (с ловкостью до 4 с), можно вертеть камерой и копить чакру. Отпустил Shift — рывок. */
    private static void tickGrab(LocalPlayer p) {
        Direction d = Direction.from2DDataValue(grabSide);
        Vec3 out = new Vec3(-d.getStepX(), 0, -d.getStepZ());
        grabTicks++;
        boolean xAxis = d.getAxis() == Direction.Axis.X;
        int step = xAxis ? d.getStepX() : d.getStepZ();
        int column = Mth.floor((xAxis ? p.getX() : p.getZ()) + step * 0.31);
        if (p.onGround() || water || p.isInWater() || !solid(p, xAxis, column, p.getY() + 1.1)) {
            endGrab(p, p.getDeltaMovement());
            return;
        }
        if (grabTicks > 50 + Math.round(30 * ClientState.agility)) {
            // Руки устали — соскальзывает.
            endGrab(p, new Vec3(0, -0.15, 0));
            p.playSound(SoundEvents.GRAVEL_STEP, 0.4f, 1.3f);
            return;
        }
        if (!inShift) {
            // Рывок по взгляду (взгляд в стену отражается наружу). Без чакры — слабый, с чакрой — как Ctrl-рывок.
            Vec3 look = p.getLookAngle();
            double away = look.dot(out);
            Vec3 dir = (away < 0.3 ? look.add(out.scale(0.3 - away)) : look).normalize();
            float legs = legs();
            Vec3 v;
            if (legs >= Limbs.BOOST_MIN) {
                v = dir.scale(Limbs.boostedJumpVelocity(legs));
                boost(p, MoveBoostPayload.WALL_JUMP, legs);
            } else {
                v = dir.scale(0.5);
                p.playSound(SoundEvents.BREEZE_JUMP, 0.3f, 1.5f);
            }
            endGrab(p, v);
            return;
        }
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
    }

    private static void endGrab(LocalPlayer p, Vec3 v) {
        grabSide = -1;
        grabTicks = 0;
        wallCooldown = 8;
        p.setDeltaMovement(v);
    }

    private static boolean solid(LocalPlayer p, boolean xAxis, int b, double y) {
        BlockPos pos = xAxis ? BlockPos.containing(b + 0.5, y, p.getZ()) : BlockPos.containing(p.getX(), y, b + 0.5);
        return !p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty();
    }

    /**
     * Ловкость в полёте (только в обычном воздухе): у верхней точки прыжка (|vY| &lt; 0,15) гравитация слабее
     * на 50% × ловкость — дольше зависаешь; при падении — на 20% × ловкость и предельная скорость ниже до 20%.
     * При ловкости 0 физика ванильная. Урон от падения сервер считает от фактического движения.
     */
    private static void agilityAir(LocalPlayer p) {
        float a = ClientState.agility;
        if (a <= 0f || wallSide >= 0 || grabSide >= 0 || water || p.onGround() || p.isInWater() || p.isInLava() || p.isFallFlying()
                || p.onClimbable() || p.isNoGravity() || p.getAbilities().flying
                || p.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION) || p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING)) return;
        Vec3 v = p.getDeltaMovement();
        double vy = v.y;
        double relief = Math.abs(vy) < 0.15 ? 0.5 * a : vy < 0 ? 0.2 * a : 0.0;
        vy += p.getGravity() * relief * Limbs.DRAG;
        vy = Math.max(vy, -3.92 * (1.0 - 0.2 * a));
        p.setDeltaMovement(v.x, vy, v.z);
    }

    /** Стена в полный рост (у ног и у головы): на ступеньку или блок в один высотой не встаём. */
    private static boolean tallWallAt(LocalPlayer p, Direction d) {
        for (double dy : new double[]{0.2, 1.2}) {
            BlockPos pos = BlockPos.containing(p.getX() + d.getStepX() * 0.5, p.getY() + dy, p.getZ() + d.getStepZ() * 0.5);
            if (p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) return false;
        }
        return true;
    }

    /** Есть ли место для повёрнутого тела на стене (иначе не встаём — чтобы не уйти в землю или блок). */
    private static boolean roomOnWall(LocalPlayer p, Direction d) {
        int side = d.get2DDataValue();
        // Тело ляжет на уровне прежних глаз: нужно место для него и запас до земли и потолка.
        return p.level().noCollision(p, WallState.clearance(WallState.onWall(p.position(), side), side));
    }

    /** Есть ли твёрдая стена с этой стороны (стоя — у ног или головы, на стене — под ступнями). */
    private static boolean wallAt(LocalPlayer p, Direction d) {
        double[] heights = wallSide >= 0 ? new double[]{-0.25, 0.25} : new double[]{0.2, 1.2};
        for (double dy : heights) {
            BlockPos pos = BlockPos.containing(p.getX() + d.getStepX() * 0.5, p.getY() + dy, p.getZ() + d.getStepZ() * 0.5);
            if (!p.level().getBlockState(pos).getCollisionShape(p.level(), pos).isEmpty()) return true;
        }
        return false;
    }

    /** Частицы блока стены и чакры у ступней, шаги по стене. */
    private static void wallFeedback(LocalPlayer p, Direction facing, boolean moving) {
        // Ступни стоят на поверхности стены: блок под ними — по направлению к стене.
        BlockPos wallPos = BlockPos.containing(p.getX() + facing.getStepX() * 0.5, p.getY(), p.getZ() + facing.getStepZ() * 0.5);
        BlockState state = p.level().getBlockState(wallPos);
        double ox = -facing.getStepX() * 0.1, oz = -facing.getStepZ() * 0.1;
        if (p.tickCount % 3 == 0 && !state.isAir() && moving) {
            p.level().addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), p.getX() + ox, p.getY(), p.getZ() + oz, 0, 0, 0);
        }
        if (p.getRandom().nextDouble() < 0.6) {
            double a = p.getRandom().nextDouble() * Math.PI * 2;
            p.level().addParticle(ParticleTypes.DOLPHIN, p.getX() + ox + Math.cos(a) * 0.3 * Math.abs(facing.getStepZ()),
                    p.getY() + Math.sin(a) * 0.3, p.getZ() + oz + Math.cos(a) * 0.3 * Math.abs(facing.getStepX()), 0, 0, 0);
        }
        if (p.tickCount % 8 == 0 && moving) {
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

    /**
     * Прыжки на чакре в ногах: Shift + прыжок — усиленный прыжок вверх (+1,5…+3 блока);
     * Ctrl + прыжок — рывок туда, куда смотришь (та же энергия); если при этом бежал — в 1,5 раза сильнее
     * и с подбросом вверх (дуга, как прыжки с ветки на ветку).
     * Без Shift и Ctrl — обычный прыжок, чакра не тратится.
     */
    @SubscribeEvent
    public static void onJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof LocalPlayer p) || p != Minecraft.getInstance().player || wallSide >= 0) return;
        var options = Minecraft.getInstance().options;
        boolean up = options.keyShift.isDown(), dash = options.keySprint.isDown();
        if (!up && !dash) return;
        float legs = legs();
        if (legs < Limbs.BOOST_MIN) return;
        double v0 = Limbs.boostedJumpVelocity(legs);
        if (up) {
            Vec3 v = p.getDeltaMovement();
            p.setDeltaMovement(v.x, v0, v.z);
        } else {
            if (p.isSprinting()) {
                // На бегу — сильнее и с подбросом вверх: дуга, как прыжки ниндзя с ветки на ветку.
                p.setDeltaMovement(p.getLookAngle().scale(v0 * 1.5).add(0, 0.5, 0));
            } else {
                p.setDeltaMovement(p.getLookAngle().scale(v0));
            }
        }
        water = false;
        boost(p, MoveBoostPayload.JUMP, legs);
    }
    /** Отпустил R без сложенной техники в воздухе — рывок туда, куда смотришь. */
    static void onChargeRelease(LocalPlayer p) {
        if (ClientState.prepared != null || p.onGround() || water || wall || grabSide >= 0) return;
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
                | (water ? MovementStatePayload.WATER : 0) | (wall ? MovementStatePayload.WALL : 0)
                | (wall && wallSide >= 0 ? (wallSide + 1) << MovementStatePayload.SIDE_SHIFT : 0)
                | (wall && wallRunning() ? MovementStatePayload.WALL_RUN : 0)
                | (grabSide >= 0 ? (grabSide + 1) << MovementStatePayload.GRAB_SHIFT : 0);
        if (flags != sentFlags || !sentAny) {
            sentFlags = flags;
            sentAny = true;
            PacketDistributor.sendToServer(new MovementStatePayload(flags));
        }
    }

    static void reset() {
        water = wall = false;
        wallSide = -1;
        grabSide = -1;
        sentAny = false;
        spent = 0;
    }

    /** Ужас: тело не слушается. На стене ввод снимается себе и обнуляется для ванили. */
    @SubscribeEvent
    public static void onInput(MovementInputUpdateEvent event) {
        var in = event.getInput();
        inShift = in.shiftKeyDown;
        if (grabSide >= 0) in.shiftKeyDown = false;
        if (!ClientState.horror) {
            inForward = in.forwardImpulse;
            inStrafe = in.leftImpulse;
            if (wallSide >= 0 || grabSide >= 0) {
                if (grabSide >= 0) in.jumping = false; // на зацепе W/прыжок ничего не делают: рывок — отпусканием Shift
                in.forwardImpulse = 0;
                in.leftImpulse = 0;
            }
            return;
        }
        inForward = inStrafe = 0f;
        in.forwardImpulse = 0;
        in.leftImpulse = 0;
        in.up = in.down = in.left = in.right = false;
        in.jumping = false;
        in.shiftKeyDown = false;
    }

    private ClientMovement() {}
}
