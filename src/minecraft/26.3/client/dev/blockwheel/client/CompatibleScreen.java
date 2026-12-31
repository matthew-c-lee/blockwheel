package dev.blockwheel.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Bridge native extraction signatures while sharing screen layout and input. */
public abstract class CompatibleScreen extends Screen {
    protected CompatibleScreen(Component title) { super(title); }
    @Override public final void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { extractUi(graphics, mouseX, mouseY, delta); }
    public void extractUi(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { super.extractRenderState(graphics, mouseX, mouseY, delta); }
    @Override public final void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { extractUiBackground(graphics, mouseX, mouseY, delta); }
    public void extractUiBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) { super.extractBackground(graphics, mouseX, mouseY, delta); }
}
