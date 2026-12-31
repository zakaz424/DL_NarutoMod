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
 * лист только дрожит и остаётся целым; с геномом «Третья стихия» порога нет (0.9.1.9, SecondNature.revealsNow). С порога — отзывается стихией персонажа (огонь — горит, ветер — режется, молния — мнётся, земля — крошится,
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
        // Shift + ПКМ: выбрать стихию для тренировки (0.9.1.8). Лист при этом не вливают — и клиент, и сервер решают одинаково, по одной клавише.
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer sp) {
                int packed = sp.getData(ModAttachments.NATURE);
                var g = sp.getData(ModAttachments.GENOME);
                if (SecondNature.can(sp)) {
                    Nature t = SecondNature.cycle(sp);
                    if (t != Nature.NONE) sp.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.target", t.displayName()), true);
                } else sp.displayClientMessage(Component.translatable(SecondNature.full(packed, g) ? "item.chakrajutsu.chakra_paper.full_short" : "item.chakrajutsu.chakra_paper.not_yet"), true);
            }
            player.getCooldowns().addCooldown(this, 6);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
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
        if (!SecondNature.revealsNow(chakra.control(), p.getData(ModAttachments.GENOME))) {
            p.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.tremble"), true);
            p.getCooldowns().addCooldown(this, 20);
            return stack;
        }
        int was = p.getData(ModAttachments.NATURE);
        // Тренировка новой стихии (0.9.1.8): выбрана закрытая и сейчас можно — попытка вместо показа своей.
        Nature train = SecondNature.can(p) ? SecondNature.target(p) : Nature.NONE;
        if (train != Nature.NONE) return trainOnce(stack, level, p, train);
        int packed = Nature.ensureAffinity(was, p.getRandom().nextInt(1000));
        Nature n = Nature.affinity(packed);
        boolean known = Nature.isOpen(Nature.open(packed), n);
        packed = Nature.setOpen(packed, n, true);
        if (packed != was) p.setData(ModAttachments.NATURE, packed);
        StanceServer.syncNature(p);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), sound(n), SoundSource.PLAYERS, 0.7f, 1.1f);
        boolean full = known && SecondNature.full(packed, p.getData(ModAttachments.GENOME));
        p.displayClientMessage(Component.translatable(full ? "item.chakrajutsu.chakra_paper.full" : known ? "item.chakrajutsu.chakra_paper.again" : "item.chakrajutsu.chakra_paper.shown", n.displayName()), true);
        // Лист тратится, но пару секунд в руке ещё виден его отклик: последний — сам, иначе — оставшиеся листы.
        boolean spent = !p.getAbilities().instabuild;
        if (spent) stack.shrink(1);
        ItemStack show = stack.isEmpty() ? new ItemStack(this) : stack;
        show.set(KunaiLook.PAPER_NATURE.get(), n.ordinal() + (stack.isEmpty() ? GONE : 0));
        show.set(KunaiLook.PAPER_UNTIL.get(), level.getGameTime() + SHOW_TICKS);
        return show;
    }

    /** Попытка тренировки: лист цел, пока стихия не открылась; на последней — отклик новой стихией и лист тратится. */
    private ItemStack trainOnce(ItemStack stack, Level level, ServerPlayer p, Nature n) {
        SecondNature.Result r = SecondNature.attempt(p, n);
        p.getCooldowns().addCooldown(this, 20);
        if (r == SecondNature.Result.NO_CHAKRA) {
            p.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.no_chakra"), true);
            return stack;
        }
        int open = SecondNature.openCount(p.getData(ModAttachments.NATURE));
        if (r == SecondNature.Result.PROGRESS) {
            int done = SecondNature.done(p, n), need = SecondNature.triesFor(open);
            float k = Math.min(1f, done / (float) need);
            level.playSound(null, p.getX(), p.getY(), p.getZ(), sound(n), SoundSource.PLAYERS, 0.15f + 0.45f * k, 0.8f + 0.3f * k);
            p.displayClientMessage(SecondNature.progress(n, done, need), true);
            return stack;
        }
        StanceServer.syncNature(p);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), sound(n), SoundSource.PLAYERS, 0.8f, 1.2f);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.4f, 1.6f);
        p.displayClientMessage(Component.translatable("item.chakrajutsu.chakra_paper.opened", n.displayName()), true);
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

    /** Только на клиенте: выпал ли геном «Третья стихия» (ClientState.genomeActive приходит с сервера). */
    private static final class ClientGenome {
        static boolean nature() {
            return (net.chakrajutsu.client.ClientState.genomeActive & net.chakrajutsu.chakra.Genome.Kind.NATURE.bit()) != 0;
        }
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
        boolean genome = net.neoforged.fml.loading.FMLEnvironment.dist.isClient() && ClientGenome.nature();
        lines.add(Component.translatable(genome ? "item.chakrajutsu.chakra_paper.hint_genome" : "item.chakrajutsu.chakra_paper.hint").withStyle(ChatFormatting.GRAY));
    }
}
