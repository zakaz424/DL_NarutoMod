package net.chakrajutsu.jutsu;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.chakra.ChakraData;
import net.chakrajutsu.chakra.JutsuSkill;
import net.chakrajutsu.chakra.ModAttachments;
import net.chakrajutsu.chakra.Rank;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /chakrajutsu level [игрок] &lt;умение|all&gt; &lt;уровень&gt; и /chakrajutsu level [игрок] get — уровни прокачки для операторов; без игрока — себе.
 * Уровень — метка словом (академия, генин, чунин, джонин, санин, бог — он же предел; по-русски или по-английски), можно с долей пути
 * к следующей («чунин 50%»), или число 0…5: те же метки по порядку, 2.5 — на полпути от Чунина к Джонину.
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID)
public final class LevelCommand {
    private static final float MOST = 5f;
    private static final String[] RU = {"академия", "генин", "чунин", "джонин", "санин", "бог"}, EN = {"academy", "genin", "chunin", "jonin", "sannin", "god"};
    private static final SimpleCommandExceptionType BAD = new SimpleCommandExceptionType(Component.translatable("command.chakrajutsu.level.bad"));

    /** Умение: имена в команде, название, как задать место на шкале 0…5 и что показать. */
    private record Skill(List<String> names, Component title, BiConsumer<ServerPlayer, Float> set, Function<ServerPlayer, MutableComponent> show) {}

    private static final List<Skill> MAIN = List.of(
            data("volume", "объём", "journal.chakrajutsu.volume", (c, v) -> c.setSpiritMax(Rank.volumeAt(v)), ChakraData::spiritMax, Rank::forVolume),
        data("yang", "ян", "journal.chakrajutsu.strength", (c, v) -> c.setStrength(Rank.controlAt(v)), ChakraData::strength, Rank::forStrength), // 0.9.1.8: ян = телесная сила
            data("control", "контроль", "journal.chakrajutsu.control", (c, v) -> c.setControl(Rank.controlAt(v)), ChakraData::control, Rank::forControl),
            data("concentration", "концентрация", "journal.chakrajutsu.meditation", (c, v) -> c.setMeditation(Rank.meditationAt(v)), ChakraData::meditation, Rank::forMeditation),
            data("hand", "рука", "journal.chakrajutsu.hand_focus", (c, v) -> c.setHandFocus(Rank.meditationAt(v)), ChakraData::handFocus, Rank::forHandFocus),
            data("agility", "ловкость", "journal.chakrajutsu.agility", (c, v) -> c.setAgility(Rank.controlAt(v)), ChakraData::agility, Rank::forAgility),
            data("speed", "скорость", "journal.chakrajutsu.speed", (c, v) -> c.setSpeed(Rank.controlAt(v)), ChakraData::speed, Rank::forSpeed),
            data("strength", "сила", "journal.chakrajutsu.strength", (c, v) -> c.setStrength(Rank.controlAt(v)), ChakraData::strength, Rank::forStrength),
            named(List.of("shuriken", "shurikenjutsu", "сюрикен", "сюрикендзюцу"),
                    data("shuriken", "сюрикен", "journal.chakrajutsu.shuriken", (c, v) -> c.setShuriken(Rank.controlAt(v)), ChakraData::shuriken, Rank::forShuriken)));

    private static Skill named(List<String> names, Skill s) {
        return new Skill(names, s.title, s.set, s.show);
    }

    /** Искусство-заглушка: уровень ставится, но в ответе сказано, что оно пока ничего не меняет. */
    private static Skill stub(Skill s) {
        return new Skill(s.names, s.title, s.set, p -> s.show.apply(p).append(" ").append(Component.translatable("command.chakrajutsu.level.stub").withStyle(ChatFormatting.DARK_GRAY)));
    }

    /** Искусства шиноби, кроме сюрикендзюцу (оно выше). */
    private static List<Skill> arts() {
        List<Skill> out = new ArrayList<>();
        for (net.chakrajutsu.chakra.Art a : net.chakrajutsu.chakra.Art.values()) {
            if (a == net.chakrajutsu.chakra.Art.SHURIKENJUTSU) continue;
            Skill s = data(a.key, a.ru, a.langKey(), (c, v) -> c.setArt(a, Rank.controlAt(v)), c -> c.art(a), Rank::forControl);
            out.add(a.works() ? s : stub(s));
        }
        return out;
    }

    private static Skill data(String en, String ru, String title, BiConsumer<ChakraData, Float> set, Function<ChakraData, Float> get, Function<Float, Rank> rank) {
        return new Skill(List.of(en, ru), Component.translatable(title), (p, v) -> set.accept(p.getData(ModAttachments.CHAKRA), v), p -> {
            float v = get.apply(p.getData(ModAttachments.CHAKRA));
            return line(Component.translatable(title), rank.apply(v), v >= 10 ? String.format(Locale.ROOT, "%.0f", v) : String.format(Locale.ROOT, "%.3f", v));
        });
    }

    private static Skill seal(HandSeal s) {
        return new Skill(List.of(s.name().toLowerCase(Locale.ROOT)), s.displayName(), (p, v) -> p.getData(ModAttachments.SKILL).setSealUses(s, Rank.sealAt(v)), p -> {
            int n = p.getData(ModAttachments.SKILL).sealUses(s);
            return line(s.displayName(), Rank.forSeal(n), String.valueOf(n));
        });
    }

