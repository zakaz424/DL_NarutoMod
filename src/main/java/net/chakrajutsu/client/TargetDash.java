package net.chakrajutsu.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.Limbs;
import net.chakrajutsu.jutsu.Targeting;
import net.chakrajutsu.network.StrikePayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Полёт к противнику, на которого смотрит прицел:
 * <ul>
 *   <li>рывок — встаёт прямо перед ним или, с зажатой S, у него за спиной и поворачивается к нему лицом;</li>
 *   <li>удар с налёта (ЛКМ в темпе) — долетает на своей скорости, бьёт тем, что в руке, и отскакивает от него, как от
 *       стены: темп не прерывается (Rhythm.struck). Урон считает сервер (SpeedStrike);</li>
 *   <li>рывок с ударом (ЛКМ по подсвеченному, темп не нужен) — летит на чакре из ног, бьёт и остаётся рядом.</li>
 * </ul>
 * Удары и место за спиной видны только глазам с чакрой (eyes): без неё врага не подсвечивает и броска нет. Встать перед врагом можно и так.
 * Цель движется — полёт подправляется каждый тик.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
final class TargetDash {
    /**
     * Удар с налёта: с какого расстояния бьёт (блоки) и на сколько тиков раньше можно нажать — на скорости в два-три
     * блока за тик ровно за четыре блока от врага не успеть.
     */
    static final double STRIKE_RANGE = 4, STRIKE_EARLY = 4;
    /** Без темпа удар с налёта доступен с такой скорости (блоков в тик); медленнее MIN_SPEED к врагу не летит. */
    static final double STRIKE_SPEED = 2.0;
    private static final double MIN_SPEED = 1.6, MAX_SPEED = 4.2;
    /** Удар достаёт с такого расстояния от бока врага. */
    private static final double CONTACT = 0.9;

    /** Дольше этого (тиков) не гонится. */
    private static final int TIMEOUT = 20;
    /** Уже стоит там, куда рывок поставил бы (блоки), — рывок обычный. */
    private static final double THERE = 0.8;
    /** За сколько миллисекунд камера поворачивается к противнику. */
    private static final float TURN_MS = 170f;
    /** Над препятствием по пути поднимается на столько. */
    private static final double OVER = 1.2;

    private static LivingEntity target;
    /** Летит бить; после удара отскакивает, как от стены (удар в темпе), или остаётся рядом (рывок на чакре). */
    private static boolean strike, bounce;
    /** Удар насквозь с Кабаном: после удара пролетает сквозь цель (Pierce). */
    private static boolean pierce;
    private static Vec3 offset = Vec3.ZERO, via;
    private static double speed, left;
    private static int ticks;
    /** Рывок довёл до противника: зажатый прыжок не уводит в следующий рывок, пока его не отпустят. */
    private static boolean latch;

    static boolean active() {
        return target != null;
    }

    static boolean striking() {
        return target != null && strike;
    }

    /** Летит на цель с ударом Кабана насквозь (ChakraFlash). */
    static boolean piercing() {
        return striking() && pierce;
    }

    static boolean latched() {
        return latch;
    }

    /**
     * S выбирала место за спиной: столько тиков она, всё ещё зажатая, не уводит персонажа спиной вперёд от противника.
     * Отпустил раньше — следующее нажатие сразу ведёт назад.
     */
    private static final int BACK_LATCH = 10;
    private static int backLatch;

    static boolean backLatched() {
        return backLatch > 0;
    }

    static void latchBack() {
        backLatch = BACK_LATCH;
    }

    /** Каждый тик ввода, что бы ни было зажато: отпускание клавиши нельзя пропустить, иначе она останется заглушённой. */
    static void releaseLatches() {
        var keys = Minecraft.getInstance().options;
        if (!keys.keyJump.isDown()) latch = false;
        if (backLatch > 0) backLatch = keys.keyDown.isDown() ? backLatch - 1 : 0;
    }

    static void stop() {
        target = null;
        via = null;
    }

    // ------------------------------------------------------------------ рывок

