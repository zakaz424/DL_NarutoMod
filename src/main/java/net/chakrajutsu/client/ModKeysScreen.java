package net.chakrajutsu.client;

import java.util.Collections;
import java.util.List;

import com.google.common.collect.ImmutableList;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ComponentPath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.navigation.FocusNavigationEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.neoforge.client.settings.KeyModifier;

/**
 * Окно клавиш мода — как ванильное «Управление → Привязки», но только для клавиш Chakra & Jutsu. Красным отмечены только
 * совпадения внутри мода, и не те, что нарочно на одной клавише (ModKeys.together). С ванильными клавишами совпадать можно:
 * ЛКМ, ПКМ, Shift у мода работают поверх них, как и раньше.
 */
public final class ModKeysScreen extends Screen {
    private static final int TOP = 32, BOTTOM = 36;
    private final Screen parent;
    KeyMapping selected;
    private KeyList list;
    private Button resetAll;
    private InputConstants.Key lastKey = InputConstants.UNKNOWN, lastModifier = InputConstants.UNKNOWN;
    private boolean keyHeld, modifierHeld;

    public ModKeysScreen(Screen parent) {
        super(Component.translatable("screen.chakrajutsu.keys"));
        this.parent = parent;
    }

    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ModKeysScreen(mc.screen));
    }

    @Override
    protected void init() {
        list = addRenderableWidget(new KeyList(minecraft, width, height - TOP - BOTTOM, TOP));
        resetAll = addRenderableWidget(Button.builder(Component.translatable("controls.resetAll"), b -> {
            for (KeyMapping k : ModKeys.all()) k.setToDefault();
            changed();
        }).bounds(width / 2 - 155, height - 28, 150, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 + 5, height - 28, 150, 20).build());
    }

    private void changed() {
        KeyMapping.resetMapping();
        ModKeys.save();
        list.refresh();
    }

    @Override
    public void onClose() {
        ModKeys.save();
        minecraft.setScreen(parent);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        resetAll.active = ModKeys.all().stream().anyMatch(k -> !k.isDefault());
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(font, title, width / 2, 8, 0xFFFFFF);
        g.drawCenteredString(font, Component.translatable("screen.chakrajutsu.keys.hint").withStyle(ChatFormatting.GRAY), width / 2, 19, 0xAAAAAA);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (selected == null) return super.mouseClicked(mouseX, mouseY, button);
        selected.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.Type.MOUSE.getOrCreate(button));
        selected = null;
        changed();
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (selected == null) return super.keyPressed(keyCode, scanCode, modifiers);
        InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
        if (lastModifier == InputConstants.UNKNOWN && KeyModifier.isKeyCodeModifier(key)) {
            lastModifier = key;
            modifierHeld = true;
        } else {
            lastKey = key;
            keyHeld = true;
        }
        return true;
    }

    /** Как в ванильном окне NeoForge: клавиша ставится, когда всё отпущено; Shift+R — с модификатором, один Shift — сам по себе. */
    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (selected == null || Minecraft.ON_OSX && scanCode == 63) return super.keyReleased(keyCode, scanCode, modifiers);
        if (keyCode == InputConstants.KEY_ESCAPE) {
            selected.setKeyModifierAndCode(KeyModifier.NONE, InputConstants.UNKNOWN); // Esc — снять клавишу
        } else {
            InputConstants.Key key = InputConstants.getKey(keyCode, scanCode);
            if (lastKey.equals(key)) keyHeld = false;
            else if (lastModifier.equals(key)) modifierHeld = false;
            if (keyHeld || modifierHeld) return true;
            if (!lastKey.equals(InputConstants.UNKNOWN)) selected.setKeyModifierAndCode(KeyModifier.getKeyModifier(lastModifier), lastKey);
            else selected.setKeyModifierAndCode(KeyModifier.NONE, lastModifier);
        }
        lastKey = lastModifier = InputConstants.UNKNOWN;
        keyHeld = modifierHeld = false;
        selected = null;
        changed();
        return true;
    }

    private final class KeyList extends ContainerObjectSelectionList<KeyList.Entry> {
        KeyList(Minecraft mc, int width, int height, int top) {
            super(mc, width, height, top, 20);
            List<KeyMapping> keys = ModKeys.all();
            addEntry(new Header(Component.translatable("screen.chakrajutsu.keys.moves")));
            for (KeyMapping k : keys) {
                if (k == ClientSetup.SEAL_KEYS[0]) addEntry(new Header(Component.translatable("screen.chakrajutsu.keys.seals")));
                addEntry(new KeyEntry(k));
            }
        }

        void refresh() {
            children().forEach(Entry::refresh);
        }

        @Override
        public int getRowWidth() {
            return 360;
        }

        abstract class Entry extends ContainerObjectSelectionList.Entry<Entry> {
            abstract void refresh();
        }

        final class Header extends Entry {
            private final Component name;

            Header(Component name) {
                this.name = name;
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovering, float partialTick) {
                g.drawString(minecraft.font, name, KeyList.this.width / 2 - minecraft.font.width(name) / 2, top + height - 10, 0xFFFFFF, false);
            }

            @Override
            public ComponentPath nextFocusPath(FocusNavigationEvent event) {
                return null;
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return Collections.emptyList();
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return ImmutableList.of(new NarratableEntry() {
                    @Override
                    public NarrationPriority narrationPriority() {
                        return NarrationPriority.HOVERED;
                    }

                    @Override
                    public void updateNarration(NarrationElementOutput out) {
                        out.add(NarratedElementType.TITLE, name);
                    }
                });
            }

            @Override
            void refresh() {
            }
        }

        final class KeyEntry extends Entry {
            private final KeyMapping key;
            private final Component name;
            private final Button change, reset;
            private boolean clash;

            KeyEntry(KeyMapping key) {
                this.key = key;
                this.name = Component.translatable(key.getName());
                change = Button.builder(name, b -> {
                    selected = key;
                    refresh();
                }).bounds(0, 0, 95, 20).build();
                reset = Button.builder(Component.translatable("controls.reset"), b -> {
                    key.setToDefault();
                    changed();
                }).bounds(0, 0, 50, 20).build();
                refresh();
            }

            @Override
            public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovering, float partialTick) {
                int x = left + width - reset.getWidth();
                reset.setPosition(x, top - 2);
                reset.render(g, mouseX, mouseY, partialTick);
                change.setPosition(x - 5 - change.getWidth(), top - 2);
                change.render(g, mouseX, mouseY, partialTick);
                int room = change.getX() - left - 8;
                var text = minecraft.font.substrByWidth(name, room);
                g.drawString(minecraft.font, net.minecraft.locale.Language.getInstance().getVisualOrder(text), left, top + height / 2 - 4, 0xFFFFFF);
                if (minecraft.font.width(name) > room && hovering && mouseX < change.getX()) g.renderTooltip(minecraft.font, name, mouseX, mouseY);
                if (clash) g.fill(change.getX() - 6, top - 1, change.getX() - 3, top + height, 0xFFFF0000);
            }

            @Override
            public List<? extends GuiEventListener> children() {
                return ImmutableList.of(change, reset);
            }

            @Override
            public List<? extends NarratableEntry> narratables() {
                return ImmutableList.of(change, reset);
            }

            @Override
            void refresh() {
                for (Entry e : KeyList.this.children()) if (e != this && e instanceof KeyEntry k) k.recheck();
                recheck();
            }

            void recheck() {
                change.setMessage(key.getTranslatedKeyMessage());
                reset.active = !key.isDefault();
                clash = false;
                MutableComponent with = Component.empty();
                if (!key.isUnbound()) for (KeyMapping other : ModKeys.all()) {
                    if (other == key || ModKeys.together(key, other)) continue;
                    if (!(key.same(other) && key.getKeyConflictContext().conflicts(other.getKeyConflictContext())) && !other.hasKeyModifierConflict(key)) continue;
                    if (clash) with.append(", ");
                    clash = true;
                    with.append(Component.translatable(other.getName()));
                }
                if (clash) {
                    change.setMessage(Component.literal("[ ").append(change.getMessage().copy().withStyle(ChatFormatting.WHITE)).append(" ]").withStyle(ChatFormatting.RED));
                    change.setTooltip(Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds", with)));
                } else change.setTooltip(null);
                if (selected == key) change.setMessage(Component.literal("> ").append(change.getMessage().copy().withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                        .append(" <").withStyle(ChatFormatting.YELLOW));
            }
        }
    }
}