    /** Уровень выше нуля у техники, чей свиток ещё не прочитан, заодно открывает её. */
    private static Skill jutsu(Jutsu j) {
        return new Skill(List.of(j.key()), j.displayName(), (p, v) -> {
            JutsuSkill skill = p.getData(ModAttachments.SKILL);
            if (v > 0f) skill.unlock(j);
            skill.setCount(j, Rank.jutsuAt(v, j.requiredUses()));
        }, p -> {
            int n = p.getData(ModAttachments.SKILL).count(j);
            return line(j.displayName(), Rank.forJutsu(n, j.requiredUses()), n + " / " + j.requiredUses());
        });
    }

    private static MutableComponent line(Component title, Rank rank, String raw) {
        return Component.empty().append(title).append(": ").append(rank.text().withStyle(rank.color)).append(Component.literal(" (" + raw + ")").withStyle(ChatFormatting.GRAY));
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        var level = Commands.literal("level");
        fill(level, false);
        var target = Commands.argument("target", EntityArgument.players());
        fill(target, true);
        event.getDispatcher().register(Commands.literal("chakrajutsu").requires(s -> s.hasPermission(2)).then(level.then(target)));
    }

    private static void fill(ArgumentBuilder<CommandSourceStack, ?> at, boolean targeted) {
        List<Skill> seals = new ArrayList<>(), techniques = new ArrayList<>(), all = new ArrayList<>(MAIN);
        all.addAll(arts());
        for (HandSeal s : HandSeal.values()) seals.add(seal(s));
        for (Jutsu j : Jutsu.values()) techniques.add(jutsu(j));
        all.addAll(seals);
        all.addAll(techniques);
        for (String name : new String[]{"get", "показать"}) at.then(Commands.literal(name).executes(ctx -> show(ctx, players(ctx, targeted), all)));
        group(at, targeted, all, "command.chakrajutsu.level.all", "all", "всё", "все");
        group(at, targeted, seals, "command.chakrajutsu.level.seals", "seals", "печати");
        group(at, targeted, techniques, "command.chakrajutsu.level.techniques", "techniques", "техники");
        for (Skill s : all) for (String name : s.names) value(at, targeted, name, List.of(s), s.title);
    }

    private static void group(ArgumentBuilder<CommandSourceStack, ?> at, boolean targeted, List<Skill> skills, String title, String... names) {
        for (String name : names) value(at, targeted, name, skills, Component.translatable(title));
    }

    private static void value(ArgumentBuilder<CommandSourceStack, ?> at, boolean targeted, String name, List<Skill> skills, Component title) {
        at.then(Commands.literal(name).then(Commands.argument("level", StringArgumentType.greedyString())
                .suggests((ctx, b) -> {
                    List<String> words = new ArrayList<>(List.of(EN));
                    words.addAll(List.of(RU));
                    return SharedSuggestionProvider.suggest(words, b);
                })
                .executes(ctx -> set(ctx, players(ctx, targeted), skills, title, parse(StringArgumentType.getString(ctx, "level"))))));
    }

    private static Collection<ServerPlayer> players(CommandContext<CommandSourceStack> ctx, boolean targeted) throws CommandSyntaxException {
        return targeted ? EntityArgument.getPlayers(ctx, "target") : List.of(ctx.getSource().getPlayerOrException());
    }

    /** «чунин», «chunin 50%», «2.5» → место на шкале 0…5. */
    static float parse(String text) throws CommandSyntaxException {
        String[] words = text.trim().toLowerCase(Locale.ROOT).replace(',', '.').split("\\s+");
        for (int i = 0; i < RU.length; i++) {
            if (!words[0].equals(RU[i]) && !words[0].equals(EN[i])) continue;
            if (words.length == 1) return i;
            float more = words.length == 2 ? number(words[1].replace("%", "")) : -1f;
            if (more < 0f || more > 100f) throw BAD.create();
            return Math.min(MOST, i + more / 100f);
        }
        float v = words.length == 1 ? number(words[0]) : -1f;
        if (!(v >= 0f && v <= MOST)) throw BAD.create();
        return v;
    }

    private static float number(String s) throws CommandSyntaxException {
        try {
            return Float.parseFloat(s);
        } catch (NumberFormatException e) {
            throw BAD.create();
        }
    }

    private static int set(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, List<Skill> skills, Component title, float level) {
        for (ServerPlayer p : players) {
            for (Skill s : skills) s.set.accept(p, level);
            BodyStrength.apply(p);
            p.getData(ModAttachments.CAST).skillDirty = true;
            ModCommands.resyncAll(p);
            ctx.getSource().sendSuccess(() -> skills.size() == 1 ? Component.empty().append(p.getDisplayName()).append(" — ").append(skills.get(0).show.apply(p))
                    : Component.empty().append(p.getDisplayName()).append(" — ").append(title).append(": ").append(name(level)), true);
        }
        return players.size();
    }

    private static Component name(float level) {
        int i = (int) level;
        Rank r = Rank.values()[Math.min(i, Rank.values().length - 1)];
        MutableComponent word = r.text().withStyle(r.color);
        return level == i ? word : word.append(String.format(Locale.ROOT, " %.0f%%", (level - i) * 100));
    }

    private static int show(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, List<Skill> all) {
        for (ServerPlayer p : players) {
            ctx.getSource().sendSuccess(() -> Component.empty().append(p.getDisplayName()).withStyle(ChatFormatting.GOLD), false);
            for (Skill s : all) ctx.getSource().sendSuccess(() -> s.show.apply(p), false);
        }
        return players.size();
    }

    private LevelCommand() {}
}