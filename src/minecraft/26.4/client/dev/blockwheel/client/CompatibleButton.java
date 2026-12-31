package dev.blockwheel.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Bridge native button extraction without changing native clicks, focus or narration. */
abstract class CompatibleButton extends Button {
    protected CompatibleButton(int x, int y, int width, int height, Component label, OnPress press, CreateNarration narration) {
        super(x, y, width, height, label, press, narration);
    }
    @Override protected final void extractContents(GuiGraphicsExtractor graphics) { extractButton(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks()); }
    protected abstract void extractButton(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta);
    public boolean isHoveredOrFocused() { return isHovered() || isFocused(); }
}
