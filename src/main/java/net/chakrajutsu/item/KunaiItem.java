package net.chakrajutsu.item;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.chakrajutsu.chakra.Access;
import net.chakrajutsu.chakra.ModAttachments;

/**
 * Кунай. ЛКМ — быстрый удар с уроном каменного меча. Пока ПКМ зажата — стойка: летящее спереди отбивается (KunaiParry) — сколько времени, решает сюрикендзюцу,
 * ЛКМ — бросок (KunaiThrow).
 */
public class KunaiItem extends Item implements net.minecraft.world.item.ProjectileItem {
    // ------------------------------------------------------------------ раздатчик (0.9.1.7)

    /** Раздатчик стреляет кунаем или сюрикеном по одному за сигнал: скин, обмотка, заряд и стихия едут в предмете куная. */
    @Override
    public net.minecraft.world.entity.projectile.Projectile asProjectile(Level level, net.minecraft.core.Position pos, ItemStack stack, net.minecraft.core.Direction direction) {
        return new net.chakrajutsu.entity.ThrownKunai(level, pos.x(), pos.y(), pos.z(), stack.copyWithCount(1));
    }

    /** Быстрее стрелы из раздатчика (1,1) и точнее: кунай тяжёлый и летит прямо. */
    @Override
    public net.minecraft.world.item.ProjectileItem.DispenseConfig createDispenseConfig() {
        return net.minecraft.world.item.ProjectileItem.DispenseConfig.builder().power(1.6f).uncertainty(3f).build();
    }

    /** Из FMLCommonSetupEvent.enqueueWork: всем кунаям и сюрикенам поведение раздатчика. Выбрасыватель не трогаем. */
    public static void registerDispenser() {
        for (var entry : ModItems.ITEMS.getEntries())
            if (entry.get() instanceof KunaiItem) net.minecraft.world.level.block.DispenserBlock.registerProjectileBehavior(entry.get());
    }
    /** После короткого нажатия ПКМ отбивает не дольше стольких тиков с него; вышел из стойки — столько новая не отбивает. */
    public static final int PARRY_TICKS = 8, PARRY_REST = 12;
    /** Рука столько тиков заносит кунай и идёт дугой вперёд, потом он летит (KunaiThrow); следующий бросок не раньше THROW_REST. */
    public static final int WINDUP_TICKS = 4, THROW_REST = 4;
    /** Скорость броска (блоков в тик) и разброс: быстро и почти точно в прицел. */
    public static final float THROW_SPEED = 3.2f;
    public static final float THROW_SPREAD = 0.3f;
    /** Треугольный разброс ванильного shoot: до 0.0172275·inaccuracy по каждой оси; рамка охватывает COVER от края по обеим осям. */
    private static final double TRIANGLE = 0.0172275, COVER = 0.82;

    /** Радиус разброса одиночного броска в градусах — его рисует прицел (KunaiSight) и проверяет автотест (≥95% бросков внутри). extra — прибавка к inaccuracy (поток сюрикенов). */
    /** На сколько блоков ниже прямой брошенный по dir со скоростью speed окажется, пролетев вдоль dir расстояние dist (сопротивление 0.99, тяжесть gravity). Прицел опускает рамку на это. */
    public static double dropAt(net.minecraft.world.phys.Vec3 dir, double speed, double gravity, double dist) {
        net.minecraft.world.phys.Vec3 n = dir.normalize(), v = n.scale(speed), at = net.minecraft.world.phys.Vec3.ZERO, was = at;
        for (int i = 0; i < 400 && at.dot(n) < dist; i++) { was = at; at = at.add(v); v = v.scale(0.99).add(0, -gravity, 0); }
        double a0 = was.dot(n), a1 = at.dot(n);
        if (a1 <= 1e-6) return 0;
        // Между двумя тиками — ровно на расстоянии dist вдоль взгляда (кунай пролетает за тик до 3 блоков).
        net.minecraft.world.phys.Vec3 p = a1 - a0 < 1e-9 ? at : was.lerp(at, Math.max(0, Math.min(1, (dist - a0) / (a1 - a0))));
        double along = p.dot(n);
        return along <= 1e-6 ? 0 : -(p.y - n.y * along) * dist / along;
    }

    public static double spreadDegrees(float shuriken, float extra) {
        double inacc = THROW_SPREAD * net.chakrajutsu.chakra.Access.throwSpread(shuriken) + extra;
        return Math.toDegrees(TRIANGLE * inacc) * COVER * Math.sqrt(2);
    }

    /** Старый кунай Кирико в чьём-то инвентаре — сразу кунай со скином Кирико (KirikoMigration). */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!level.isClientSide() && KirikoMigration.old(stack) && entity instanceof Player p && p.getInventory().getItem(slot) == stack)
            p.getInventory().setItem(slot, KirikoMigration.convert(stack));
    }

    public KunaiItem(Properties properties) {
        // Урон удара как у каменного меча (5), бьёт чаще: 2 удара в секунду против 1,6.
        super(properties.stacksTo(1).attributes(SwordItem.createAttributes(Tiers.STONE, 3, -2.0f)));
    }

    /** Для родственного оружия (ShurikenItem): свойства задаёт само. */
    protected KunaiItem(Properties properties, boolean own) {
        super(properties);
    }

    /** Замах, отдых между бросками и скорость полёта этого оружия. */
    public int windup() { return this instanceof ShurikenItem ? ShurikenItem.WINDUP_TICKS : WINDUP_TICKS; }
    public int throwRest() { return this instanceof ShurikenItem ? ShurikenItem.THROW_REST : THROW_REST; }
    public float throwSpeed() { return this instanceof ShurikenItem ? THROW_SPEED * ShurikenItem.SPEED : THROW_SPEED; }

    @Override
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE; // стойку и бросок рисует KunaiStance
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // Кунай есть и во второй руке — первым идёт он, а тот, что в ведущей (на бегу он в зубах), остаётся про запас.
        if (hand == InteractionHand.MAIN_HAND && player.getOffhandItem().getItem() instanceof KunaiItem) return InteractionResultHolder.pass(player.getItemInHand(hand));
        player.startUsingItem(hand);
        if (!level.isClientSide) parry(player);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    /** Встал в стойку: с этого мига отбивает. Только на сервере. */
    static void parry(Player player) {
        var st = player.getData(ModAttachments.CAST);
        st.parryFrom = player.level().getGameTime();
        st.parryUntil = st.parryFrom < st.parryRest ? st.parryFrom : st.parryFrom + Access.parryTicks(player.getData(ModAttachments.CHAKRA).shuriken());
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        // Отдых — только у отбивания: откат самого предмета не давал бы сразу бросить следующий кунай.
        if (!level.isClientSide && entity instanceof Player player && !player.getCooldowns().isOnCooldown(this)) {
            player.getData(ModAttachments.CAST).parryRest = level.getGameTime() + PARRY_REST;
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        ChakraSteel.tooltip(stack, lines);
    }
}