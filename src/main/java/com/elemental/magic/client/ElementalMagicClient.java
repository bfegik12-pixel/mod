package com.elemental.magic.client;

import com.elemental.magic.Element;
import com.elemental.magic.ElementalMagic;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class ElementalMagicClient implements ClientModInitializer {
    public static int element = -1, unlocked = 0;
    private static final KeyBinding[] KEYS = new KeyBinding[5];
    private static final int[] CODES = {GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_F};
    private boolean freed = false;

    @Override
    public void onInitializeClient() {
        for (int i = 0; i < 5; i++) {
            KEYS[i] = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                    "key.elemental_magic.ability" + i, InputUtil.Type.KEYSYM, CODES[i], "key.categories.elemental_magic"));
        }

        ClientPlayNetworking.registerGlobalReceiver(ElementalMagic.SYNC, (client, handler, buf, sender) -> {
            int e = buf.readInt(), u = buf.readInt();
            client.execute(() -> { element = e; unlocked = u; });
        });

        ClientTickEvents.END_CLIENT_TICK.register(c -> {
            // освобождаем F от "обмена предметов между руками", чтобы не мешало рывку
            if (!freed && c.options != null) {
                freed = true;
                if (c.options.swapHandsKey.getBoundKeyTranslationKey().equals("key.keyboard.f")) {
                    c.options.swapHandsKey.setBoundKey(InputUtil.UNKNOWN_KEY);
                    KeyBinding.updateKeysByCode();
                    c.options.write();
                }
            }
            if (c.player == null) return;
            for (int i = 0; i < 5; i++) {
                while (KEYS[i].wasPressed()) {
                    PacketByteBuf buf = PacketByteBufs.create();
                    buf.writeInt(i);
                    ClientPlayNetworking.send(ElementalMagic.CAST, buf);
                }
            }
        });

        HudRenderCallback.EVENT.register((ctx, delta) -> {
            MinecraftClient mc = MinecraftClient.getInstance();
            if (element < 0 || mc.options.hudHidden || mc.player == null) return;
            Element el = Element.values()[element];
            int x = 8, y = ctx.getScaledWindowHeight() / 2 - 36;
            ctx.drawTextWithShadow(mc.textRenderer, Text.literal("Стихия: " + el.title), x, y, 0xFF000000 | el.rgb);
            for (int i = 0; i < 5; i++) {
                boolean open = i < unlocked;
                String line = open ? "[" + Element.KEYS[i] + "] " + el.names[i]
                        : "[" + Element.KEYS[i] + "] " + (i == unlocked ? "закрыто — " + Element.COSTS[i] + " ур." : "???");
                int col = open ? el.rgb : (i == unlocked ? 0xFFFF55 : 0x777777);
                ctx.drawTextWithShadow(mc.textRenderer, Text.literal(line), x, y + 12 + i * 11, 0xFF000000 | col);
            }
        });
    }
}
