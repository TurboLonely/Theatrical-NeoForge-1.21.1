package dev.imabad.theatrical.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;

public class TheatricalRenderTypes {

    public static final RenderType FADER = RenderType.create("TheatricalFader",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 256, false, false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .createCompositeState(false));

    /** Vanilla / Sodium (no shaderpack): additive lightning blend, color-only write (never pollutes depth). */
    public static final RenderType BEAM = RenderType.create(
            "TheatricalBeam",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            256,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false)
    );

    /**
     * Iris + Complementary Shaders beam render type: uses RENDERTYPE_LIGHTNING_SHADER (gbuffers_lightning)
     * instead of POSITION_COLOR (gbuffers_basic), avoiding Complementary's `flat in vec4 glColor` and
     * zero-lightmap cave darkening while keeping COLOR_WRITE so beams never corrupt water/TAA/fog depth.
     */
    public static final RenderType BEAM_SHADERS = RenderType.create(
            "TheatricalBeamShaders",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.QUADS,
            256,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.RENDERTYPE_LIGHTNING_SHADER)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .createCompositeState(false)
    );

    public static RenderType getBeam() {
        return IrisCompat.isShadersActive() ? BEAM_SHADERS : BEAM;
    }
}
