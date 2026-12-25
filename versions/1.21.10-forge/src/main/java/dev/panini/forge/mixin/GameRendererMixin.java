package dev.panini.forge.mixin;

import dev.panini.forge.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Captures the world FOV computed by {@link GameRenderer#getFov(Camera, float, boolean)}
 * and applies the fullscreen Panini warp immediately after the world has been rendered,
 * before hand and HUD rendering.
 */
@Mixin(value = GameRenderer.class, remap = false)
public abstract class GameRendererMixin {
    @Inject(
        method = "getFov(Lnet/minecraft/client/Camera;FZ)D",
        at = @At("RETURN")
    )
    private void panini$captureWorldFov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
        if (changingFov) {
            Double fov = cir.getReturnValue();
            if (fov != null) {
                PaniniWarpRuntime.setWorldFov(fov);
            }
        }
    }

    @Inject(
        method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            shift = At.Shift.AFTER
        )
    )
    private void panini$warpWorldAfterLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        PaniniWarpRuntime.warpWorld();
    }
}
