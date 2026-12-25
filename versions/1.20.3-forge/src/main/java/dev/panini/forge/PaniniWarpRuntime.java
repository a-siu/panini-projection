package dev.panini.forge;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.logging.LogUtils;
import dev.panini.math.PaniniMath;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.FloatBuffer;
import java.util.Collections;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.slf4j.Logger;

/**
 * 1.18.2 Forge fullscreen Panini warp.
 *
 * Runs on the render thread immediately after LevelRenderer.renderLevel() returns and before
 * the hand/HUD pass. The already-rendered world in the main framebuffer is copied through an
 * offscreen target using the shared {@code assets/panini/shaders/panini.fsh} shader, then copied
 * back into the main framebuffer. Projection state and framebuffer binding are restored so the
 * vanilla hand/GUI render path is unaffected.
 */
public final class PaniniWarpRuntime {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String SHADER_PATH = "assets/panini/shaders/panini.fsh";

    private static final String VERTEX_SHADER = """
            #version 150
            in vec2 Position;
            out vec2 texCoord;
            void main() {
                gl_Position = vec4(Position, 0.0, 1.0);
                texCoord = Position * 0.5 + 0.5;
            }
            """;

    private static volatile double worldFovDegrees = Double.NaN;

    private static TextureTarget tempTarget;
    private static int tempWidth;
    private static int tempHeight;

    private static int program;
    private static int vao;
    private static int vbo;
    private static int uniformSampler = -1;
    private static int uniformD = -1;
    private static int uniformHx = -1;
    private static int uniformVy = -1;
    private static int uniformAspect = -1;
    private static int uniformSrcTan = -1;
    private static boolean shaderFailed;

    private PaniniWarpRuntime() {
    }

    /** Called from the Forge client setup event; GL objects are created lazily on the render thread. */
    public static void onClientSetup() {
        LOGGER.info("Panini Projection client warp ready");
    }

    /** Captures the effective world FOV computed by GameRenderer#getFov. */
    public static void captureWorldFov(double fovDegrees, boolean useFovSetting) {
        if (useFovSetting && Double.isFinite(fovDegrees) && fovDegrees > 0.0) {
            worldFovDegrees = fovDegrees;
        }
    }

    /** Post-world, pre-hand warp hook called from GameRendererMixin. */
    public static void warpAfterWorldRender() {
        RenderSystem.assertOnRenderThread();
        if (shaderFailed) {
            return;
        }

        Minecraft minecraft = Minecraft.getInstance();
        RenderTarget main = minecraft.getMainRenderTarget();
        if (main == null) {
            return;
        }

        int width = main.width;
        int height = main.height;
        if (width <= 0 || height <= 0) {
            return;
        }
        if (!ensureShader()) {
            return;
        }
        ensureTempTarget(width, height);

        double fovDegrees = worldFovDegrees;
        if (!Double.isFinite(fovDegrees) || fovDegrees <= 0.0) {
            Integer optionsFov = minecraft.options.fov().get();
            fovDegrees = optionsFov != null ? optionsFov.doubleValue() : 70.0;
        }
        if (!Double.isFinite(fovDegrees) || fovDegrees <= 0.0) {
            fovDegrees = 70.0;
        }

        double aspect = (double) width / (double) height;
        double fovRadians = Math.toRadians(fovDegrees);
        double srcTanHalfFovY = Math.tan(fovRadians / 2.0);
        double[] extents = PaniniMath.planeExtents(PaniniMath.DEFAULT_D, aspect, fovRadians);
        float hx = (float) extents[0];
        float vy = (float) extents[1];

        // Save render state; all GL mutations go through GlStateManager/RenderSystem caches.
        RenderSystem.backupProjectionMatrix();
        int previousActiveTexture = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int previousTexture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        boolean previousBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean previousDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean previousCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);

        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        GlStateManager._colorMask(true, true, true, true);

        // Pass 1: main color texture -> temp target through the Panini inverse map.
        tempTarget.bindWrite(true);
        drawFullscreen(main.getColorTextureId(),
                (float) PaniniMath.DEFAULT_D, hx, vy, (float) aspect, (float) srcTanHalfFovY);

        // Pass 2: identity copy temp target -> main framebuffer (d = 0 maps NDC to itself).
        main.bindWrite(true);
        drawFullscreen(tempTarget.getColorTextureId(),
                0.0f, (float) aspect, 1.0f, (float) aspect, 1.0f);

