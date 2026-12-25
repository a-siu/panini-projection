package dev.panini.neoforge.mixin;

import com.mojang.blaze3d.pipeline.RenderTarget;
import dev.panini.neoforge.PaniniWarpRuntime;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Injects right after {@code LevelRenderer.renderLevel} returns inside
 * {@code GameRenderer.renderLevel}, before the hand, screen effects and GUI
 * are rendered on 26.1.1. This keeps the world-only Panini warp off the hand
 * and HUD.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    @Shadow
    public abstract GameRenderState getGameRenderState();

    @Inject(
        method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;ZLnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;)V",
            shift = At.Shift.AFTER
        ),
        remap = false
    )
    private void panini$warpWorld(DeltaTracker deltaTracker, CallbackInfo ci) {
        GameRenderState state = this.getGameRenderState();
        CameraRenderState cameraState = state.levelRenderState == null ? null : state.levelRenderState.cameraRenderState;
        RenderTarget mainTarget = Minecraft.getInstance().getMainRenderTarget();
        PaniniWarpRuntime.apply(mainTarget, state, cameraState);
    }
}
