package dev.panini.forge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.panini.PaniniSettings;
import dev.panini.math.PaniniMath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;

/**
 * Applies the Panini warp to the main world color buffer immediately after
 * world rendering, using the 1.21.5 shader-manager post-chain pipeline
 * ({@code assets/panini/post_effect/panini.json}).
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation POST_CHAIN = ResourceLocation.fromNamespaceAndPath("panini", "panini");
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static PostChain postChain;
    private static boolean failed;
    private static volatile boolean reloadPending;
    private static double worldFovDegrees = 70.0;

    private PaniniWarpRuntime() {
    }

    public static void setWorldFov(double fovDegrees) {
        if (Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    /** Called when shaders/resources reload; drops the cached chain reference. */
    public static void onResourceReload() {
        reloadPending = true;
    }

    public static void warpWorld() {
        if (!SETTINGS.getEnabled() || failed || !RenderSystem.isOnRenderThread()) {
            return;
        }

        if (reloadPending) {
            reloadPending = false;
            postChain = null;
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.level == null) {
            return;
        }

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

        try {
            chain.process(mainTarget, GraphicsResourceAllocator.UNPOOLED, pass -> {
                pass.setUniform("PaniniD", (float) d);
                pass.setUniform("PaniniHx", (float) extents[0]);
                pass.setUniform("PaniniVy", (float) extents[1]);
                pass.setUniform("PaniniAspect", (float) aspect);
                pass.setUniform("PaniniSrcTanHalfFovY", srcTanHalfFovY);
            });
        } catch (RuntimeException exception) {
            failed = true;
            LOGGER.warn("Panini warp pass failed; world rendering continues without Panini projection", exception);
        }
    }

    private static PostChain ensureChain(Minecraft minecraft) {
        if (postChain != null) {
            return postChain;
        }
        try {
            postChain = minecraft.getShaderManager().getPostChain(POST_CHAIN, LevelTargetBundle.MAIN_TARGETS);
            if (postChain == null) {
                failed = true;
                LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN);
            }
            return postChain;
        } catch (Exception exception) {
            failed = true;
            postChain = null;
            LOGGER.error("Failed to load Panini post chain {}", POST_CHAIN, exception);
            return null;
        }
    }
}
