package com.reg21meme.jojo.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.reg21meme.jojo.CraftingRequiem;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.annotation.Nullable;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** The Time Erase shaders ({@code assets/craftingrequiem/shaders/core/}), loaded with the game's resources. */
final class TimeEraseShaders {
    @Nullable
    private static ShaderInstance voidShader;
    @Nullable
    private static ShaderInstance edgeShader;
    @Nullable
    private static ShaderInstance ghostShader;

    private TimeEraseShaders() {}

    static void register(RegisterShadersEvent event) {
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CraftingRequiem.id("time_erase_void"),
                    DefaultVertexFormat.POSITION_TEX), shader -> voidShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CraftingRequiem.id("time_erase_edge"),
                    DefaultVertexFormat.POSITION_TEX), shader -> edgeShader = shader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CraftingRequiem.id("time_erase_ghost"),
                    DefaultVertexFormat.NEW_ENTITY), shader -> ghostShader = shader);
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't load the Time Erase shaders", e);
        }
    }

    /** The user's view: grade, block ink and starry space (full screen, reads the world's colour and depth). */
    @Nullable
    static ShaderInstance voidShader() {
        return voidShader;
    }

    /** The jagged pink aura on the screen edges, and the sweep across it. */
    @Nullable
    static ShaderInstance edgeShader() {
        return edgeShader;
    }

    /** Entity models in one flat colour, keeping their see-through parts (the ghosts). */
    @Nullable
    static ShaderInstance ghostShader() {
        return ghostShader;
    }
}
