package dev.panini.neoforge;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.panini.PaniniSettings;
import dev.panini.PlaneData;
import java.nio.ByteBuffer;
import java.util.OptionalInt;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryStack;

/**
 * Applies the fullscreen Panini inverse warp to the main color target after
 * the world has rendered and before the hand/HUD are drawn on 26.1.2.
 *
 * <p>Uses 26.1's blaze3d RenderPipeline API: the main target is sampled into a
 * temporary color-only target with the Panini fragment shader, then blitted
 * back to main. Main depth is deliberately untouched; the hand renderer
 * clears it before drawing the hand.
 */
public final class PaniniWarpRuntime {
    private static final PaniniSettings SETTINGS = new PaniniSettings();

    private static final RenderPipeline PANINI_PIPELINE = RenderPipeline.builder()
        .withLocation(Identifier.fromNamespaceAndPath("panini", "post/panini"))
        .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
        .withFragmentShader(Identifier.fromNamespaceAndPath("panini", "post/panini"))
        .withSampler("DiffuseSampler")
        .withUniform("PaniniConfig", UniformType.UNIFORM_BUFFER)
        .withColorTargetState(ColorTargetState.DEFAULT)
        .withVertexFormat(DefaultVertexFormat.EMPTY, VertexFormat.Mode.TRIANGLES)
        .build();

    private static final int UNIFORM_BUFFER_SIZE = 32;
    private static final int UNIFORM_FLAGS = GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST;

    private static TextureTarget warpTarget;
    private static GpuBuffer uniformBuffer;

    private PaniniWarpRuntime() {
    }

    public static void apply(RenderTarget mainTarget, GameRenderState gameRenderState, CameraRenderState cameraState) {
        if (!SETTINGS.getEnabled() || mainTarget == null || cameraState == null) {
            return;
        }
        if (cameraState.isPanoramicMode) {
            return;
        }
        WindowRenderState window = gameRenderState.windowRenderState;
        if (window == null || window.width <= 0 || window.height <= 0 || window.isMinimized) {
            return;
        }
        int width = mainTarget.width;
        int height = mainTarget.height;
        if (width <= 0 || height <= 0) {
            return;
        }

        Matrix4f projection = cameraState.projectionMatrix;
        if (projection == null) {
            return;
        }
        float m00 = Math.abs(projection.m00());
        float m11 = Math.abs(projection.m11());
        if (!Float.isFinite(m00) || !Float.isFinite(m11) || m00 <= 1.0e-6f || m11 <= 1.0e-6f) {
            return;
        }
        float extentX = 1.0f / m00;
        float extentY = 1.0f / m11;
        float aspect = extentX / extentY;
        if (!Float.isFinite(aspect) || aspect <= 0.0f) {
            return;
        }
        float fovY = 2.0f * (float) Math.atan(extentY);
        if (!(fovY > 1.0e-4f) || fovY >= (float) Math.PI - 1.0e-4f) {
            return;
        }
        PlaneData plane = SETTINGS.planeData(aspect, fovY);

        TextureTarget target = ensureWarpTarget(width, height);
        GpuBuffer uniforms = ensureUniformBuffer();
        if (target == null || uniforms == null) {
            return;
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            ByteBuffer data = Std140Builder.onStack(stack, UNIFORM_BUFFER_SIZE)
                .putFloat((float) plane.getD())
                .putFloat((float) plane.getHx())
                .putFloat((float) plane.getVy())
                .putFloat((float) plane.getAspect())
                .putFloat((float) plane.getSrcTanHalfFovY())
                .putFloat(0.0f)
                .putFloat(0.0f)
                .putFloat(0.0f)
                .get();
            RenderSystem.getDevice().createCommandEncoder().writeToBuffer(uniforms.slice(), data);
        }

        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        GpuTextureView mainColor = mainTarget.getColorTextureView();
        GpuTextureView warpColor = target.getColorTextureView();

        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
            () -> "Panini warp",
            warpColor,
            OptionalInt.empty()
        )) {
            pass.setPipeline(PANINI_PIPELINE);
            pass.setUniform("PaniniConfig", uniforms);
            pass.bindTexture("DiffuseSampler", mainColor, sampler);
            pass.draw(3, 1);
        }

        encoder = RenderSystem.getDevice().createCommandEncoder();
        try (RenderPass pass = encoder.createRenderPass(
            () -> "Panini blit",
            mainColor,
            OptionalInt.empty()
        )) {
            pass.setPipeline(RenderPipelines.TRACY_BLIT);
            pass.bindTexture("InSampler", warpColor, sampler);
            pass.draw(3, 1);
        }
    }

    private static TextureTarget ensureWarpTarget(int width, int height) {
        if (warpTarget != null && (warpTarget.width != width || warpTarget.height != height)) {
            warpTarget.destroyBuffers();
            warpTarget = null;
        }
        if (warpTarget == null) {
            warpTarget = new TextureTarget("Panini warp", width, height, false);
        }
        return warpTarget;
    }

    private static GpuBuffer ensureUniformBuffer() {
        if (uniformBuffer != null && uniformBuffer.isClosed()) {
            uniformBuffer = null;
        }
        if (uniformBuffer == null) {
            uniformBuffer = RenderSystem.getDevice().createBuffer(
                () -> "Panini warp config",
                UNIFORM_FLAGS,
                (long) UNIFORM_BUFFER_SIZE
            );
        }
        return uniformBuffer;
    }
}