        // Restore state for hand/HUD rendering.
        BufferUploader.reset();
        GlStateManager._glUseProgram(0);
        GlStateManager._glBindVertexArray(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(previousTexture0);
        GlStateManager._activeTexture(previousActiveTexture);
        RenderSystem.depthMask(true);
        if (previousBlend) {
            RenderSystem.enableBlend();
        } else {
            RenderSystem.disableBlend();
        }
        if (previousDepthTest) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }
        if (previousCull) {
            RenderSystem.enableCull();
        } else {
            RenderSystem.disableCull();
        }
        main.bindWrite(true);
        RenderSystem.restoreProjectionMatrix();
    }

    private static void ensureTempTarget(int width, int height) {
        if (tempTarget == null) {
            tempTarget = new TextureTarget(width, height, false, Minecraft.ON_OSX);
            tempTarget.setFilterMode(GL11.GL_LINEAR);
            tempWidth = width;
            tempHeight = height;
        } else if (tempWidth != width || tempHeight != height) {
            tempTarget.resize(width, height, false);
            tempTarget.setFilterMode(GL11.GL_LINEAR);
            tempWidth = width;
            tempHeight = height;
        }
    }

    private static void drawFullscreen(int textureId, float d, float hx, float vy, float aspect, float srcTan) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(textureId);
        GlStateManager._glUseProgram(program);
        if (uniformSampler >= 0) {
            GlStateManager._glUniform1i(uniformSampler, 0);
        }
        if (uniformD >= 0) {
            GL20.glUniform1f(uniformD, d);
        }
        if (uniformHx >= 0) {
            GL20.glUniform1f(uniformHx, hx);
        }
        if (uniformVy >= 0) {
            GL20.glUniform1f(uniformVy, vy);
        }
        if (uniformAspect >= 0) {
            GL20.glUniform1f(uniformAspect, aspect);
        }
        if (uniformSrcTan >= 0) {
            GL20.glUniform1f(uniformSrcTan, srcTan);
        }
        GlStateManager._glBindVertexArray(vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
    }

    private static boolean ensureShader() {
        if (program != 0) {
            return true;
        }
        try {
            String fragmentSource = normalizeShaderSource(loadShaderSource(SHADER_PATH));
            int vertex = compileShader(GL20.GL_VERTEX_SHADER, "#version 150\n" + VERTEX_SHADER);
            int fragment = compileShader(GL20.GL_FRAGMENT_SHADER, fragmentSource);
            if (vertex == 0 || fragment == 0) {
                if (vertex != 0) {
                    GlStateManager.glDeleteShader(vertex);
                }
                if (fragment != 0) {
                    GlStateManager.glDeleteShader(fragment);
                }
                shaderFailed = true;
                return false;
            }

            int candidate = GlStateManager.glCreateProgram();
            GlStateManager.glAttachShader(candidate, vertex);
            GlStateManager.glAttachShader(candidate, fragment);
            GlStateManager._glBindAttribLocation(candidate, 0, "Position");
            GlStateManager.glLinkProgram(candidate);
            GlStateManager.glDeleteShader(vertex);
            GlStateManager.glDeleteShader(fragment);
            if (GlStateManager.glGetProgrami(candidate, GL20.GL_LINK_STATUS) == 0) {
                LOGGER.error("Panini shader link failed: {}", GlStateManager.glGetProgramInfoLog(candidate, 8192));
                GlStateManager.glDeleteProgram(candidate);
                shaderFailed = true;
                return false;
            }
            program = candidate;
        } catch (Throwable t) {
            LOGGER.error("Failed to compile Panini shader from {}", SHADER_PATH, t);
            shaderFailed = true;
            return false;
        }

        uniformSampler = GlStateManager._glGetUniformLocation(program, "DiffuseSampler");
        uniformD = GlStateManager._glGetUniformLocation(program, "PaniniD");
        uniformHx = GlStateManager._glGetUniformLocation(program, "PaniniHx");
        uniformVy = GlStateManager._glGetUniformLocation(program, "PaniniVy");
        uniformAspect = GlStateManager._glGetUniformLocation(program, "PaniniAspect");
        uniformSrcTan = GlStateManager._glGetUniformLocation(program, "PaniniSrcTanHalfFovY");

        vao = GlStateManager._glGenVertexArrays();
        vbo = GlStateManager._glGenBuffers();
        GlStateManager._glBindVertexArray(vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer vertices = FloatBuffer.allocate(8);
        // Fullscreen triangle strip in NDC: (-1,-1), (1,-1), (-1,1), (1,1).
        vertices.put(new float[]{-1.0f, -1.0f, 1.0f, -1.0f, -1.0f, 1.0f, 1.0f, 1.0f});
        vertices.flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices, GL15.GL_STATIC_DRAW);
        GlStateManager._vertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 0, 0L);
        GlStateManager._enableVertexAttribArray(0);
        GlStateManager._glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        BufferUploader.reset();
        return true;
    }

    private static int compileShader(int type, String source) {
        int shader = GlStateManager.glCreateShader(type);
        GlStateManager.glShaderSource(shader, Collections.singletonList(source));
        GlStateManager.glCompileShader(shader);
        if (GlStateManager.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
            LOGGER.error("Panini shader compile failed: {}", GlStateManager.glGetShaderInfoLog(shader, 8192));
            GlStateManager.glDeleteShader(shader);
            return 0;
        }
        return shader;
    }

    private static String normalizeShaderSource(String source) {
        // The shared shader uses GLSL 330; MC 1.18.2 core/post shaders use GLSL 150. The body
        // uses only 150-compatible syntax, so drop the original #version and pin 150.
        String body = source.replaceFirst("(?m)^\\s*#version[^\\r\\n]*(?:\\r?\\n|$)", "");
        return "#version 150\n" + body;
    }

    private static String loadShaderSource(String resourcePath) throws IOException {
        ClassLoader loader = PaniniWarpRuntime.class.getClassLoader();
        InputStream in = loader != null ? loader.getResourceAsStream(resourcePath) : null;
        if (in == null) {
            in = PaniniWarpRuntime.class.getResourceAsStream("/" + resourcePath);
        }
        if (in == null) {
            throw new IOException("Missing shader resource: " + resourcePath);
        }
        try (InputStream stream = in) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
