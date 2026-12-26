package com.example;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

public class PotionThrow implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "Бросить зелье", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, "Potion Throw"));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.consumeClick()) {
                throwPotion(client);
            }
        });
    }

    private void throwPotion(Minecraft client) {
        LocalPlayer player = client.player;
        // Только одиночная игра и свой мир по локальной сети
        if (player == null || client.gameMode == null || !client.hasSingleplayerServer()) return;

        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.is(Items.SPLASH_POTION) && !stack.is(Items.LINGERING_POTION)) continue;

            int oldSlot = inventory.selected;
            float oldPitch = player.getXRot();

            inventory.selected = slot;
            player.setXRot(90.0F); // смотрим под ноги
            client.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            player.swing(InteractionHand.MAIN_HAND);

            player.setXRot(oldPitch);
            inventory.selected = oldSlot;
            return;
        }
    }
}
