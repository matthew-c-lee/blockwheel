package dev.blockwheel.client;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;

/** The native pipeline type moved in 26.3; shared geometry stays in RadialSlotRenderState. */
abstract class RadialRenderState implements GuiElementRenderState {
    @Override public GuiPipeline pipeline() { return ClientGui.TEXTURED; }
}
