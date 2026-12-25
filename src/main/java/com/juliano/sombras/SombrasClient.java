package com.juliano.sombras;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public class SombrasClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        KeyMapping menu = tecla("key.sombras.menu", GLFW.GLFW_KEY_M);
        KeyMapping extrair = tecla("key.sombras.extrair", GLFW.GLFW_KEY_R);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menu.consumeClick()) if (mc.player != null) mc.player.connection.sendCommand("sombra menu");
            while (extrair.consumeClick()) if (mc.player != null) mc.player.connection.sendCommand("sombra extrair");
        });

        ClientPlayNetworking.registerGlobalReceiver(Lista.TIPO, (pacote, contexto) -> {
            int pagina = contexto.client().screen instanceof MenuSombras m ? m.pagina : 0;
            contexto.client().setScreen(new MenuSombras(pacote.json(), pagina));
        });
    }

    private static KeyMapping tecla(String nome, int codigo) {
        return KeyBindingHelper.registerKeyBinding(
                new KeyMapping(nome, InputConstants.Type.KEYSYM, codigo, "key.categories.sombras"));
    }
}
