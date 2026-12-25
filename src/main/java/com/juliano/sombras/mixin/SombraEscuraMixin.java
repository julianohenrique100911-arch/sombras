package com.juliano.sombras.mixin;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Desenha as sombras com pouca luz, para ficarem escuras. */
@Mixin(LivingEntityRenderer.class)
public class SombraEscuraMixin {
    @ModifyVariable(
            method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int sombras$escurecer(int luz, LivingEntity entidade) {
        if (entidade.getTeam() != null && entidade.getTeam().getName().equals("sombras")) {
            return LightTexture.pack(3, 0); // aumente o 3 para clarear
        }
        return luz;
    }
}
