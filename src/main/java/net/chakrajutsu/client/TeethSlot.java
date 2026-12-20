package net.chakrajutsu.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.chakrajutsu.ChakraJutsuMod;
import net.chakrajutsu.item.Teeth;
import net.chakrajutsu.network.TeethActionPayload;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Слот «в зубах» на экране инвентаря: над слотом второй руки (в творческом — слева от него). Это не слот меню — рисует и ловит щелчки
 * сам, чтобы не сдвигать нумерацию ванильных слотов; меняет предметы сервер (item.Teeth).
 */
@EventBusSubscriber(modid = ChakraJutsuMod.MODID, value = Dist.CLIENT)
public final class TeethSlot {
    private static final ResourceLocation FRAME = ResourceLocation.withDefaultNamespace("container/slot");
    private static final ResourceLocation EMPTY = ChakraJutsuMod.id("textures/gui/teeth_slot.png");
    /** Уже этого окно инвентаря с открытой книгой рецептов не показывает само тело и слоты (как в ванилле). */
    private static final int NARROW = 379;

    private static final ResourceLocation HOTBAR = ResourceLocation.withDefaultNamespace("hud/hotbar_offhand_right");
    /** Ширина ванильной ячейки второй руки у хотбара и места индикатора атаки рядом с ним. */
    private static final int CELL = 29, ATTACK = 24;

