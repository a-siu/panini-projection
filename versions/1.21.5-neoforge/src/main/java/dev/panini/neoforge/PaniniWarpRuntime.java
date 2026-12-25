package dev.panini.neoforge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;

/**
 * Fullscreen Panini post-process pass for the 1.21.5 NeoForge renderer.
 *
 * <p>Runs immediately after {@code LevelRenderer.renderLevel} returns and before the hand/HUD,
 * using the 1.21.2+ shader-manager post-chain pipeline
 * ({@code assets/panini/post_effect/panini.json}).</p>
 */
public final class PaniniWarpRuntime {
    private static final ResourceLocation POST_CHAIN =
            ResourceLocation.fromNamespaceAndPath(PaniniNeoForgeMod.MOD_ID, "panini");
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static PostChain warpChain;
    private static boolean chainFailed;
    private static volatile boolean reloadPending;
    private static volatile double worldFovDegrees = 70.0;

    private PaniniWarpRuntime() {
    }

    /** Called from the {@code GameRenderer.getFov} tail mixin for the world pass. */
    public static void setWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    /** Called from the shader reload hook. Runs off the GL thread. */
    public static void onResourceReload() {
        reloadPending = true;
    }

    /** Called on client shutdown; drops GL resources only if on the render thread. */
    public static void close() {
        if (RenderSystem.isOnRenderThread()) {
            closeChain();
            reloadPending = false;
        } else {
            reloadPending = true;
        }
    }

    /** Called on the render thread immediately after the level renderer returns. */
    public static void applyWarp(GraphicsResourceAllocator allocator) {
        if (!RenderSystem.isOnRenderThread()) {
            return;
        }

        if (reloadPending) {
            reloadPending = false;
            closeChain();
        }

        if (chainFailed || !SETTINGS.getEnabled()) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget mainTarget = minecraft.getMainRenderTarget();
        if (mainTarget == null || mainTarget.width <= 0 || mainTarget.height <= 0) {
            return;
        }

        PostChain chain = ensureChain(minecraft);
        if (chain == null) {
            return;
        }

        double aspect = (double) mainTarget.width / (double) mainTarget.height;
        double fovRadians = Math.toRadians(worldFovDegrees);
        double d = SETTINGS.getD();
        double[] extents = PaniniMath.planeExtents(d, aspect, fovRadians);
        float srcTanHalfFovY = (float) Math.tan(fovRadians * 0.5);

        chain.setUniform("PaniniD", (float) d);
        chain.setUniform("PaniniHx", (float) extents[0]);
        chain.setUniform("PaniniVy", (float) extents[1]);
        chain.setUniform("PaniniAspect", (float) aspect);
        chain.setUniform("PaniniSrcTanHalfFovY", srcTanHalfFovY);

        // Match vanilla post-processing state; the final copy pass clears and
        // writes the main color target, so rebind it for the hand renderer.
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        try {
            chain.process(mainTarget, allocator);
        } catch (RuntimeException exception) {
            chainFailed = true;
            PaniniNeoForgeMod.LOGGER.warn(
                    "Panini warp pass failed; world rendering continues without Panini projection",
                    exception);
        } finally {
            mainTarget.bindWrite(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static PostChain ensureChain(Minecraft minecraft) {
        if (warpChain != null) {
            return warpChain;
        }
        try {
            warpChain = minecraft.getShaderManager().getPostChain(POST_CHAIN, LevelTargetBundle.MAIN_TARGETS);
            if (warpChain == null) {
                chainFailed = true;
                PaniniNeoForgeMod.LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN);
            }
            return warpChain;
        } catch (Exception exception) {
            chainFailed = true;
            warpChain = null;
            PaniniNeoForgeMod.LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN, exception);
            return null;
        }
    }

    private static void closeChain() {
        // Post chains are owned by the shader manager's compilation cache; a
        // resource reload replaces the cache, so the cached reference is stale.
        chainFailed = false;
        warpChain = null;
    }
}
