package net.chakrajutsu.jutsu;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.CastState;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.JutsuSkill;
import net.chakrajutsu.chakra.Rank;
import net.chakrajutsu.chakra.ModAttachments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Команды из «Команды.md»:
 * /chakra full | heal [цели] | clear | set &lt;объём&gt; | add &lt;±запас&gt; и /dev — скрытые значения.
 * /dev max | reset, /control [set &lt;0..1&gt;], /agility, /speed и /strength [set &lt;0..1&gt;].
 * В игре чакра цифрами не показывается, поэтому обе команды — для отладки (уровень оператора 2).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class ModCommands {
    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var d = event.getDispatcher();
        d.register(Commands.literal("chakra").requires(s -> s.hasPermission(2))
                .executes(ModCommands::show)
                .then(Commands.literal("full").executes(ctx -> change(ctx, c -> c.setSpirit(c.spiritMax()))))
                .then(Commands.literal("heal")
                        .executes(ctx -> heal(ctx, java.util.List.of(ctx.getSource().getPlayerOrException())))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .executes(ctx -> heal(ctx, EntityArgument.getPlayers(ctx, "targets")))))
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
        d.register(Commands.literal("dev").requires(s -> s.hasPermission(2)).executes(ModCommands::dev)
                .then(Commands.literal("max").executes(ModCommands::devMax))
                .then(Commands.literal("reset").executes(ModCommands::devReset))
                .then(Commands.literal("sense").executes(ModCommands::devSense))
                .then(Commands.literal("chakra").executes(ModCommands::devChakra))
                .then(Commands.literal("jutsu")
                        .then(Commands.literal("rasengan").executes(ctx -> devJutsu(ctx, net.chakrajutsu.network.HandJutsuPayload.RASENGAN)))
                        .then(Commands.literal("chidori").executes(ctx -> devJutsu(ctx, net.chakrajutsu.network.HandJutsuPayload.CHIDORI)))
                        .then(Commands.literal("off").executes(ctx -> devJutsu(ctx, net.chakrajutsu.network.HandJutsuPayload.NONE)))));
        d.register(Commands.literal("control").requires(s -> s.hasPermission(2))
                .executes(ModCommands::showControl)
                .then(Commands.literal("set")
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0f, 1f))
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "value");
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).setControl(v);
                                    resyncAll(p);
                                    return showControl(ctx);
                                }))));
        d.register(agility());
        d.register(speed());
        d.register(strength());
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> speed() {
        return Commands.literal("speed").requires(s -> s.hasPermission(2))
                .executes(ModCommands::showSpeed)
                .then(Commands.literal("set")
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0f, 1f))
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "value");
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).setSpeed(v);
                                    resyncAll(p);
                                    return showSpeed(ctx);
                                })));
    }

    private static int showSpeed(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        float v = p.getData(ModAttachments.CHAKRA).speed();
        ctx.getSource().sendSuccess(() -> Component.literal(String.format("Скорость: %.3f ", v)).append(rank(Rank.forSpeed(v)))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> strength() {
        return Commands.literal("strength").requires(s -> s.hasPermission(2))
                .executes(ModCommands::showStrength)
                .then(Commands.literal("set")
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0f, 1f))
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "value");
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).setStrength(v);
                                    resyncAll(p);
                                    return showStrength(ctx);
                                })));
    }

    private static int showStrength(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        float v = p.getData(ModAttachments.CHAKRA).strength();
        ctx.getSource().sendSuccess(() -> Component.literal(String.format("Телесная сила: %.3f ", v)).append(rank(Rank.forStrength(v)))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> agility() {
        return Commands.literal("agility").requires(s -> s.hasPermission(2))
                .executes(ModCommands::showAgility)
                .then(Commands.literal("set")
                        .then(Commands.argument("value", FloatArgumentType.floatArg(0f, 1f))
                                .executes(ctx -> {
                                    float v = FloatArgumentType.getFloat(ctx, "value");
                                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                                    p.getData(ModAttachments.CHAKRA).setAgility(v);
                                    resyncAll(p);
                                    return showAgility(ctx);
                                })));
    }

    private static int showAgility(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        float a = p.getData(ModAttachments.CHAKRA).agility();
        ctx.getSource().sendSuccess(() -> Component.literal(String.format("Ловкость: %.3f ", a)).append(rank(Rank.forAgility(a)))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    /** После команд — сразу всё на клиент: HUD, вместимость конечностей, ранги в дневнике. */
    static void resyncAll(ServerPlayer p) {
        CastState st = p.getData(ModAttachments.CAST);
        st.sentLegs = Float.NaN;
        p.getData(ModAttachments.CHAKRA).clearExhausted();
        JutsuServer.resync(p);
    }

    private static int showControl(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        float c = p.getData(ModAttachments.CHAKRA).control();
        ctx.getSource().sendSuccess(() -> Component.literal(String.format("Контроль: %.3f ", c)).append(rank(Rank.forControl(c)))
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    /** /dev max — всё на максимум: у каждого умения метка Бога шиноби. */
    private static int devMax(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        devMax(p);
        resyncAll(p);
        ctx.getSource().sendSuccess(() -> Component.literal("Всё прокачано до максимума (Бог шиноби).").withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    /** Всё до предела: инь и ян (запас и максимум), контроль, искусства, уровни всех 12 печатей (и их точек), техники, все стихии. */
    static void devMax(ServerPlayer p) {
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        c.setSpiritMax(ChakraData.spiritCap());
        c.setSpirit(c.spiritMax());
        c.setBodyMax(ChakraData.yangCap()); // ян качается отдельно — dev max поднимает и его (0.9)
        c.setBody(c.bodyMax());
        c.setControl(1f);
        c.setMeditation(Rank.meditationAt(Rank.GOD.ordinal()));
        c.setHandFocus(Rank.meditationAt(Rank.GOD.ordinal()));
        c.setAgility(1f);
        c.setSpeed(1f);
        c.setStrength(1f);
        c.setShuriken(1f);
        for (net.chakrajutsu.chakra.Art a : net.chakrajutsu.chakra.Art.values()) if (a.works()) c.setArt(a, 1f);
        JutsuSkill skill = p.getData(ModAttachments.SKILL);
        for (HandSeal s : HandSeal.values()) skill.setSealUses(s, Rank.sealAt(Rank.GOD.ordinal())); // складывание 0,15 с
        for (Jutsu j : Jutsu.values()) {
            skill.unlock(j);
            skill.setCount(j, Rank.jutsuAt(Rank.GOD.ordinal(), j.requiredUses()));
        }
        int nature = p.getData(ModAttachments.NATURE);
        for (net.chakrajutsu.chakra.Nature n : net.chakrajutsu.chakra.Nature.values()) nature = net.chakrajutsu.chakra.Nature.setOpen(nature, n, true);
        p.setData(ModAttachments.NATURE, nature);
        c.clearExhausted();
    }

    /** /dev reset — как новый игрок (дневник повторно не выдаётся). */
    private static int devReset(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        devReset(p);
        resyncAll(p);
        ctx.getSource().sendSuccess(() -> Component.literal("Сброшено к стартовым значениям.").withStyle(ChatFormatting.GOLD), false);
        return 1;
    }

    /** Как новый игрок: инь и ян (ChakraData.fresh), уровни печатей и техники, заряды и стихии точек; дневник повторно не выдаётся. */
    static void devReset(ServerPlayer p) {
        p.setData(ModAttachments.CHAKRA, ChakraData.fresh());
        JutsuSkill skill = new JutsuSkill();
        skill.setJournalGiven();
        p.setData(ModAttachments.SKILL, skill);
        CastState st = p.getData(ModAttachments.CAST);
        st.reset();
        st.legs = st.torso = st.hand = st.weapon = st.eyes = 0f;
        java.util.Arrays.fill(st.points, 0f);
        java.util.Arrays.fill(st.lastCharge, 0f);
        java.util.Arrays.fill(st.sealWork, 0f);
        st.ramOwed = 0f;
        BodyNature.clear(st);
    }

    private static int change(CommandContext<CommandSourceStack> ctx, java.util.function.Consumer<ChakraData> op) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ChakraData chakra = p.getData(ModAttachments.CHAKRA);
        op.accept(chakra);
        chakra.clearExhausted(); // команды истощение не засчитывают
        JutsuServer.resync(p);
        return show(ctx);
    }

    /** /chakra heal [цели] — тело как новое: телесная чакра полная, раны и оглушение сняты. */
    private static int heal(CommandContext<CommandSourceStack> ctx, java.util.Collection<ServerPlayer> targets) {
        int healed = 0;
        for (ServerPlayer p : targets) {
            if (!p.isAlive()) continue;
            ChakraData c = p.getData(ModAttachments.CHAKRA);
            p.setHealth(p.getMaxHealth()); // раненое тело держит телесной чакры лишь по доле здоровья (bodyCap)
            c.setHealthShare(1f);
            c.setBody(c.bodyMax());
            Taijutsu.cure(p);
            for (var dummy : p.level().getEntitiesOfClass(net.chakrajutsu.entity.DummyEntity.class, p.getBoundingBox().inflate(16))) dummy.mend();
            resyncAll(p);
            healed++;
        }
        if (healed == 0) {
            ctx.getSource().sendFailure(Component.translatable("command.chakrajutsu.heal.none"));
            return 0;
        }
        int n = healed;
        ctx.getSource().sendSuccess(() -> Component.translatable("command.chakrajutsu.heal", n).withStyle(ChatFormatting.GREEN), true);
        return n;
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        ChakraData c = p.getData(ModAttachments.CHAKRA);
        ctx.getSource().sendSuccess(() -> Component.literal(String.format(
                "精 духовная чакра: %.1f / %.1f", c.spirit(), c.spiritMax())).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    /** Кто сейчас видит сферы чутья (/dev sense — вкл/выкл). */
    private static final java.util.Set<java.util.UUID> DEV_SENSE = new java.util.HashSet<>();

    /** Дев-сферы: раз в 10 тиков своя аура (как видят другие) — для надписи «меня видно с». */
    static void tickSense(ServerPlayer p, long now) {
        if (now % 10 != 0 || DEV_SENSE.isEmpty() || !DEV_SENSE.contains(p.getUUID())) return;
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.DevAuraPayload(
                (float) Math.min(net.chakrajutsu.network.BodyStatePayload.AURA_MASK, Math.round(Mobility.auraOf(p))), !JutsuServer.conducted(p).isEmpty()));
    }

    private static int devSense(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        boolean on = DEV_SENSE.add(p.getUUID()) || !DEV_SENSE.remove(p.getUUID());
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, new net.chakrajutsu.network.InfuseMarkPayload(
                on ? net.chakrajutsu.network.InfuseMarkPayload.DEV_SENSE_ON : net.chakrajutsu.network.InfuseMarkPayload.DEV_SENSE_OFF));
        line(ctx.getSource(), on ? "Сферы чутья: вкл" : "Сферы чутья: выкл", ChatFormatting.GOLD);
        return 1;
    }

    private static int devChakra(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        boolean on = DevChakra.toggle(ctx.getSource().getPlayerOrException());
        line(ctx.getSource(), on ? "Показ чакры: вкл" : "Показ чакры: выкл", ChatFormatting.GOLD);
        return 1;
    }

    /** /dev jutsu: показать технику в руке без самой техники, только вид. */
    private static int devJutsu(CommandContext<CommandSourceStack> ctx, int kind) throws CommandSyntaxException {
        HandJutsu.dev(ctx.getSource().getPlayerOrException(), kind);
        line(ctx.getSource(), kind == 0 ? "Техника в руке: выкл" : "Техника в руке: только вид, урона нет", ChatFormatting.GOLD);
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
        src.sendSuccess(() -> Component.literal(String.format("Печать концентрации: %.0f восстановлено ", c.meditation()))
                .append(rank(Rank.forMeditation(c.meditation()))).withStyle(ChatFormatting.AQUA), false);
        src.sendSuccess(() -> Component.literal(String.format("Печать чакры в руке: %.0f собрано ", c.handFocus()))
                .append(rank(Rank.forHandFocus(c.handFocus())))
                .append(String.format("   ловкость: %.3f ", c.agility())).append(rank(Rank.forAgility(c.agility())))
                .append(String.format("   скорость: %.3f ", c.speed())).append(rank(Rank.forSpeed(c.speed())))
                .append(String.format("   телесная сила: %.3f ", c.strength())).append(rank(Rank.forStrength(c.strength())))
                .append(String.format("   сюрикендзюцу: %.3f ", c.shuriken())).append(rank(Rank.forShuriken(c.shuriken())))
                .withStyle(ChatFormatting.AQUA), false);
        var arts = Component.empty();
        for (net.chakrajutsu.chakra.Art a : net.chakrajutsu.chakra.Art.values()) if (a.works() && a != net.chakrajutsu.chakra.Art.SHURIKENJUTSU) {
            arts.append(a.title()).append(String.format(": %.3f ", c.art(a))).append(rank(Rank.forControl(c.art(a)))).append("   ");
        }
        src.sendSuccess(() -> arts.withStyle(ChatFormatting.AQUA), false);
        line(src, String.format("Глаза: %.1f / %.1f", st.eyes, net.chakrajutsu.chakra.Limbs.eyeCapacity(c)), ChatFormatting.AQUA);
        line(src, String.format("Ноги: %.1f   туловище: %.1f   ладонь: %.1f   оружие: %.1f   концентрация: %s   вода: %s   стена: %s",
                st.legs, st.torso, st.hand, st.weapon, yes(st.concentration), yes(st.waterWalking), yes(st.wallWalking)), ChatFormatting.AQUA);
        line(src, String.format("Напряжение: %.2f   ужас: %s", st.tension, yes(p.level().getGameTime() < st.horrorUntil)), ChatFormatting.AQUA);
        line(src, String.format("Истощение: %s   слабость: %s   обморок: %s   контроль с учётом тела: %.3f", yes(c.exhausted()), yes(st.weak), yes(st.faint), c.controlNow()), ChatFormatting.AQUA);
        var g = p.getData(net.chakrajutsu.chakra.ModAttachments.GENOME);
        var genomes = new StringBuilder();
        for (net.chakrajutsu.chakra.Genome.Kind k : net.chakrajutsu.chakra.Genome.Kind.values()) if ((g.active() & k.bit()) != 0) genomes.append(k.name().toLowerCase()).append(' ');
        line(src, "Геном: " + (g.drawn() ? genomes.toString().trim() : "ещё не выпал"), ChatFormatting.AQUA);
        java.util.List<HandSeal> stance = StanceServer.stance(p);
        line(src, String.format("Стойка (мест по контролю %d): %s   уклонение Змеи: %s   стихия: %s   старые клавиши заряда: %s",
                net.chakrajutsu.chakra.Stance.places(c.control()), stance, yes(st.dodgeReady), StanceServer.nature(p).name().toLowerCase(),
                yes(net.chakrajutsu.chakra.ServerConfig.legacyChargeKeys())), ChatFormatting.GOLD);
        for (HandSeal s : HandSeal.values()) {
            float cap = net.chakrajutsu.chakra.Stance.capacity(c, stance, s);
            String text = String.format("  %s: заряд %.1f / %.1f   сила %.2f   рана точки %.2f%s", s.name().toLowerCase(), net.chakrajutsu.chakra.Stance.charge(st, s), cap,
                    stance.contains(s) ? net.chakrajutsu.chakra.Stance.power(st, c, stance, s) : 0f, st.pointWounds[s.ordinal()], stance.contains(s) ? "" : "   (не в стойке)");
            line(src, text, stance.contains(s) ? ChatFormatting.AQUA : ChatFormatting.GRAY);
        }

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