    /** Что в зубах — ячейкой справа от хотбара, как вторая рука слева; пусто — ячейки нет. */
    static void renderHotbar(GuiGraphics g, net.minecraft.client.DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || !(mc.getCameraEntity() instanceof net.minecraft.world.entity.player.Player p) || p.isSpectator()) return;
        ItemStack in = TeethItem.slot(p);
        if (in.isEmpty()) return;
        boolean left = p.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
        drawHotbar(g, in, g.guiWidth() / 2 + 91 + aside(left, !p.getOffhandItem().isEmpty(), mc.options.attackIndicator().get() == net.minecraft.client.AttackIndicatorStatus.HOTBAR), g.guiHeight());
    }

    /** На сколько отступить от хотбара: у левши справа вторая рука, у правши — индикатор атаки, если он включён у хотбара. */
    static int aside(boolean lefty, boolean offhand, boolean indicator) {
        return lefty ? offhand ? CELL : 0 : indicator ? ATTACK : 0;
    }

    static void drawHotbar(GuiGraphics g, ItemStack in, int x, int bottom) {
        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        g.blitSprite(HOTBAR, x, bottom - 23, CELL, 24);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
        g.renderItem(in, x + 10, bottom - 19);
        g.renderItemDecorations(Minecraft.getInstance().font, in, x + 10, bottom - 19);
    }

    /** Место слота относительно угла инвентаря или null — этого слота на экране нет. */
    private static int[] place(Screen s) {
        if (s instanceof InventoryScreen i) return i.width < NARROW && i.getRecipeBookComponent().isVisible() ? null : new int[]{77, 44};
        return s instanceof CreativeModeInventoryScreen c && c.isInventoryOpen() ? new int[]{17, 20} : null;
    }

    private static boolean over(AbstractContainerScreen<?> s, int[] at, double x, double y) {
        double dx = x - s.getGuiLeft() - at[0], dy = y - s.getGuiTop() - at[1];
        return dx >= -1 && dx < 17 && dy >= -1 && dy < 17;
    }

    @SubscribeEvent
    public static void onForeground(ContainerScreenEvent.Render.Foreground event) {
        AbstractContainerScreen<?> s = event.getContainerScreen();
        int[] at = place(s);
        if (at == null) return;
        GuiGraphics g = event.getGuiGraphics();
        ItemStack in = TeethItem.slot(Minecraft.getInstance().player);
        g.blitSprite(FRAME, at[0] - 1, at[1] - 1, 18, 18);
        if (in.isEmpty()) g.blit(EMPTY, at[0], at[1], 0, 0, 16, 16, 16, 16);
        else {
            g.renderItem(in, at[0], at[1]);
            g.renderItemDecorations(Minecraft.getInstance().font, in, at[0], at[1]);
        }
        if (over(s, at, event.getMouseX(), event.getMouseY())) AbstractContainerScreen.renderSlotHighlight(g, at[0], at[1], 0);
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        int[] at = place(event.getScreen());
        if (at == null || !(event.getScreen() instanceof AbstractContainerScreen<?> s) || !s.getMenu().getCarried().isEmpty()
                || !over(s, at, event.getMouseX(), event.getMouseY())) return;
        Minecraft mc = Minecraft.getInstance();
        ItemStack in = TeethItem.slot(mc.player);
        if (in.isEmpty()) {
            event.getGuiGraphics().renderTooltip(mc.font, mc.font.split(Component.translatable("gui.chakrajutsu.teeth",
                    ClientSetup.TEETH.getTranslatedKeyMessage()), 200), event.getMouseX(), event.getMouseY());
        } else event.getGuiGraphics().renderTooltip(mc.font, in, event.getMouseX(), event.getMouseY());
    }

    @SubscribeEvent
    public static void onClick(ScreenEvent.MouseButtonPressed.Pre event) {
        int[] at = place(event.getScreen());
        if (at == null || !(event.getScreen() instanceof AbstractContainerScreen<?> s) || !over(s, at, event.getMouseX(), event.getMouseY())) return;
        event.setCanceled(true);
        if (event.getButton() > 1) return;
        ItemStack carried = s.getMenu().getCarried(), in = TeethItem.slot(Minecraft.getInstance().player);
        if (Screen.hasShiftDown()) {
            send(TeethActionPayload.QUICK, ItemStack.EMPTY);
        } else if (s instanceof CreativeModeInventoryScreen) {
            if (!carried.isEmpty() && !Teeth.fits(carried)) return;
            send(TeethActionPayload.CREATIVE, carried.copy());
            s.getMenu().setCarried(in.copy());
        } else send(TeethActionPayload.CLICK, ItemStack.EMPTY);
    }

    /** Клавиша: предмет в руке и предмет в зубах меняются местами. */
    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (ClientSetup.TEETH.consumeClick()) {
            if (mc.player != null && mc.screen == null && !ClientState.faint && !SealWheel.active()) send(TeethActionPayload.HAND, ItemStack.EMPTY);
        }
    }

    /** ПКМ в воздух пустой рукой — взять предмет из зубов. */
    @SubscribeEvent
    public static void onEmptyClick(PlayerInteractEvent.RightClickEmpty event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getEntity() != Minecraft.getInstance().player || TeethItem.slot(event.getEntity()).isEmpty()) return;
        send(TeethActionPayload.TAKE, ItemStack.EMPTY);
    }

    private static void send(int kind, ItemStack s) {
        PacketDistributor.sendToServer(new TeethActionPayload(kind, s, 0));
    }

    /**
     * Клавиша зубов над ячейкой любого окна — как ванильная «взять во вторую руку»: предмет уходит в зубы, а в пустую ячейку ложится то, что в
     * зубах. Над самим слотом зубов так же работают ванильные клавиши второй руки и хотбара. После окна: набираешь текст в поиске — не сработает.
     */
    @SubscribeEvent
    public static void onKey(ScreenEvent.KeyPressed.Post event) {
        if (press(event.getScreen(), k -> k.matches(event.getKeyCode(), event.getScanCode()))) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onMouseKey(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() > 1 && press(event.getScreen(), k -> k.matchesMouse(event.getButton()))) event.setCanceled(true);
    }

    private static boolean press(Screen screen, java.util.function.Predicate<net.minecraft.client.KeyMapping> key) {
        Minecraft mc = Minecraft.getInstance();
        if (!(screen instanceof AbstractContainerScreen<?> s) || mc.player == null || !s.getMenu().getCarried().isEmpty()) return false;
        int[] at = place(screen);
        double x = mc.mouseHandler.xpos() * mc.getWindow().getGuiScaledWidth() / mc.getWindow().getScreenWidth(),
                y = mc.mouseHandler.ypos() * mc.getWindow().getGuiScaledHeight() / mc.getWindow().getScreenHeight();
        if (at != null && over(s, at, x, y)) {
            int bag = key.test(mc.options.keySwapOffhand) ? net.minecraft.world.entity.player.Inventory.SLOT_OFFHAND : -1;
            for (int i = 0; i < 9; i++) if (key.test(mc.options.keyHotbarSlots[i])) bag = i;
            if (bag < 0) return false;
            PacketDistributor.sendToServer(new TeethActionPayload(TeethActionPayload.BAG, ItemStack.EMPTY, bag));
            return true;
        }
        var slot = s.getSlotUnderMouse();
        if (slot == null || !key.test(ClientSetup.TEETH)) return false;
        if (slot.container == mc.player.getInventory()) {
            PacketDistributor.sendToServer(new TeethActionPayload(TeethActionPayload.BAG, ItemStack.EMPTY, slot.getContainerSlot()));
        } else if (s instanceof CreativeModeInventoryScreen) { // вещь из творческого списка: её копия — в зубы
            if (Teeth.fits(slot.getItem())) send(TeethActionPayload.CREATIVE, slot.getItem().copyWithCount(1));
        } else PacketDistributor.sendToServer(new TeethActionPayload(TeethActionPayload.SLOT, ItemStack.EMPTY, slot.index));
        return true;
    }

    private TeethSlot() {}
}
