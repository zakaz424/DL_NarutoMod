package net.chakrajutsu.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Nature;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.ServerConfig;
import net.chakrajutsu.jutsu.StanceServer;

/**
 * Листик чакры (0.9.1.7, автор 26.12): держишь ПКМ ~2 с — вливаешь в него чакру. С контролем ниже порога (ServerConfig.chakraPaperRank, Чунин)
 * лист только дрожит и остаётся целым. С порога — отзывается стихией персонажа (огонь — горит, ветер — режется, молния — мнётся, земля — крошится,
 * вода — намокает), открывает её в колесе Alt и тратится. Стихия до того скрыта даже от клиента (Nature.forClient).
 */
public class ChakraPaperItem extends Item {
    public static final int USE_TICKS = 40;

    public ChakraPaperItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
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
        react(p, stack, n);
        p.displayClientMessage(Component.translatable(known ? "item.chakrajutsu.chakra_paper.again" : "item.chakrajutsu.chakra_paper.shown", n.displayName()), true);
        if (!p.getAbilities().instabuild) stack.shrink(1);
        return stack;
    }

    /** Отклик листа: клочки этого листа нужного вида и частицы стихии у руки, свой звук. Видят все рядом. */
    static void react(ServerPlayer p, ItemStack stack, Nature n) {
        if (!(p.level() instanceof ServerLevel level)) return;
        Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.6)).add(0, -0.25, 0);
        ItemStack bits = stack.copyWithCount(1);
        bits.set(KunaiLook.PAPER_NATURE.get(), n.ordinal());
        level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, bits), at.x, at.y, at.z, 14, 0.12, 0.12, 0.12, 0.05);
        ParticleOptions extra;
        SoundEvent sound;
        switch (n) {
            case FIRE -> { extra = ParticleTypes.FLAME; sound = SoundEvents.FIRECHARGE_USE; }
            case WIND -> { extra = ParticleTypes.SWEEP_ATTACK; sound = SoundEvents.PLAYER_ATTACK_SWEEP; }
            case LIGHTNING -> { extra = ParticleTypes.ELECTRIC_SPARK; sound = SoundEvents.COPPER_BULB_TURN_ON; }
            case EARTH -> { extra = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DIRT.defaultBlockState()); sound = SoundEvents.GRAVEL_BREAK; }
            case WATER -> { extra = ParticleTypes.FALLING_WATER; sound = SoundEvents.BUCKET_EMPTY; }
            default -> { extra = ParticleTypes.POOF; sound = SoundEvents.BOOK_PAGE_TURN; }
        }
        level.sendParticles(extra, at.x, at.y, at.z, n == Nature.WIND ? 2 : 10, 0.15, 0.15, 0.15, 0.02);
        level.playSound(null, p.getX(), p.getY(), p.getZ(), sound, SoundSource.PLAYERS, 0.7f, 1.1f);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.chakrajutsu.chakra_paper.hint").withStyle(ChatFormatting.GRAY));
    }
}
