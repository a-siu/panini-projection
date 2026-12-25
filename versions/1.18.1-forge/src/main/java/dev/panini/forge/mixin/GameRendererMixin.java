package dev.panini.forge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.panini.forge.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Inject(
            method = "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lcom/mojang/math/Matrix4f;)V",
                    shift = At.Shift.AFTER))
    private void panini$warpAfterWorld(float partialTick, long finishTimeNano, PoseStack poseStack, CallbackInfo ci) {
        PaniniWarpRuntime.warpAfterWorldRender();
    }

    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)D", at = @At("RETURN"))
    private void panini$captureFov(Camera camera, float partialTick, boolean useFovSetting,
                                   CallbackInfoReturnable<Double> cir) {
        PaniniWarpRuntime.captureWorldFov(cir.getReturnValueD(), useFovSetting);
    }
}
