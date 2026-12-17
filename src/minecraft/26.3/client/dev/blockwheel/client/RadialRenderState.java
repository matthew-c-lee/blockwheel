package dev.blockwheel.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

/** The native pipeline type moved in 26.3; shared geometry stays in RadialSlotRenderState. */
abstract class RadialRenderState implements GuiElementRenderState {
    @Override public RenderPipeline pipeline() { return RenderPipelines.GUI_TEXTURED; }
}
