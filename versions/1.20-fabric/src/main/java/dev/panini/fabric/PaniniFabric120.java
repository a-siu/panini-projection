package dev.panini.fabric;

import net.fabricmc.api.ClientModInitializer;

/**
 * Fabric 1.20 client entrypoint. Registers the post-process warp runtime;
 * the render hook is injected by {@code GameRendererMixin}.
 */
public final class PaniniFabric120 implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        PaniniWarpRuntime.initialize();
    }
}
