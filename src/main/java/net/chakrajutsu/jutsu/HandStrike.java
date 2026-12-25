package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.entity.ThrownKunai;
import net.chakrajutsu.item.KunaiItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Удар с чакрой в руке (печать концентрации чакры в руке). Следующий удар ближнего боя тратит всю чакру руки.
 * <p>
 * Точка расширения: ударные техники (Расенган, Райкири) будут формироваться через эту печать — регистрируются
 * в {@link #TECHNIQUES}. Если игрок знает хоть одну, накопленная в руке чакра идёт в неё; если ни одной —
 * базовое усиление атаки: урон и отбрасывание пропорционально чакре.
 * <p>
 * С оружием в руке печать наполняет само оружие: у него свой запас, отдельный от ладони, и тратит его удар или выстрел этим
 * оружием. Убрал его из рук — сменил слот, выбросил — чакра рассеялась и не возвращается.
 * Брошенный трезубец и стрела из лука или арбалета уносят эту чакру с собой: она добавляется к урону первого, в кого попали.
 * Кунай от неё летит быстрее, а быстрый и ранит сильнее (ThrownKunai.hasten).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class HandStrike {
    /** Ударная техника, которую формирует чакра руки. */
    public interface Technique {
        /** Игрок её знает (выучил по свитку) и она сейчас подходит. */
        boolean available(ServerPlayer player);

        /** Нужный контроль (ранг): Расенган — RASENGAN_CONTROL, Райкири — RAIKIRI_CONTROL. Ниже — срывается с шансом Access.slip. */
        default net.chakrajutsu.chakra.Rank minControl() {
            return net.chakrajutsu.chakra.Rank.ACADEMY;
        }

        /** Удар: вся чакра руки уходит в технику. */
        void strike(ServerPlayer player, LivingEntity target, float chakra, LivingIncomingDamageEvent event);
    }

    /** Метка контроля, с которой будущие ударные техники уже не срываются; ниже их можно пробовать (Access.slip). */
    public static final net.chakrajutsu.chakra.Rank RASENGAN_CONTROL = net.chakrajutsu.chakra.Rank.CHUNIN,
            RAIKIRI_CONTROL = net.chakrajutsu.chakra.Rank.JONIN;

    /** Ударные техники (пока пусто: Расенган и Райкири добавятся сюда). */
    public static final List<Technique> TECHNIQUES = new ArrayList<>();

    /** Меньше этого в руке — удар обычный. Урон за единицу чакры, отбрасывание: база + за единицу. */
    /**
     * Покров брошенного куная (0.9.0.9): яркость от заряда до броска. Раньше бралась из CHARGE уже после того, как кунай перевёл заряд в скорость
     * (там 0), — покров выходил почти нулевым и с плавным угасанием 0.9.0.8 не был виден вовсе. Заряд есть — покров не тоньше GLOW_LEAST.
     */
    public static int glowFor(int nature, float charge) {
        return charge <= 0f ? 0 : net.chakrajutsu.chakra.KunaiGlowPack.pack(nature, Math.max(GLOW_LEAST, Math.min(1f, charge / 6f)), 0f);
    }
    public static final float GLOW_LEAST = 0.3f;

    public static final float MIN = 1f, DAMAGE_PER_CHAKRA = 0.2f, KNOCKBACK_BASE = 0.3f, KNOCKBACK_PER_CHAKRA = 1f / 40f;

    /** Оружие, которое заряжается само: мечи, топоры, булава, кунай, трезубец, лук, арбалет. */
    public static boolean isWeapon(ItemStack stack) {
        Item item = stack.getItem();
        return item instanceof SwordItem || item instanceof AxeItem || item instanceof MaceItem || item instanceof KunaiItem || item instanceof TridentItem
                || item instanceof ProjectileWeaponItem;
    }

    /** Оружие, в которое сейчас пойдёт чакра: в ведущей руке, а она пуста или кунаи в обеих — во второй. Пусто — чакра идёт в ладонь. */
    public static ItemStack weapon(Player p) {
        boolean both = p.getMainHandItem().getItem() instanceof KunaiItem && p.getOffhandItem().getItem() instanceof KunaiItem;
        ItemStack held = both || p.getMainHandItem().isEmpty() ? p.getOffhandItem() : p.getMainHandItem();
        return isWeapon(held) ? held : ItemStack.EMPTY;
    }

    /** Заряженного оружия больше нет в руках: чакра рассеивается в воздух. */
    static void checkWeapon(ServerPlayer p, CastState st) {
        if (st.weaponStack.isEmpty() && st.weapon <= 0f) return;
        // Железо и ванильное оружие чакру не держат (0.9.1.4): заряд, оставшийся со старой версии, просто пропадает.
        if (!st.weaponStack.isEmpty() && !net.chakrajutsu.item.ChakraSteel.takes(st.weaponStack)) st.weapon = 0f;
        if (!st.weaponStack.isEmpty() && (st.weaponStack == p.getMainHandItem() || st.weaponStack == p.getOffhandItem())) return;
        if (st.weapon >= MIN) {
            net.chakrajutsu.effect.ModParticles.scatter(p.serverLevel(), p.getX(), p.getY() + 0.9, p.getZ(), 6 + (int) st.weapon / 3, 0.2);
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.2f, 1.8f);
        }
        st.weapon = 0f;
        st.weaponStack = ItemStack.EMPTY;
    }

    /** Чакра, с которой ударит ведущая рука: оружия, если она держит его, иначе ладони. Уходит вся; мало — 0. */
    static float take(ServerPlayer p, CastState st) {
        boolean armed = isWeapon(p.getMainHandItem());
        float chakra = !armed ? st.hand : st.weaponStack == p.getMainHandItem() ? st.weapon : 0f;
        if (chakra < MIN) return 0f;
        if (armed) st.weapon = 0f;
        else st.hand = 0f;
        return chakra;
    }

    @SubscribeEvent
    public static void onHit(LivingIncomingDamageEvent event) {
        DamageSource src = event.getSource();
        if (!(src.getDirectEntity() instanceof ServerPlayer p) || src.getEntity() != p) return;
        if (!src.is(DamageTypes.PLAYER_ATTACK) || src.is(DamageTypeTags.IS_PROJECTILE)) return;
        CastState st = p.getData(ModAttachments.CAST);
        boolean shroud = st.handShroud;
        float chakra = take(p, st);
        if (chakra <= 0f) return;
        LivingEntity target = event.getEntity();
        for (Technique t : TECHNIQUES) {
            if (!isWeapon(p.getMainHandItem()) && t.available(p)) {
                t.strike(p, target, chakra, event);
                return;
            }
        }
        // Базовое усиление атаки.
        float k = net.chakrajutsu.chakra.Limbs.controlPower(p.getData(ModAttachments.CHAKRA).controlNow());
        float bonus = chakra * DAMAGE_PER_CHAKRA * k * net.chakrajutsu.ModGameRules.damage(p.level());
        // Покров на голой руке: удар им сильнее с мастерством контроля (до shroudHitMost у Бога). Без покрова — как раньше.
        if (shroud && !isWeapon(p.getMainHandItem()))
            bonus *= net.chakrajutsu.chakra.Access.shroudHit(p.getData(ModAttachments.CHAKRA).control(), net.chakrajutsu.chakra.ServerConfig.shroudHitMost());
        event.setAmount(event.getAmount() + bonus);
        // Стихия: заряженного оружия — его (ПКМ на Обезьяне), иначе — точки руки (BodyNature).
        net.chakrajutsu.chakra.Nature hn = isWeapon(p.getMainHandItem()) && st.weaponNature != net.chakrajutsu.chakra.Nature.NONE ? st.weaponNature : StanceEffects.handNature(p);
        StanceEffects.hit(hn, p, target, event, bonus);
        ElementPierce.melee(target, hn);
        double dx = p.getX() - target.getX(), dz = p.getZ() - target.getZ();
        target.knockback((KNOCKBACK_BASE + chakra * KNOCKBACK_PER_CHAKRA) * k, dx, dz);
        ServerLevel level = p.serverLevel();
        double y = target.getY() + target.getBbHeight() * 0.6;
        net.chakrajutsu.effect.Fx.send(level, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), target.getX(), y, target.getZ(), 8 + (int) (chakra / 3), 0.25, 0.25, 0.25, 0.08);
        net.chakrajutsu.effect.Fx.send(level, ParticleTypes.CRIT, target.getX(), y, target.getZ(), 6, 0.2, 0.2, 0.2, 0.3);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0f, 0.8f);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.5f, 1.4f);
    }

    /** Сколько урона несёт снаряд сверх обычного — хранится на нём самом. */
    private static final String CHARGE = "chakrajutsu_charge";
    /** Стихия, с которой пущен заряженный снаряд. */
    private static final String NATURE = "chakrajutsu_nature";

    /** Стихия заряженного снаряда (NONE — без чакры). */
    static net.chakrajutsu.chakra.Nature shotNature(AbstractArrow shot) {
        return shot.getPersistentData().contains(NATURE) ? net.chakrajutsu.chakra.Nature.byId(shot.getPersistentData().getInt(NATURE)) : net.chakrajutsu.chakra.Nature.NONE;
    }

    /** Этим ли оружием пущен снаряд. */
    private static boolean from(ItemStack weapon, AbstractArrow shot) {
        // Ванильный лук, арбалет и трезубец чакру больше не несут (хозяин 25.12) — только кунай и сюрикен из чакростали.
        return shot instanceof ThrownKunai && net.chakrajutsu.item.ChakraSteel.takes(weapon);
    }

    /** Бросил или выстрелил: вся чакра оружия уходит в снаряд. Залп арбалета — в первую стрелу. */
    @SubscribeEvent
    public static void onShot(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow shot) || !(shot.getOwner() instanceof ServerPlayer p)
                || !(event.getLevel() instanceof ServerLevel level)) return;
        CastState st = p.getData(ModAttachments.CAST);
        if (st.weapon < MIN || shot.tickCount > 0 || !from(st.weaponStack, shot)) return;
        float k = net.chakrajutsu.chakra.Limbs.controlPower(p.getData(ModAttachments.CHAKRA).controlNow());
        float more = st.weapon * DAMAGE_PER_CHAKRA * k * net.chakrajutsu.ModGameRules.damage(level);
        float glowCharge = more; // яркость покрова — от заряда до того, как кунай забрал его в скорость
        if (shot instanceof ThrownKunai kunai) {
            kunai.hasten(more);
            more = 0f;
        }
        shot.getPersistentData().putFloat(CHARGE, more);
        // Стихия — та, с которой оружие заряжали (ПКМ на Обезьяне); со старыми клавишами — выбранная сейчас.
        net.chakrajutsu.chakra.Nature nature = st.weaponNature != net.chakrajutsu.chakra.Nature.NONE || !net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys()
                ? st.weaponNature : StanceEffects.nature(p);
        shot.getPersistentData().putInt(NATURE, nature.ordinal());
        if (shot instanceof net.chakrajutsu.entity.ThrownKunai thrownKunai) // свечение в полёте — на модели летящего куная
            thrownKunai.setGlow(glowFor(nature.ordinal(), glowCharge));
        if (nature == net.chakrajutsu.chakra.Nature.WIND) shot.setDeltaMovement(shot.getDeltaMovement().scale(1f + StanceEffects.WIND_THROW));
        if (shot instanceof ThrownKunai fast) fast.syncLaunch(); // ветер разогнал — клиенту полную скорость
        st.weaponNature = net.chakrajutsu.chakra.Nature.NONE;
        WindBlade.drop(p, st); // бросок: клинок рассеивается, кунай летит с обычным ветром
        st.weapon = 0f;
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.4f, 1.7f);
    }

    /** Заряженный снаряд светится в полёте. */
    @SubscribeEvent
    public static void onFly(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractArrow shot) || !(shot.level() instanceof ServerLevel level)
                || !shot.getPersistentData().contains(CHARGE) || shot.getDeltaMovement().lengthSqr() < 0.01) return;
        net.chakrajutsu.chakra.Nature n = net.chakrajutsu.chakra.Nature.byId(shot.getPersistentData().getInt(NATURE));
        if (shot instanceof net.chakrajutsu.entity.ThrownKunai) NatureAura.sparks(level, n, shot.position()); // кунай светится сам
        else NatureAura.flight(level, n, shot.position(), shot.getDeltaMovement(), Math.min(1f, shot.getPersistentData().getFloat(CHARGE) / 6f));
    }

    @SubscribeEvent
    public static void onShotHit(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getDirectEntity() instanceof AbstractArrow shot) || !(shot.level() instanceof ServerLevel level)
                || !shot.getPersistentData().contains(CHARGE)) return;
        float bonus = shot.getPersistentData().getFloat(CHARGE);
        event.setAmount(event.getAmount() + bonus);
        shot.getPersistentData().remove(CHARGE);
        LivingEntity target = event.getEntity();
        if (shot.getOwner() instanceof LivingEntity owner && shot.getPersistentData().contains(NATURE)) {
            StanceEffects.hit(net.chakrajutsu.chakra.Nature.byId(shot.getPersistentData().getInt(NATURE)), owner, target, event, Math.max(bonus, 2f));
            shot.getPersistentData().remove(NATURE);
        }
        net.chakrajutsu.effect.Fx.send(level, net.chakrajutsu.effect.ModParticles.CHAKRA.get(), target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(), 14, 0.25, 0.25, 0.25, 0.08);
        level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.BREEZE_WIND_CHARGE_BURST.value(), SoundSource.PLAYERS, 0.5f, 1.4f);
    }

    private HandStrike() {}
}
