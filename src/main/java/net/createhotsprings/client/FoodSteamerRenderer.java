package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createhotsprings.food.FoodSteamerBlock;
import net.createhotsprings.food.FoodSteamerBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;

/** Lays the food out on the slats of a steaming basket. */
public final class FoodSteamerRenderer implements BlockEntityRenderer<FoodSteamerBlockEntity> {
    private final ItemRenderer items;

    public FoodSteamerRenderer(BlockEntityRendererProvider.Context context) {
        items = context.getItemRenderer();
    }

    @Override
    public void render(FoodSteamerBlockEntity steamer, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        float turn = -steamer.getBlockState().getValue(FoodSteamerBlock.FACING).toYRot();
        for (int i = 0; i < FoodSteamerBlockEntity.PLACES; i++) {
            var stack = steamer.item(i);
            if (stack.isEmpty()) {
                continue;
            }
            pose.pushPose();
            pose.translate(.5, 8.6 / 16, .5);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.translate(i % 2 == 0 ? -.19 : .19, 0, i < 2 ? -.19 : .19);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(.36f, .36f, .36f);
            items.renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, steamer.getLevel(), i);
            pose.popPose();
        }
    }
}
