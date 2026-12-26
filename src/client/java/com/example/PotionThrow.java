package com.example;

import com.mojang.blaze3d.platform.InputConstants;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class PotionThrow implements ClientModInitializer {
    private static KeyMapping key;
    private static boolean menuOn = true;
    private static boolean small = true;
    private static boolean lingering = true;
    private static boolean walk = true;

    // бросок и ходьба с меню: свой мир или разрешение от сервера
    private static boolean allowed() {
        return Minecraft.getInstance().hasSingleplayerServer()
                || ClientPlayNetworking.canSend(ResourceLocation.fromNamespaceAndPath("potionthrow", "allow"));
    }

    private static Path config() {
        return FabricLoader.getInstance().getConfigDir().resolve("potionthrow.properties");
    }

    private static void load() {
        Properties p = new Properties();
        try (Reader reader = Files.newBufferedReader(config())) {
            p.load(reader);
        } catch (IOException ignored) {
            // файла ещё нет
        }
        menuOn = Boolean.parseBoolean(p.getProperty("menu", "true"));
        small = Boolean.parseBoolean(p.getProperty("small", "true"));
        lingering = Boolean.parseBoolean(p.getProperty("lingering", "true"));
        walk = Boolean.parseBoolean(p.getProperty("walk", "true"));
    }

    private static void save() {
        Properties p = new Properties();
        p.setProperty("menu", String.valueOf(menuOn));
        p.setProperty("small", String.valueOf(small));
        p.setProperty("lingering", String.valueOf(lingering));
        p.setProperty("walk", String.valueOf(walk));
        try (Writer writer = Files.newBufferedWriter(config())) {
            p.store(writer, null);
        } catch (IOException ignored) {
            // настройки останутся до выхода из игры
        }
    }

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Меню зелий", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "Potion Throw"));

        load();
        KeyMapping settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Настройки", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "Potion Throw"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (settingsKey.consumeClick()) {
                if (client.screen == null) client.setScreen(new Settings());
            }
            while (key.consumeClick()) {
                // меню только показывает зелья, поэтому открывается везде
                if (client.player != null && client.screen == null && menuOn) {
                    Wheel wheel = new Wheel(client.player.getInventory());
                    if (!wheel.potions.isEmpty()) client.setScreen(wheel);
                }
            }
        });
    }

    private static class Wheel extends Screen {
        private final int OUTER = small ? 65 : 90;
        private final int INNER = small ? 35 : 50;
        final List<ItemStack> potions = new ArrayList<>();
        private final List<Integer> slots = new ArrayList<>();
        private final List<Integer> counts = new ArrayList<>();
        private int selected = -1;

        Wheel(Inventory inventory) {
            super(Component.literal("Зелья"));
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.is(Items.SPLASH_POTION) && !(lingering && stack.is(Items.LINGERING_POTION))) continue;
                int same = -1;
                for (int i = 0; i < potions.size(); i++) {
                    if (ItemStack.isSameItemSameComponents(potions.get(i), stack)) same = i;
                }
                if (same >= 0) {
                    counts.set(same, counts.get(same) + stack.getCount());
                } else if (potions.size() < 8) {
                    potions.add(stack.copy());
                    slots.add(slot);
                    counts.add(stack.getCount());
                }
            }
        }

        // номер сектора под точкой (dx, dy от центра), первый сектор сверху
        private int sector(double dx, double dy) {
            double step = Math.PI * 2 / potions.size();
            double angle = Math.atan2(dx, -dy) + step / 2;
            if (angle < 0) angle += Math.PI * 2;
            return (int) (angle / step) % potions.size();
        }

        @Override
        public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
            g.fill(0, 0, width, height, 0x60000000);
        }

        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
            super.render(g, mouseX, mouseY, delta);
            int cx = width / 2;
            int cy = height / 2;
            double mx = mouseX - cx;
            double my = mouseY - cy;
            selected = Math.hypot(mx, my) < INNER ? -1 : sector(mx, my);

            for (int x = -OUTER; x < OUTER; x += 2) {
                for (int y = -OUTER; y < OUTER; y += 2) {
                    double distance = Math.hypot(x + 1, y + 1);
                    if (distance < INNER || distance > OUTER) continue;
                    int color = sector(x + 1, y + 1) == selected ? 0xD08A6CFF
                            : sector(x + 1, y + 1) % 2 == 0 ? 0xB0201830 : 0xB0302445;
                    g.fill(cx + x, cy + y, cx + x + 2, cy + y + 2, color);
                }
            }

            double step = Math.PI * 2 / potions.size();
            for (int i = 0; i < potions.size(); i++) {
                int x = cx + (int) (Math.sin(i * step) * (INNER + OUTER) / 2);
                int y = cy - (int) (Math.cos(i * step) * (INNER + OUTER) / 2);
                g.renderItem(potions.get(i), x - 8, y - 12);
                g.drawCenteredString(font, String.valueOf(counts.get(i)), x, y + 6, 0xFFFFFFFF);
            }

            g.drawCenteredString(font, allowed() ? "Наведи на зелье и отпусти клавишу" : "Только просмотр: сервер не разрешил бросок", cx, cy + OUTER + 18, 0xFFAAAAAA);
            if (selected >= 0) {
                g.drawCenteredString(font, potions.get(selected).getHoverName(), cx, cy + OUTER + 6, 0xFFFFFFFF);
                g.renderTooltip(font, potions.get(selected), mouseX, mouseY);
            }
        }

        @Override
        public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
            if (key.matches(keyCode, scanCode)) {
                finish();
                return true;
            }
            return super.keyReleased(keyCode, scanCode, modifiers);
        }

        @Override
        public boolean mouseReleased(double x, double y, int button) {
            if (key.matchesMouse(button)) {
                finish();
                return true;
            }
            return super.mouseReleased(x, y, button);
        }

        private void finish() {
            Minecraft client = Minecraft.getInstance();
            int choice = selected;
            onClose();
            if (choice >= 0 && allowed()) throwPotion(client, slots.get(choice));
        }

        // с открытым меню можно ходить, прыгать и бежать
        @Override
        public void tick() {
            if (!walk || !allowed()) return;
            hold(minecraft.options.keyUp);
            hold(minecraft.options.keyDown);
            hold(minecraft.options.keyLeft);
            hold(minecraft.options.keyRight);
            hold(minecraft.options.keyJump);
            if (!minecraft.options.toggleSprint().get()) hold(minecraft.options.keySprint);
        }

        private void hold(KeyMapping mapping) {
            InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(mapping);
            if (bound.getType() != InputConstants.Type.KEYSYM) return;
            mapping.setDown(InputConstants.isKeyDown(minecraft.getWindow().getWindow(), bound.getValue()));
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private static class Settings extends Screen {
        Settings() {
            super(Component.literal("Настройки Potion Throw"));
        }

        @Override
        protected void init() {
            toggle(0, "Меню зелий", () -> menuOn, () -> menuOn = !menuOn);
            toggle(1, "Маленький круг", () -> small, () -> small = !small);
            toggle(2, "Оседающие зелья", () -> lingering, () -> lingering = !lingering);
            toggle(3, "Ходьба с меню (нужно разрешение)", () -> walk, () -> walk = !walk);
        }

        private void toggle(int row, String name, BooleanSupplier value, Runnable flip) {
            Supplier<Component> label = () -> Component.literal(name + ": " + (value.getAsBoolean() ? "вкл" : "выкл"));
            addRenderableWidget(Button.builder(label.get(), button -> {
                flip.run();
                button.setMessage(label.get());
                save();
            }).bounds(width / 2 - 120, height / 2 - 50 + row * 24, 240, 20).build());
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private static void throwPotion(Minecraft client, int slot) {
        LocalPlayer player = client.player;
        if (player == null || client.gameMode == null) return;

        Inventory inventory = player.getInventory();
        int hand = inventory.selected;
        float pitch = player.getXRot();
        boolean fromBackpack = slot >= 9;

        if (fromBackpack) swap(client, player, slot, hand);
        else inventory.selected = slot;

        player.setXRot(90.0F); // под ноги
        client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
        player.swing(InteractionHand.MAIN_HAND);
        player.setXRot(pitch);

        if (fromBackpack) swap(client, player, slot, hand);
        else inventory.selected = hand;
    }

    private static void swap(Minecraft client, LocalPlayer player, int slot, int hotbar) {
        client.gameMode.handleInventoryMouseClick(
                player.inventoryMenu.containerId, slot, hotbar, ClickType.SWAP, player);
    }
}
