package dev.panini.neoforge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.20.1 hook points (Mojang official mappings):
 *
 * <ul>
 *   <li>{@code GameRenderer.renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V}</li>
 *   <li>{@code LevelRenderer.renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V}</li>
 *   <li>{@code GameRenderer.getFov(Lnet/minecraft/client/Camera;FZ)D}</li>
 * </ul>
 *
 * The warp runs immediately after the world renderer returns, before the "hand"
 * profiler section and {@code renderItemInHand}, so the hand and HUD stay unwarped.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(
        method = "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;)V",
            shift = At.Shift.AFTER
        )
    )
    private void panini$warpAfterWorld(
        float partialTick,
        long finishTimeNano,
        PoseStack poseStack,
        CallbackInfo ci
    ) {
        if (this.minecraft.level == null) {
            return;
        }
        PaniniWarpRuntime.warp(
            this.minecraft,
            PaniniWarpRuntime.getWorldFovDegrees(),
            partialTick
        );
    }

    @Inject(
        method = "getFov(Lnet/minecraft/client/Camera;FZ)D",
        at = @At("RETURN")
    )
    private void panini$captureWorldFov(
        Camera camera,
        float tickDelta,
        boolean changingFov,
        CallbackInfoReturnable<Double> cir
    ) {
        if (changingFov) {
            PaniniWarpRuntime.captureWorldFov(cir.getReturnValueD());
        }
    }
}
