package net.chakrajutsu.course;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /course: list — трассы этого мира; top [имя] — таблица рекордов (без имени — ближайшей); leave — бросить бег;
 * rename &lt;имя&gt; — переименовать ближайшую (оператор). Блоки берутся из творческого или командой /give.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class CourseCommand {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("course")
                .then(Commands.literal("list").executes(CourseCommand::list))
                .then(Commands.literal("top").executes(c -> top(c, null))
                        .then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> top(c, StringArgumentType.getString(c, "name")))))
                .then(Commands.literal("leave").executes(c -> {
                    if (c.getSource().getEntity() instanceof ServerPlayer p) CourseRuns.cancel(p);
                    return 1;
                }))
                .then(Commands.literal("rename").requires(s -> s.hasPermission(2))
                        .then(Commands.argument("name", StringArgumentType.greedyString()).executes(CourseCommand::rename))));
    }

    private static int list(CommandContext<CommandSourceStack> ctx) {
        var src = ctx.getSource();
        var data = CourseData.get(src.getServer());
        int n = 0;
        for (Course c : data.all()) {
            if (!c.dimension.equals(src.getLevel().dimension()) || c.start == null) continue;
            n++;
            var p = c.start.pos();
            src.sendSuccess(() -> Component.literal(c.name).withStyle(ChatFormatting.GOLD).append(Component.literal("  " + p.getX() + " " + p.getY() + " " + p.getZ()
                    + (c.ready() ? "" : "  ")).withStyle(ChatFormatting.GRAY)).append(c.ready() ? Component.empty() : Component.translatable("command.chakrajutsu.course.unfinished")), false);
        }
        if (n == 0) src.sendFailure(Component.translatable("command.chakrajutsu.course.none"));
        return n;
    }

    private static Course find(CommandSourceStack src, String name) {
        var data = CourseData.get(src.getServer());
        return name != null ? data.byName(name) : data.nearest(src.getLevel().dimension(), net.minecraft.core.BlockPos.containing(src.getPosition()), 4096);
    }

    private static int top(CommandContext<CommandSourceStack> ctx, String name) {
        var src = ctx.getSource();
        Course c = find(src, name);
        if (c == null) {
            src.sendFailure(Component.translatable("command.chakrajutsu.course.none"));
            return 0;
        }
        src.sendSuccess(() -> Component.translatable("command.chakrajutsu.course.top", c.name).withStyle(ChatFormatting.GOLD), false);
        int place = 0;
        for (var e : c.top(Course.TOP)) {
            int at = ++place;
            src.sendSuccess(() -> Component.literal(at + ". " + e.getValue().name() + " — " + Course.time(e.getValue().ticks())), false);
        }
        if (place == 0) src.sendSuccess(() -> Component.translatable("command.chakrajutsu.course.empty").withStyle(ChatFormatting.GRAY), false);
        return Math.max(1, place);
    }

    private static int rename(CommandContext<CommandSourceStack> ctx) {
        var src = ctx.getSource();
        Course c = find(src, null);
        String name = StringArgumentType.getString(ctx, "name").strip();
        var data = CourseData.get(src.getServer());
        if (c == null || name.isEmpty() || name.length() > 32 || data.byName(name) != null && data.byName(name) != c) {
            src.sendFailure(Component.translatable("command.chakrajutsu.course.rename_failed"));
            return 0;
        }
        c.name = name;
        data.setDirty();
        src.sendSuccess(() -> Component.translatable("command.chakrajutsu.course.renamed", name), true);
        return 1;
    }

    private CourseCommand() {}
}
