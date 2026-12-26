package com.example;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class PotionThrow implements ClientModInitializer {
    private static KeyMapping key;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Меню зелий", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "Potion Throw"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                if (client.player != null && client.screen == null && client.hasSingleplayerServer()) {
                    Wheel wheel = new Wheel(client.player.getInventory());
                    if (!wheel.potions.isEmpty()) client.setScreen(wheel);
                }
            }
        });
    }

    private static class Wheel extends Screen {
        private static final int OUTER = 90;
        private static final int INNER = 50;
        final List<ItemStack> potions = new ArrayList<>();
        private final List<Integer> slots = new ArrayList<>();
        private final List<Integer> counts = new ArrayList<>();
        private int selected = -1;

        Wheel(Inventory inventory) {
            super(Component.literal("Зелья"));
            for (int slot = 0; slot < 36; slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION)) continue;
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

            g.drawCenteredString(font, "Наведи на зелье и отпусти клавишу", cx, cy + OUTER + 18, 0xFFAAAAAA);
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
            if (choice >= 0) throwPotion(client, slots.get(choice));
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
