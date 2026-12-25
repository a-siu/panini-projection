package dev.panini.neoforge.mixin;

import com.mojang.blaze3d.resource.CrossFrameResourcePool;
import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private CrossFrameResourcePool resourcePool;

    /**
     * Captures the world FOV (changingFov = true) computed by GameRenderer.
     * Descriptor: (Lnet/minecraft/client/Camera;FZ)F
     */
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)F", at = @At("RETURN"), remap = false)
    private void panini$captureWorldFov(
            Camera camera,
            float tickDelta,
            boolean changingFov,
            CallbackInfoReturnable<Float> callbackInfo) {
        if (changingFov) {
            PaniniWarpRuntime.setWorldFov(callbackInfo.getReturnValueF());
        }
    }

    /**
     * Runs right after LevelRenderer.renderLevel(...) returns, before the hand
     * projection/depth clear and before GUI/HUD rendering.
     */
    @Inject(
            method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
                    shift = At.Shift.AFTER),
            remap = false)
    private void panini$afterLevelRender(DeltaTracker deltaTracker, CallbackInfo callbackInfo) {
        PaniniWarpRuntime.applyWarp(this.resourcePool);
    }
}
