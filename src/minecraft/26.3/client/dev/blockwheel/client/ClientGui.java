package dev.blockwheel.client;

import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;

/** Native GUI types and helpers for this target; presentation policy stays shared. */
public final class ClientGui {
    public static final RenderPipeline TEXTURED = net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED;
    private ClientGui() {}
    public static boolean recipeBookCovers(net.minecraft.client.gui.screens.inventory.InventoryScreen screen) {
        var access = (dev.blockwheel.client.mixin.RecipeBookScreenAccessor) screen;
        return access.blockwheel$isNarrow() && access.blockwheel$getBook().isVisible();
    }
    public static boolean visible(AbstractWidget widget) { return widget.visible; }
    public static void visible(AbstractWidget widget, boolean visible) { widget.visible = visible; }
    public static void beforeExtract(Screen screen, Runnable update) { ScreenEvents.beforeExtract(screen).register((current, graphics, mouseX, mouseY, delta) -> update.run()); }
    public static SimpleSoundInstance sound(SoundEvent sound, float pitch, float volume) { return SimpleSoundInstance.forUI(sound, pitch, volume); }
    public static TextureSetup atlas(TextureAtlas atlas) { return TextureSetup.singleTexture(atlas.getTextureView(), atlas.getSampler()); }
}
