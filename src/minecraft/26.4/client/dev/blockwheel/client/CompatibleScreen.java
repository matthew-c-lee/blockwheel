package dev.blockwheel.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Bridge native extraction signatures while sharing screen layout and input. */
public abstract class CompatibleScreen extends Screen {
    protected CompatibleScreen(Component title) { super(title); }
    @Override public final void extractRenderState(GuiGraphicsExtractor graphics) { extractUi(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks()); }
    public void extractUi(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { super.extractRenderState(graphics); }
    @Override public final void extractBackground(GuiGraphicsExtractor graphics) { extractUiBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks()); }
    public void extractUiBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { super.extractBackground(graphics); }
}
