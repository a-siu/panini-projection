package dev.panini.fabric.mixin;

import dev.panini.fabric.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /**
     * Captures the world FOV (changingFov = true) computed by GameRenderer.
     * Descriptor: (Lnet/minecraft/client/Camera;FZ)D
     */
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)D", at = @At("RETURN"))
    private void panini$captureWorldFov(Camera camera, float tickDelta, boolean changingFov,
                                        CallbackInfoReturnable<Double> cir) {
        if (changingFov) {
            PaniniWarpRuntime.setWorldFov(cir.getReturnValueD());
        }
    }

    /**
     * Runs right after LevelRenderer.renderLevel(...) returns, before the hand
     * projection/depth clear and before GUI/HUD rendering.
     * GameRenderer.renderLevel descriptor: (Lnet/minecraft/client/DeltaTracker;)V
     * LevelRenderer.renderLevel descriptor:
     * (Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;
     *  Lnet/minecraft/client/renderer/GameRenderer;
     *  Lnet/minecraft/client/renderer/LightTexture;
     *  Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V
     */
    @Inject(
        method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            shift = At.Shift.AFTER
        )
    )
    private void panini$afterLevelRender(DeltaTracker deltaTracker, CallbackInfo ci) {
        PaniniWarpRuntime.applyWarp();
    }

    /**
     * Shader reload hook: defer closing/rebuilding the post chain to the next
     * render-thread frame.
     * GameRenderer.reloadShaders(ResourceProvider) descriptor:
     * (Lnet/minecraft/server/packs/resources/ResourceProvider;)V
     */
    @Inject(method = "reloadShaders(Lnet/minecraft/server/packs/resources/ResourceProvider;)V", at = @At("RETURN"))
    private void panini$onShaderReload(ResourceProvider resourceProvider, CallbackInfo ci) {
        PaniniWarpRuntime.onResourceReload();
    }
}
