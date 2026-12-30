package dev.js.mtrheadlight.forge.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class CustomItems {
    private static final Map<Item, Renderer> RENDERERS = new IdentityHashMap<>();
    private CustomItems() {}

    public interface Renderer {
        void render(ItemStack stack, ItemDisplayContext mode, PoseStack pose, MultiBufferSource buffers, int light, int overlay);
    }

    public static void register(Item item, Renderer renderer) {
        RENDERERS.put(item, renderer);
    }

    static IClientItemExtensions extension() {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    Minecraft client = Minecraft.getInstance();
                    renderer = new BlockEntityWithoutLevelRenderer(client.getBlockEntityRenderDispatcher(), client.getEntityModels()) {
                        @Override
                        public void renderByItem(ItemStack stack, ItemDisplayContext mode, PoseStack pose,
                                                 MultiBufferSource buffers, int light, int overlay) {
                            Renderer draw = RENDERERS.get(stack.getItem());
                            if (draw != null) draw.render(stack, mode, pose, buffers, light, overlay);
                        }
                    };
                }
                return renderer;
            }
        };
    }
}
