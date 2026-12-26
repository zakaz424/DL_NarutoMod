package net.chakrajutsu.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.chakra.YinYang;
import net.chakrajutsu.jutsu.StanceServer;

/**
 * Листик чакры (0.9.1.7, автор 26.12): держишь ПКМ ~2 с — вливаешь в него чакру. С контролем ниже порога (ServerConfig.chakraPaperRank, Чунин)
 * лист только дрожит и остаётся целым. С порога — отзывается стихией персонажа (огонь — горит, ветер — режется, молния — мнётся, земля — крошится,
 * вода — намокает): вид листа меняется на пару секунд, свой звук и своё движение в руке (ClientSetup), без ванильных частиц; стихия открывается
 * в колесе Alt, лист тратится. Стихия до того скрыта даже от клиента (Nature.forClient).
 */
public class ChakraPaperItem extends Item {
    public static final int USE_TICKS = 40, SHOW_TICKS = 40, GONE = 8;
    /** Сколько чакры уходит в лист. */
    public static final float COST = 4f;

    public ChakraPaperItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (stack.has(KunaiLook.PAPER_UNTIL.get())) return InteractionResultHolder.pass(stack); // ещё показывает отклик
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return USE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof ServerPlayer p)) return stack;
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        chakra.drainChakra(COST, YinYang.HAND); // немного чакры в любом случае
        if (Rank.forControl(chakra.control()).ordinal() < ServerConfig.chakraPaperRank().ordinal()) {
            p.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.tremble"), true);
            p.getCooldowns().addCooldown(this, 20);
            return stack;
        }
        int was = p.getData(ModAttachments.NATURE);
        int packed = Nature.ensureAffinity(was, p.getRandom().nextInt(1000));
        Nature n = Nature.affinity(packed);
        boolean known = Nature.isOpen(Nature.open(packed), n);
        packed = Nature.setOpen(packed, n, true);
        if (packed != was) p.setData(ModAttachments.NATURE, packed);
        StanceServer.syncNature(p);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), sound(n), SoundSource.PLAYERS, 0.7f, 1.1f);
        p.displayClientMessage(Component.translatable(known ? "item.chakrajutsu.chakra_paper.again" : "item.chakrajutsu.chakra_paper.shown", n.displayName()), true);
        // Лист тратится, но пару секунд в руке ещё виден его отклик: последний — сам, иначе — оставшиеся листы.
        boolean spent = !p.getAbilities().instabuild;
        if (spent) stack.shrink(1);
        ItemStack show = stack.isEmpty() ? new ItemStack(this) : stack;
        show.set(KunaiLook.PAPER_NATURE.get(), n.ordinal() + (stack.isEmpty() ? GONE : 0));
        show.set(KunaiLook.PAPER_UNTIL.get(), level.getGameTime() + SHOW_TICKS);
        return show;
    }

    /** Отклик кончился: израсходованный лист исчезает, у остальных пропадает вид отклика. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, net.minecraft.world.entity.Entity holder, int slot, boolean selected) {
        Long until = stack.get(KunaiLook.PAPER_UNTIL.get());
        if (until == null || level.isClientSide || level.getGameTime() < until) return;
        if (stack.getOrDefault(KunaiLook.PAPER_NATURE.get(), 0) >= GONE) stack.setCount(0);
        stack.remove(KunaiLook.PAPER_NATURE.get());
        stack.remove(KunaiLook.PAPER_UNTIL.get());
    }

    /** Стихия отклика, которую видно на листе сейчас; NONE — целый лист. */
    public static Nature shown(ItemStack stack) {
        return Nature.byId(stack.getOrDefault(KunaiLook.PAPER_NATURE.get(), 0) % GONE);
    }

    private static SoundEvent sound(Nature n) {
        return switch (n) {
            case FIRE -> SoundEvents.FIRECHARGE_USE;
            case WIND -> SoundEvents.PLAYER_ATTACK_SWEEP;
            case LIGHTNING -> SoundEvents.COPPER_BULB_TURN_ON;
            case EARTH -> SoundEvents.GRAVEL_BREAK;
            case WATER -> SoundEvents.BUCKET_EMPTY;
            default -> SoundEvents.BOOK_PAGE_TURN;
        };
    }
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.chakrajutsu.chakra_paper.hint").withStyle(ChatFormatting.GRAY));
    }
}
