package net.chakrajutsu.client;

import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.entity.ModEntities;
import net.chakrajutsu.jutsu.HandSeal;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

// Шина (MOD/GAME) определяется NeoForge автоматически по типу события.
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class ClientSetup {
    public static final String CATEGORY = "key.categories.chakrajutsu";

    /** Удерживать — открыто радиальное меню печатей, отпустить — печати сложены. */
    public static final KeyMapping SEAL_MENU = new KeyMapping("key.chakrajutsu.seal_menu",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    /** Удерживать — копить чакру в ногах (с Shift — в туловище), для движения и защиты. */
    public static final KeyMapping CHAKRA_INFUSE = new KeyMapping("key.chakrajutsu.chakra_infuse",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    /**
     * Рывок в воздухе. По умолчанию та же клавиша, что и чакра в ноги: рывок — когда её отпускаешь в воздухе, как раньше.
     * Назначена другая клавиша — рывок по её нажатию (чакрой, что уже в ногах), а отпускание клавиши чакры рывка не делает.
     */
    public static final KeyMapping AIR_DASH = new KeyMapping("key.chakrajutsu.air_dash",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);

    /** Рывок — отпусканием клавиши чакры в ноги (рывку не назначена своя клавиша). */
    public static boolean dashOnRelease() {
        return AIR_DASH.getKey().equals(CHAKRA_INFUSE.getKey()) && AIR_DASH.getKeyModifier() == CHAKRA_INFUSE.getKeyModifier();
    }

    /**
     * Удерживать — вливать чакру в сложенную технику, отпустить — применить. Можно назначить ту же клавишу, что и для
     * движения: тогда чакра идёт в технику, если она сложена, иначе в тело.
     */
    public static final KeyMapping CHAKRA_TECHNIQUE = new KeyMapping("key.chakrajutsu.chakra_technique",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CATEGORY);
    /** Рассеять свои техники: клоны, туман, сложенные печати. */
    public static final KeyMapping DISPEL = new KeyMapping("key.chakrajutsu.dispel",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, CATEGORY);

    /** Рассеять только своих клонов: чакра в теле, туман и сложенные печати остаются. */
    public static final KeyMapping DISPEL_CLONES = new KeyMapping("key.chakrajutsu.dispel_clones",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, CATEGORY);

    /** Зажата вместе с клавишей чакры — чакра течёт в глаза. */
    public static final KeyMapping EYES = new KeyMapping("key.chakrajutsu.eyes",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, CATEGORY);
    /** Предмет из руки — в зубы, из зубов — в руку (item.Teeth). */
    public static final KeyMapping TEETH = new KeyMapping("key.chakrajutsu.teeth",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATEGORY);
    /** Меню мода: клан, экран, кровь, клавиши; в лотосе — изученные техники (ModMenuScreen). */
    public static final KeyMapping CLAN = new KeyMapping("key.chakrajutsu.clan",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATEGORY);

    /** Тайдзюцу: атака и защита (по умолчанию ЛКМ и ПКМ; в бою ванильные ничего не делают). Новые имена — чтобы сохранённые в 0.8.0 клавиши не держали старый порядок. */
    public static final KeyMapping DUEL_ATTACK = new KeyMapping("key.chakrajutsu.taijutsu_attack",
            InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT, CATEGORY);
    public static final KeyMapping DUEL_DEFEND = new KeyMapping("key.chakrajutsu.taijutsu_defend",
            InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_RIGHT, CATEGORY);
    /** Тайдзюцу: подброс ногой — метка на подбородке, долгий откат; не отбил — взлетает (AirCombo). По умолчанию D: короткое нажатие — удар, удержание — шаг. */
    public static final KeyMapping DUEL_LAUNCH = new KeyMapping("key.chakrajutsu.taijutsu_launch",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_D, CATEGORY);
    /** Тайдзюцу: апперкот — метка на подбородке, откат общий с подбросом; не отбил — оглушён на секунду. По умолчанию A. */
    public static final KeyMapping DUEL_UPPERCUT = new KeyMapping("key.chakrajutsu.taijutsu_uppercut",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_A, CATEGORY);
    /** Тайдзюцу: захват и бросок — метка на груди, откат общий с подбросом; не отбил — летит через плечо туда, куда смотришь. По умолчанию W. */
    public static final KeyMapping DUEL_THROW = new KeyMapping("key.chakrajutsu.taijutsu_throw",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_W, CATEGORY);
    /** Тайдзюцу: подсечка — метка на голенях, откат общий; не отбил — сбит с ног. По умолчанию S. */
    public static final KeyMapping DUEL_SWEEP = new KeyMapping("key.chakrajutsu.taijutsu_sweep",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_S, CATEGORY);
    /** Отскок в темпе без чакры (по умолчанию ЛКМ). Прыжок в окне темпа — отскок на чакре ног. */
    public static final KeyMapping TEMPO = new KeyMapping("key.chakrajutsu.tempo",
            InputConstants.Type.MOUSE, GLFW.GLFW_MOUSE_BUTTON_LEFT, CATEGORY);

    /** Вид из-за плеча (0.9.1.6, хозяин 25.12): включить и выключить, по умолчанию F6 (в ванили 1.21.1 и у F3+F6 она свободна). Раньше вид был третьим шагом F5. */
    public static final KeyMapping SHOULDER_VIEW = new KeyMapping("key.chakrajutsu.shoulder_view",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F6, CATEGORY);

    /** Трасса: сорвался — заново, к последней пройденной отметке или на старт (по умолчанию Backspace). */
    public static final KeyMapping COURSE_RETRY = new KeyMapping("key.chakrajutsu.course_retry",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_BACKSPACE, CATEGORY);

    /** Печати с клавиатуры — работают внутри меню печатей (по умолчанию 1…9, 0, -, =). */
    public static final KeyMapping[] SEAL_KEYS = new KeyMapping[HandSeal.values().length];
    private static final int[] SEAL_DEFAULTS = {
            GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_5, GLFW.GLFW_KEY_6,
            GLFW.GLFW_KEY_7, GLFW.GLFW_KEY_8, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_0, GLFW.GLFW_KEY_MINUS, GLFW.GLFW_KEY_EQUAL};

    static {
        for (HandSeal s : HandSeal.values()) {
            SEAL_KEYS[s.ordinal()] = new KeyMapping("key.chakrajutsu.seal." + s.name().toLowerCase(Locale.ROOT),
                    KeyConflictContext.GUI, InputConstants.Type.KEYSYM, SEAL_DEFAULTS[s.ordinal()], CATEGORY);
        }
    }

    /**
     * Клавиши мода не регистрируются во вкладке «Управление» (там многие нарочно совпадают с ванильными и горели бы красным):
     * у них своё окно (ModKeysScreen) и свой файл (ModKeys). Нажимаются они так же — KeyMapping сам попадает в общий список клавиш.
     */
    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        ModKeys.load();
    }

    /**
     * Листик чакры в руке дрожит, пока в него вливают чакру, и сильнее к концу. Отозвался — пару секунд своё движение стихии вместо частиц:
     * огонь — съёживается и чуть поднимается, ветер — дёргается в стороны, молния — мелко бьётся, земля — оседает вниз, вода — обвисает.
     */
    @SubscribeEvent
    public static void onClientExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        event.registerItem(PaperTrain.paperPose(), net.minecraft.world.item.Items.PAPER); // 0.9.1.10: лист бумаги перед глазами виден и другим
        event.registerItem(new net.neoforged.neoforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public boolean applyForgeHandTransform(com.mojang.blaze3d.vertex.PoseStack pose, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm,
                    net.minecraft.world.item.ItemStack stack, float partial, float equip, float swing) {
                float t = (player.tickCount + partial) * 2.3f;
                if (player.isUsingItem() && player.getUseItem() == stack) {
                    float held = Math.min(1f, (player.getTicksUsingItem() + partial) / net.chakrajutsu.item.ChakraPaperItem.USE_TICKS);
                    float k = 0.004f + 0.012f * held;
                    pose.translate(Math.sin(t * 3.1) * k, Math.sin(t * 4.7) * k, 0);
                    return false;
                }
                Long until = stack.get(net.chakrajutsu.item.KunaiLook.PAPER_UNTIL.get());
                net.chakrajutsu.chakra.Nature n = net.chakrajutsu.item.ChakraPaperItem.shown(stack);
                if (until == null || n == net.chakrajutsu.chakra.Nature.NONE || player.level() == null) return false;
                float left = net.minecraft.util.Mth.clamp((until - player.level().getGameTime() - partial) / net.chakrajutsu.item.ChakraPaperItem.SHOW_TICKS, 0f, 1f), age = 1f - left;
                float in = Math.min(1f, age * 6f); // отклик — сразу, за первые тики
                switch (n) {
                    case FIRE -> { float s = 1f - 0.25f * in; pose.translate(0, 0.05f * in, 0); pose.scale(s, s, s); }
                    case WIND -> pose.translate(Math.signum(Math.sin(t * 1.7)) * 0.03f * in * left, 0, 0);
                    case LIGHTNING -> { float k = 0.02f * left; pose.translate(Math.sin(t * 9.1) * k, Math.sin(t * 7.3) * k, 0); }
                    case EARTH -> pose.translate(0, -0.08f * in, 0);
                    case WATER -> pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(18f * in));
                    default -> { }
                }
                return false;
            }
        }, net.chakrajutsu.item.ModItems.CHAKRA_PAPER.get());
    }

    @SubscribeEvent
    public static void onClientSetup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        net.chakrajutsu.item.ShinobiJournalItem.openScreen = JournalScreen::open;
        event.enqueueWork(() -> {
            // Вид куная (скин) и покраска обмотки: модель выбирается по свойствам предмета (models/item/kunai.json, overrides).
            for (var item : new net.minecraft.world.item.Item[]{net.chakrajutsu.item.ModItems.KUNAI.get(), net.chakrajutsu.item.ModItems.IRON_KUNAI.get()}) {
                net.minecraft.client.renderer.item.ItemProperties.register(item, net.chakrajutsu.ChakraJutsuMod.id("skin"),
                        (stack, level, entity, seed) -> net.chakrajutsu.item.KunaiLook.skin(stack));
                net.minecraft.client.renderer.item.ItemProperties.register(item, net.chakrajutsu.ChakraJutsuMod.id("dyed"),
                        (stack, level, entity, seed) -> stack.has(net.minecraft.core.component.DataComponents.DYED_COLOR) ? 1f : 0f);
            }
            // Листик чакры: клочки после отклика — картинка стихии (models/item/chakra_paper.json, overrides; 1 огонь … 5 вода).
            net.minecraft.client.renderer.item.ItemProperties.register(net.chakrajutsu.item.ModItems.CHAKRA_PAPER.get(), net.chakrajutsu.ChakraJutsuMod.id("nature"),
                    (stack, level, entity, seed) -> net.chakrajutsu.item.ChakraPaperItem.shown(stack).ordinal());
        });
    }

    /** Обмотка окрашенного куная (слой 1) — цвет красителя; без краски слоя нет (своя картинка). */
    @SubscribeEvent
    public static void itemColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 1 ? 0xFF000000 | net.minecraft.world.item.component.DyedItemColor.getOrDefault(stack, 0xFFFFFF) : -1,
                net.chakrajutsu.item.ModItems.KUNAI.get(), net.chakrajutsu.item.ModItems.IRON_KUNAI.get());
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.CLONE.get(), CloneRenderer::new);
        event.registerEntityRenderer(ModEntities.KUNAI.get(), KunaiRenderer::new);
        event.registerEntityRenderer(ModEntities.DUMMY.get(), DummyRenderer::new);
        event.registerEntityRenderer(ModEntities.TARGET_MARK.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerBlockEntityRenderer(net.chakrajutsu.course.ModBlocks.COURSE_GATE.get(), CourseGateRenderer::new);
    }

    /** Нажата ли клавиша физически (KeyMapping.isDown не обновляется, пока открыт экран). */
    public static boolean isHeld(KeyMapping mapping) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        InputConstants.Key key = mapping.getKey();
        if (key.getValue() == InputConstants.UNKNOWN.getValue()) return false;
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
        }
        return InputConstants.isKeyDown(window, key.getValue());
    }

    private ClientSetup() {}
}
