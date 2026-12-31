package dev.blockwheel;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Compare saved item/count/components across registry reloads using their persistent representation. */
final class StackPersistence {
    private StackPersistence() {}
    static JsonElement capture(MinecraftServer server, ItemStack stack) {
        var ops = server.reloadableRegistries().lookup().createSerializationContext(JsonOps.INSTANCE);
        return ItemStack.CODEC.encodeStart(ops, stack).getOrThrow();
    }
}