    /** Под прицелом враг, а Птицы на рывок не хватает: красное мигание значка Птицы на схеме (как у Тигра), не чаще раза в REFUSE_GAP мс. */
    private static long refusedAt;
    private static final long REFUSE_GAP = 600;

    private static void refused(LivingEntity e) {
        var o = Minecraft.getInstance().options;
        if (!o.keySprint.isDown() && !ClientEvents.charging()) return; // мигает, только когда правда пытается рвануть
        long now = Util.getMillis();
        if (now - refusedAt < REFUSE_GAP) return;
        refusedAt = now;
        ChakraHud.refuse(net.chakrajutsu.jutsu.HandSeal.BIRD);
    }

    /** Чакры в глазах хватит на бросок с ударом или за спину. Списывает её сервер. */
    static boolean eyes() {
        return ClientState.eyes >= net.chakrajutsu.jutsu.Mobility.EYES_ATTACK;
    }

    /** Кого только что бросил захватом: знает, куда кинул, — до этого момента (мс) его видно и бьёт с налёта без чакры в глазах и сквозь туман. */
    private static int knownId = -1;
    private static long knownUntil;

    static void know(int id, long ms) {
        knownId = id;
        knownUntil = Util.getMillis() + ms;
    }

    static boolean knows(net.minecraft.world.entity.Entity e) {
        return e != null && e.getId() == knownId && Util.getMillis() < knownUntil;
    }

    private record Plan(LivingEntity target, Vec3 spot, Vec3 via, double length, boolean behind) {}

    private static Plan plan;

    /** Есть ли противник под прицелом и свободный путь к месту рядом с ним не длиннее range. */
    /** Последний find упёрся в пустую Птицу: под прицелом враг, но рвануть к нему нельзя. */
    private static boolean noBird;

    static boolean refusedByBird() {
        return noBird;
    }

    /** Проба для подсказок у прицела: то же, что find, но без мигания «нет чакры в Птице» и без следа в плане. 1 — найдёт, -1 — откажет из-за Птицы, 0 — нет цели. */
    private static boolean dry;

    static int probe(LocalPlayer p, double range, boolean behind) {
        Plan keepPlan = plan;
        boolean keepNoBird = noBird;
        dry = true;
        try {
            return find(p, range, behind) ? 1 : noBird ? -1 : 0;
        } finally {
            dry = false;
            plan = keepPlan;
            noBird = keepNoBird;
        }
    }

    static boolean find(LocalPlayer p, double range, boolean behind) {
        plan = null;
        noBird = false;
        if (!StanceMove.tiger()) return false; // рывки к врагу и за спину — от Тигра
        // Глядя вниз, луч длиннее: спуск рывку почти даром (Reach.cost).
        LivingEntity e = Targeting.aimed(p, range * (1 + Math.max(0, -p.getLookAngle().y)) + Targeting.GAP);
        if (e == null && SealWheel.active()) {
            // Руки складывают печати: мышь водит колесо, прицел не навести — годится тот, кто ближе всего к взгляду.
            e = Targeting.towards(p, range + Targeting.GAP);
        }
        boolean known = knows(e);
        // Рывок к врагу и за спину — только с чакрой в Птице на его цену (хозяин 25.12: «если чакры в птице нету, то сделать рывок должно быть нельзя»).
        // Исключение — только что брошенный захватом: знает, куда кинул (как и раньше).
        if (e != null && !eyes() && !known) {
            noBird = true;
            if (!dry) refused(e);
            return false;
        }
        if (e != null && !known && MistClient.hidden(p, e)) e = null;
        Vec3 spot = e == null ? null : Targeting.spot(p, e, behind);
        if (spot == null || behind && !known && MistClient.hinders(p, e)) return false;
        Vec3 from = p.position();
        double direct = spot.distanceTo(from);
        if (direct < THERE || net.chakrajutsu.chakra.Reach.cost(from, spot) > range + 2 * Targeting.gap(e)) return false;
        Vec3 over = null;
        if (!clear(p, from, spot)) {
            // Прямо мешает блок: над ним, если там свободно.
            over = over(p, from, spot);
            if (over == null) return false;
        }
        plan = new Plan(e, spot, over, over == null ? direct : over.distanceTo(from) + over.distanceTo(spot), behind);
        return true;
    }

