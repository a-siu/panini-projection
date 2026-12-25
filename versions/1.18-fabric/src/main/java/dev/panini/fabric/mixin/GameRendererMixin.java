package dev.panini.fabric.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.panini.fabric.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    /**
     * Runs immediately after the world renderer returns and before the hand/HUD
     * are rendered in {@code renderLevel}.
     */
    @Inject(
        method = "renderLevel(FJLcom/mojang/blaze3d/vertex/PoseStack;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/vertex/PoseStack;FJZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lcom/mojang/math/Matrix4f;)V",
            shift = At.Shift.AFTER
        )
    )
    private void panini$warpAfterWorld(
            float partialTicks,
            long finishTimeNano,
            PoseStack poseStack,
            CallbackInfo ci) {
        PaniniWarpRuntime.renderWorld(Minecraft.getInstance(), partialTicks);
    }

    /**
     * Captures the effective world FOV (including sprinting/underwater/etc.
     * modifiers) before clamping/scaling.
     */
    @Inject(method = "getFov(Lnet/minecraft/client/Camera;FZ)D", at = @At("RETURN"))
    private void panini$captureWorldFov(
            Camera camera,
            float partialTicks,
            boolean changingFov,
            CallbackInfoReturnable<Double> cir) {
        if (!changingFov) {
            return;
        }
        Object value = cir.getReturnValue();
        if (value instanceof Number) {
            PaniniWarpRuntime.recordWorldFov(((Number) value).doubleValue());
        }
    }

    /** Drops cached shader passes when resources are reloaded. */
    @Inject(
        method = "onResourceManagerReload(Lnet/minecraft/server/packs/resources/ResourceManager;)V",
        at = @At("HEAD")
    )
    private void panini$onResourceReload(ResourceManager resourceManager, CallbackInfo ci) {
        PaniniWarpRuntime.reset();
    }
}
