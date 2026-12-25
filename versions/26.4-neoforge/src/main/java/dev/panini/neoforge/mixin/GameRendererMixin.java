package dev.panini.neoforge.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects at the head of {@code GameRenderer.render3dHud}, which 26.4.1 calls
 * immediately after {@code LevelRenderer.render(...)} returns and before the
 * hand, screen effects, crosshair and 2D GUI are rendered. This keeps the
 * world-only Panini warp off the hand and HUD.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    private RenderTarget mainRenderTarget;

    @Shadow
    private GameRenderState gameRenderState;

    @Inject(
        method = "render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V",
        at = @At("HEAD"),
        remap = false
    )
    private void panini$warpWorld(
        CameraRenderState cameraState,
        PlayerRenderState playerState,
        OptionsRenderState optionsState,
        boolean consistentDepthRequired,
        CallbackInfo ci
    ) {
        if (!this.gameRenderState.shouldRenderLevel) {
            return;
        }
        PaniniWarpRuntime.apply(this.mainRenderTarget, this.gameRenderState, cameraState);
    }
}