    /** Куда встанет рывок к противнику, только что найденному find (ступни). */
    static Vec3 goal() {
        return plan == null ? null : plan.spot;
    }

    /** Пока складывает печати: к кому сейчас унесёт Ctrl+прыжок — его контур светится (EnemyGlow). */
    private static LivingEntity sealTarget;

    static LivingEntity sealTarget() {
        return SealWheel.active() ? sealTarget : null;
    }

    /** found — рывок за печатями доступен и find только что нашёл противника. */
    static void sealTarget(LocalPlayer p, boolean found) {
        sealTarget = found && !plan.target.isInvisibleTo(p) ? plan.target : null;
    }

    /** С какой стороны от противника появится, если сейчас рвануть: стрелка у него (DashArrow), видит её только сам игрок. */
    static void mark(LocalPlayer p) {
        if (!plan.target.isInvisibleTo(p)) DashArrow.show(plan.target, plan.spot.subtract(plan.target.position()), plan.behind);
    }

    /** Полетел к найденному противнику. Возвращает длину пути. */
    static double start(LocalPlayer p, double dashSpeed) {
        target = plan.target;
        offset = plan.spot.subtract(target.position());
        via = plan.via;
        strike = false;
        speed = Math.min(MAX_SPEED * ClientMovement.swift(), dashSpeed);
        ticks = 0;
        left = Double.MAX_VALUE;
        turnTo(p, Targeting.face(plan.spot.add(0, p.getEyeHeight(Pose.STANDING), 0), target));
        MoveAnim.play(MoveAnim.DASH);
        if (!knows(target)) PacketDistributor.sendToServer(new net.chakrajutsu.network.MoveBoostPayload(
                plan.behind ? net.chakrajutsu.network.MoveBoostPayload.BEHIND : net.chakrajutsu.network.MoveBoostPayload.TARGET, 0f));
        step(p);
        return plan.length;
    }

    /** Точка над препятствием, через которую путь свободен: над серединой, ближе к началу или к концу. null — не облететь. */
    private static Vec3 over(LocalPlayer p, Vec3 from, Vec3 to) {
        for (double up : new double[]{OVER, OVER + 1}) {
            for (double t : new double[]{0.5, 0.3, 0.7}) {
                Vec3 at = from.lerp(to, t), via = new Vec3(at.x, Math.max(from.y, to.y) + up, at.z);
                if (clear(p, from, via) && clear(p, via, to)) return via;
            }
        }
        return null;
    }

    private static boolean clear(LocalPlayer p, Vec3 from, Vec3 to) {
        Vec3 way = to.subtract(from);
        int n = Math.max(1, (int) Math.ceil(way.length() / 0.4));
        AABB body = p.getDimensions(Pose.STANDING).makeBoundingBox(from).deflate(0.05);
        for (int i = 1; i <= n; i++) if (!p.level().noCollision(p, body.move(way.scale((double) i / n)))) return false;
        return true;
    }

    // ------------------------------------------------------------------ удар с налёта

    /** До выбранной цели ЛКМ довезёт чакра ног; путь в обход препятствия (null — прямо) и его длина. */
    private static boolean paid;
    private static Vec3 preyVia;
    private static double preyLength;
    /** Скорость до броска: он бывает быстрее (MIN_SPEED), но темпа не прибавляет. way — куда летел. */
    private static double brought;
    private static Vec3 way = Vec3.ZERO;

    /** Кого сейчас ударит ЛКМ: в темпе или на большой скорости — вблизи без чакры, иначе — на чакре ног. null — некого. */
    static LivingEntity prey(LocalPlayer p) {
        if (eyes() || boar()) return reachable(p);
        LivingEntity e = knownId < 0 ? null : inReach(p, false);
        return knows(e) ? e : null;
    }

