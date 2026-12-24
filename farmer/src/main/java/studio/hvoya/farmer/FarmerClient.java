package studio.hvoya.farmer;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class FarmerClient implements ClientModInitializer {
    public static final Farmer FARMER = new Farmer();

    private static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("hvoya_farmer", "main"));

    public static final KeyMapping TOGGLE = new KeyMapping(
            "key.hvoya_farmer.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    public static final KeyMapping BONE_MEAL = new KeyMapping(
            "key.hvoya_farmer.bone_meal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATEGORY);

    @Override
    public void onInitializeClient() {
        KeyBindingHelper.registerKeyBinding(TOGGLE);
        KeyBindingHelper.registerKeyBinding(BONE_MEAL);
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> FARMER.reset());
    }

    private void tick(Minecraft client) {
        while (TOGGLE.consumeClick()) {
            FARMER.setEnabled(client, !FARMER.isEnabled());
            say(client, FARMER.isEnabled() ? "message.hvoya_farmer.on" : "message.hvoya_farmer.off");
        }
        while (BONE_MEAL.consumeClick()) {
            FARMER.setBoneMeal(!FARMER.usesBoneMeal());
            say(client, FARMER.usesBoneMeal()
                    ? "message.hvoya_farmer.bone_meal_on" : "message.hvoya_farmer.bone_meal_off");
        }
        FARMER.tick(client);
    }

    private static void say(Minecraft client, String key) {
        if (client.player != null) client.player.displayClientMessage(Component.translatable(key), true);
    }
}
