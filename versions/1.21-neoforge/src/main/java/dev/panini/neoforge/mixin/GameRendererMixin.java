package dev.panini.neoforge.mixin;

import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.server.packs.resources.ResourceProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Shadow
    @Final
    private Camera mainCamera;

    @Shadow
    protected abstract double getFov(Camera camera, float partialTick, boolean changingFov);

    @Inject(
            method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lnet/minecraft/client/renderer/LightTexture;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
                    shift = At.Shift.AFTER),
            remap = false)
    private void panini$afterWorldRender(DeltaTracker deltaTracker, CallbackInfo callbackInfo) {
        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        double worldFov = this.getFov(this.mainCamera, partialTick, true);
        PaniniWarpRuntime.warpAfterWorld(this.minecraft, worldFov);
    }

    @Inject(
            method = "reloadShaders(Lnet/minecraft/server/packs/resources/ResourceProvider;)V",
            at = @At("TAIL"),
            remap = false)
    private void panini$onReloadShaders(ResourceProvider resourceProvider, CallbackInfo callbackInfo) {
        PaniniWarpRuntime.onResourcesReloaded();
    }
}
