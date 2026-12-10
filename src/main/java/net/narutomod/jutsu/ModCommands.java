package net.narutomod.jutsu;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.narutomod.NarutoMod;
import net.narutomod.chakra.CastState;
import net.narutomod.chakra.ChakraData;
import net.narutomod.chakra.JutsuSkill;
import net.narutomod.chakra.Rank;
import net.narutomod.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Команды из «Команды.md»:
 * /chakra full | clear | set &lt;объём&gt; | add &lt;±запас&gt; и /dev — скрытые значения.
 * В игре чакра цифрами не показывается, поэтому обе команды — для отладки (уровень оператора 2).
 */
@EventBusSubscriber(modid = NarutoMod.MODID)
public final class ModCommands {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        d.register(Commands.literal("chakra").requires(s -> s.hasPermission(2))
                .executes(ModCommands::show)
                .then(Commands.literal("full").executes(ctx -> change(ctx, c -> c.setSpirit(c.spiritMax()))))
                .then(Commands.literal("clear").executes(ctx -> change(ctx, c -> c.setSpirit(0f))))
                .then(Commands.literal("set")
                        .then(Commands.argument("max", FloatArgumentType.floatArg(1f, 10000f))
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "max");
                                    return change(ctx, c -> c.setSpiritMax(v));
                                })))
                .then(Commands.literal("add")
                        .then(Commands.argument("amount", FloatArgumentType.floatArg())
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "amount");
                                    return change(ctx, c -> c.setSpirit(c.spirit() + v));
                                }))));
        d.register(Commands.literal("dev").requires(s -> s.hasPermission(2)).executes(ModCommands::dev));
    }

    private static int change(CommandContext<CommandSourceStack> ctx, java.util.function.Consumer<ChakraData> op) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        op.accept(chakra);
        chakra.clearExhausted(); // команды истощение не засчитывают
        JutsuServer.resync(p);
        return show(ctx);
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "精 духовная чакра: %.1f / %.1f", c.spirit(), c.spiritMax())).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int dev(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        CastState st = p.getData(ModAttachments.CAST);
        JutsuSkill skill = p.getData(ModAttachments.SKILL);
        CommandSourceStack src = ctx.getSource();

        line(src, "— Скрытые значения —", ChatFormatting.GOLD);
        line(src, String.format("精 духовная: %.1f / %.1f   身 телесная: %.1f / %.1f", c.spirit(), c.spiritMax(), c.body(), c.bodyMax()), ChatFormatting.AQUA);
        src.sendSuccess(() -> Component.literal(String.format("Объём: %.0f ", c.spiritMax())).append(rank(Rank.forVolume(c.spiritMax())))
                .append(String.format("   контроль: %.3f ", c.control())).append(rank(Rank.forControl(c.control())))
                .append(String.format("   мощь (объём × контроль): %.2f", c.might())).withStyle(ChatFormatting.AQUA), false);
        line(src, String.format("Ноги: %.1f   руки: %.1f   концентрация: %s   вода: %s   стена: %s",
                st.legs, st.arms, yes(st.concentration), yes(st.waterWalking), yes(st.wallWalking)), ChatFormatting.AQUA);
        line(src, String.format("Напряжение: %.2f   ужас: %s", st.tension, yes(p.level().getGameTime() < st.horrorUntil)), ChatFormatting.AQUA);
        line(src, String.format("Истощение: %s", yes(c.exhausted())), ChatFormatting.AQUA);
        line(src, "Геномы: не выбраны (система геномов ещё не реализована)", ChatFormatting.GRAY);

        Jutsu training = skill.training();
        line(src, "Техники (применений / N, осечка):", ChatFormatting.GOLD);
        for (Jutsu j : Jutsu.values()) {
            String mark = !skill.isUnlocked(j) ? " (свиток не прочитан)" : j == training ? " ← тренируется" : "";
            Rank r = Rank.forJutsu(skill.count(j), j.requiredUses());
            String text = String.format(": %d / %d, осечка %.0f%%%s ", skill.count(j), j.requiredUses(), skill.misfireChance(j) * 100f, mark);
            src.sendSuccess(() -> Component.literal("  ").append(j.displayName()).append(text).append(rank(r)).withStyle(ChatFormatting.WHITE), false);
        }
        line(src, "Печати (применений → удержание, мс):", ChatFormatting.GOLD);
        for (HandSeal s : HandSeal.values()) {
            int uses = skill.sealUses(s);
            src.sendSuccess(() -> Component.literal("  ").append(s.displayName())
                    .append(String.format(": %d → %d ", uses, HandSeal.holdMs(uses))).append(rank(Rank.forSeal(uses))).withStyle(ChatFormatting.WHITE), false);
        }
        return 1;
    }

    /** Ранг словом в скобках, своим цветом. */
    private static Component rank(Rank r) {
        return Component.literal("[").append(r.text()).append("]").withStyle(r.color);
    }

    private static String yes(boolean b) { return b ? "да" : "нет"; }

    private static void line(CommandSourceStack src, String text, ChatFormatting color) {
        src.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }

    private ModCommands() {}
}