    /**
     * Кого видно, но ЛКМ по нему не ударит, — ему тусклый контур: в глазах мало чакры на удар (тогда и подсказка у прицела)
     * или он в чужом тумане, где бьёт с налёта только хозяин тумана.
     */
    static LivingEntity unseen(LocalPlayer p) {
        if (!eyes()) {
            LivingEntity e = ClientConfig.eyesHint() ? reachable(p, KunaiStance.guards(p)) : null;
            return knows(e) ? null : e;
        }
        if (Rhythm.prey() != null) return null;
        LivingEntity e = inReach(p, false);
        return e != null && MistClient.hinders(p, e) ? e : null;
    }

    /** В стойке с кунаем (ПКМ или зарядка): кого достанет рывок вслед за броском. Сама стойка рывок не запрещает. */
    static LivingEntity preyInStance(LocalPlayer p) {
        return eyes() || boar() ? reachable(p, true) : null;
    }

    /** Кабан заряжен (с Тигром): ЛКМ по цели — удар насквозь, без чакры в глазах (хозяин 23.12, 0.9.0.8). */
    static boolean boar() {
        return !ClientState.legacyKeys && StanceMove.tiger() && StanceMove.charged(net.chakrajutsu.jutsu.HandSeal.BOAR); // Тигр обязателен (хозяин 23.12)
    }

    private static LivingEntity reachable(LocalPlayer p) {
        return reachable(p, false);
    }

    private static LivingEntity reachable(LocalPlayer p, boolean stance) {
        LivingEntity e = inReach(p, stance);
        return e != null && !knows(e) && MistClient.hinders(p, e) ? null : e;
    }

    /** До кого достаёт бросок; скрытого туманом (MistClient.hidden) не выбирает. */
    private static LivingEntity inReach(LocalPlayer p, boolean stance) {
        paid = false;
        boolean free = stance ? Minecraft.getInstance().screen == null && !ClientState.faint && !SealWheel.active() : Rhythm.handsFree() && !p.isUsingItem();
        if (!free || !stance && Rhythm.focusing() || active() || ClientMovement.held() || p.isInWater() && !ClientMovement.onWater()
                || p.isFallFlying() || p.isPassenger()) return null;
        LivingEntity e = Rhythm.tempo() || p.getDeltaMovement().length() >= STRIKE_SPEED * (ClientMovement.onChakra() ? ClientMovement.threshold() : 1) ? near(p) : null;
        if (e == null) e = far(p);
        return e != null && !knows(e) && MistClient.hidden(p, e) ? null : e;
    }

    /** На чакре: противник под прицелом дальше вытянутой руки, но в дальности рывка, и путь к нему свободен. */
    private static LivingEntity far(LocalPlayer p) {
        float legs = ClientMovement.part();
        if (legs < Limbs.BOOST_MIN) return null;
        // Прицел на блоке под рукой — игрок копает, а не бьёт.
        var hit = Minecraft.getInstance().hitResult;
        if (!Rhythm.tempo() && hit != null && hit.getType() == HitResult.Type.BLOCK) return null;
        double reach = ClientMovement.dashReach(p, legs);
        if (boar()) reach = net.chakrajutsu.chakra.Pierce.reach(reach, AimJump.sight()); // насквозь: без Птицы короче, с ней — дальше
        LivingEntity e = Targeting.aimed(p, reach * (1 + Math.max(0, -p.getLookAngle().y)) + Targeting.GAP);
        if (e == null || e.getBoundingBox().distanceToSqr(p.getEyePosition()) <= p.entityInteractionRange() * p.entityInteractionRange()) return null;
        Vec3 from = p.position(), to = contact(p, e), lift = new Vec3(0, 0.1, 0);
        double length = to.distanceTo(from);
        if (net.chakrajutsu.chakra.Reach.cost(from, to) > reach) return null;
        preyVia = null;
        if (!clear(p, from.add(lift), to.add(lift))) {
            preyVia = over(p, from.add(lift), to.add(lift));
            if (preyVia == null) return null;
            length = preyVia.distanceTo(from) + preyVia.distanceTo(to);
        }
        preyLength = length;
        paid = true;
        return e;
    }

    private static LivingEntity near(LocalPlayer p) {
        LivingEntity e = Targeting.aimed(p, STRIKE_RANGE + STRIKE_EARLY * p.getDeltaMovement().length());

        return e != null && clear(p, p.position().add(0, 0.1, 0), contact(p, e).add(0, 0.1, 0)) ? e : null;
    }

