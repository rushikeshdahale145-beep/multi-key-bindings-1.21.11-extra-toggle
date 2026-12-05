package us.kenny;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Registers the "Toggle Extra Keybinds" key (default R) in the Controls menu
 * and flips {@link ExtraBindsState#extraBindsEnabled} when it is pressed.
 */
public final class ExtraBindsToggleKey {
    private static KeyMapping toggleKey;

    private ExtraBindsToggleKey() {
    }

    public static void register() {
        ExtraBindsState.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                ExtraBindsState.TOGGLE_KEY_NAME,
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                KeyMapping.Category.MISC));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                announce(client, ExtraBindsState.toggle());
            }
        });
    }

    private static void announce(Minecraft mc, boolean enabled) {
        if (mc.gui == null) {
            return;
        }
        Component message = Component.translatable(enabled ? "multi.extra.on" : "multi.extra.off")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
        mc.gui.setOverlayMessage(message, false);
    }
}
