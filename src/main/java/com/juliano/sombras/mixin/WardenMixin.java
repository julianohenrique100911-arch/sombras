package com.juliano.sombras.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Warden.class)
public class WardenMixin {
    // A sombra do Warden só pode mirar em monstros
    @Inject(method = "canTargetEntity", at = @At("HEAD"), cancellable = true)
    private void sombras$alvo(Entity alvo, CallbackInfoReturnable<Boolean> cir) {
        Warden warden = (Warden) (Object) this;
        if (warden.getTags().contains("sombra")
                && !(alvo instanceof Enemy && !alvo.getTags().contains("sombra"))) {
            cir.setReturnValue(false);
        }
    }

    // A sombra do Warden não dá escuridão
    @Inject(method = "applyDarknessAround", at = @At("HEAD"), cancellable = true)
    private static void sombras$semEscuridao(ServerLevel mundo, Vec3 pos, Entity fonte, int raio, CallbackInfo ci) {
        if (fonte != null && fonte.getTags().contains("sombra")) ci.cancel();
    }
}