    /** ЛКМ: бросок к противнику, только что найденному в prey, — на своей скорости или рывком на чакре ног. */
    /** Тайдзюцу: долетает так же, но без удара — первый удар идёт меткой, которую можно отбить. */
    private static boolean quiet;

    static void duelDash(LocalPlayer p, LivingEntity e) {
        strike(p, e);
        quiet = true;
        pierce = false;
    }

    /** Догон подброшенного летит не медленнее этого (блоков в тик), какой бы ни была «Скорость»: иначе новичок не успеет. */
    private static final double CHASE_SPEED = 1.0;

    /** Тайдзюцу: рывок вверх за подброшенным. Наводиться не нужно — летит к нему сам, чакра ног уходит как обычно. */
    static void chase(LocalPlayer p, LivingEntity e) {
        quiet = true;
        pierce = false;
        bounce = false;
        speed = Math.max(CHASE_SPEED, Math.min(MAX_SPEED * ClientMovement.swift(), ClientMovement.strikeDash(p, p.distanceTo(e))));
        brought = speed;
        target = e;
        strike = true;
        via = null;
        ticks = 0;
        left = Double.MAX_VALUE;
        AimJump.stop();
        MoveAnim.play(MoveAnim.DASH);
        step(p);
    }

    static void strike(LocalPlayer p, LivingEntity e) {
        quiet = false;
        pierce = boar();
        if (pierce) net.neoforged.neoforge.network.PacketDistributor.sendToServer(new net.chakrajutsu.network.MoveBoostPayload(net.chakrajutsu.network.MoveBoostPayload.BOAR_RUSH,
                (float) Math.min(30, Math.ceil(p.distanceTo(e) / Math.max(0.3, Math.max(p.getDeltaMovement().length(), Rhythm.speed()))) + 4)));
        bounce = Rhythm.tempo() || !paid;
        double own = Math.max(p.getDeltaMovement().length(), Rhythm.speed());
        if (paid) own = Math.max(own, ClientMovement.strikeDash(p, preyLength));
        target = e;
        strike = true;
        via = paid ? preyVia : null;
        double swift = ClientMovement.swift();
        speed = Mth.clamp(own, MIN_SPEED * swift, MAX_SPEED * swift);
        brought = Math.min(own, MAX_SPEED * swift);
        ticks = 0;
        left = Double.MAX_VALUE;
        AimJump.stop();
        MoveAnim.play(MoveAnim.STRIKE);
        p.playSound(SoundEvents.BREEZE_INHALE, 0.3f, 1.8f);
        step(p);
    }

    /** Где остановится у противника: вплотную со своей стороны, на высоте, с которой достанет. */
    private static Vec3 contact(LocalPlayer p, LivingEntity e) {
        Vec3 away = new Vec3(p.getX() - e.getX(), 0, p.getZ() - e.getZ());
        away = away.lengthSqr() < 1.0E-3 ? p.getLookAngle().multiply(-1, 0, -1).normalize() : away.normalize();
        double y = Mth.clamp(p.getY(), e.getY(), e.getY() + e.getBbHeight() * 0.7);
        return new Vec3(e.getX(), y, e.getZ()).add(away.scale(e.getBbWidth() / 2 + CONTACT));
    }

    // ------------------------------------------------------------------ полёт

    /** После движения тика: долетел — встал или ударил, иначе скорость на следующий тик. */
    static void tick(LocalPlayer p) {
        if (target == null) return;
        ticks++;
        p.resetFallDistance();
        if (!target.isAlive() || target.isRemoved() || ticks > TIMEOUT || ClientState.horror) {
            abort(p);
            return;
        }
        step(p);
    }

    private static void step(LocalPlayer p) {
        Vec3 goal = strike ? contact(p, target) : target.position().add(offset), to = (via == null ? goal : via).subtract(p.position());
        double dist = to.length();
        if (via != null && dist < speed * 0.6) {
            via = null;
            to = goal.subtract(p.position());
            dist = to.length();
        }
        if (dist < 0.15 || strike && ticks > 0 && dist < 0.6) {
            arrive(p);
            return;
        }
        if (ticks > 1 && dist > left - 0.05 && (p.horizontalCollision || p.verticalCollision)) {
            if (dist < 1.2) arrive(p); // упёрся в самого противника или в выступ рядом
            else abort(p);
            return;
        }
        left = dist;
        way = to.scale(1 / dist);
        p.setDeltaMovement(to.scale(Math.min(speed, dist) / dist));
    }

    private static void arrive(LocalPlayer p) {
        LivingEntity e = target;
        stop();
        latch = Minecraft.getInstance().options.keyJump.isDown();
        if (strike && !quiet) {
            boolean through = pierce;
            pierce = false;
            if (through) PacketDistributor.sendToServer(new net.chakrajutsu.network.MoveBoostPayload(net.chakrajutsu.network.MoveBoostPayload.BOAR_PIERCE, 0f));
            PacketDistributor.sendToServer(new StrikePayload(e.getId(), (float) speed));
            p.swing(InteractionHand.MAIN_HAND);
            p.resetAttackStrengthTicker();
            p.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 0.8f, 0.8f);
            MoveAnim.play(MoveAnim.HIT);
            Vec3 out = new Vec3(p.getX() - e.getX(), 0, p.getZ() - e.getZ());
            out = out.lengthSqr() < 1.0E-3 ? p.getLookAngle().multiply(-1, 0, -1).normalize() : out.normalize();
            if (through) { // насквозь: выходит за целью и летит дальше с той же скоростью; блок за ней — встаёт перед ней
                Vec3 exit = net.chakrajutsu.chakra.Pierce.exit(p.level(), p, p.position(), e.position(), e.getBbWidth(), way);
                if (exit != null) {
                    p.setPos(exit);
                    p.setDeltaMovement(way.scale(Math.max(brought, speed)));
                    p.playSound(SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), 0.5f, 1.4f);
                    return;
                }
            }
            if (!bounce || !Rhythm.struck(p, e, out, way.scale(brought))) stand(p, e); // темпа нет или он иссяк
            return;
        }
        stand(p, e);
        p.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.7f);
    }

    /** Встал рядом, лицом к противнику. */
    private static void stand(LocalPlayer p, LivingEntity e) {
        if (Minecraft.getInstance().options.keyDown.isDown()) latchBack();
        else backLatch = 0;
        p.setDeltaMovement(0, p.onGround() ? -0.08 : 0, 0);
        turnTo(p, Targeting.face(p.getEyePosition(), e));
    }

    /** Цель пропала или путь закрыт: дальше летит сам. */
    private static void abort(LocalPlayer p) {
        stop();
        Vec3 v = p.getDeltaMovement();
        double h = Math.max(1.0E-4, v.horizontalDistance()), k = Math.min(0.75, h) / h;
        p.setDeltaMovement(v.x * k, Mth.clamp(v.y, -1.2, 0.3), v.z * k);
    }

    // ------------------------------------------------------------------ поворот камеры

    private static float turnYaw, turnPitch, turned = 1f;
    private static long turnAt;

    /** Плавно, по кадрам: мышь в это время тоже работает. */
    private static void turnTo(LocalPlayer p, float[] angles) {
        turnYaw = Mth.wrapDegrees(angles[0] - p.getYRot());
        turnPitch = angles[1] - p.getXRot();
        turned = 0f;
        turnAt = Util.getMillis();
    }

    @SubscribeEvent
    public static void onFrame(RenderFrameEvent.Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (turned >= 1f || p == null) return;
        float t = Mth.clamp((Util.getMillis() - turnAt) / TURN_MS, 0f, 1f), k = t * t * (3f - 2f * t), d = k - turned;
        turned = t >= 1f ? 1f : k;
        p.setYRot(p.getYRot() + turnYaw * d);
        p.setXRot(Mth.clamp(p.getXRot() + turnPitch * d, -90f, 90f));
    }

    static void reset() {
        stop();
        latch = false;
        knownId = -1;
        backLatch = 0;
        sealTarget = null;
        turned = 1f;
    }

    private TargetDash() {}
}
