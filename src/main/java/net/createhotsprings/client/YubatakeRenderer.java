package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.createhotsprings.yubatake.YubatakeBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/** Draws the water running in a yubatake trough, between its walls, higher the more it holds. */
public class YubatakeRenderer implements BlockEntityRenderer<YubatakeBlockEntity> {
    public YubatakeRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(YubatakeBlockEntity trough, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        var held = trough.held();
        if (held.isEmpty()) {
            return;
        }
        var extensions = IClientFluidTypeExtensions.of(held.getFluid());
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(extensions.getStillTexture(held));
        int color = extensions.getTintColor(held) | 0xB0000000;
        float y = (3 + 4 * Math.min(1, held.getAmount() / (float) YubatakeBlockEntity.CAPACITY)) / 16f;
        boolean alongZ = trough.facing().getAxis() == Direction.Axis.Z;
        float x0 = alongZ ? 2 / 16f : 0;
        float x1 = alongZ ? 14 / 16f : 1;
        float z0 = alongZ ? 0 : 2 / 16f;
        float z1 = alongZ ? 1 : 14 / 16f;
        var consumer = buffers.getBuffer(RenderType.translucent());
        var pose = poseStack.last();
        consumer.addVertex(pose, x0, y, z0).setColor(color).setUv(sprite.getU0(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
        consumer.addVertex(pose, x0, y, z1).setColor(color).setUv(sprite.getU0(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
        consumer.addVertex(pose, x1, y, z1).setColor(color).setUv(sprite.getU1(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
        consumer.addVertex(pose, x1, y, z0).setColor(color).setUv(sprite.getU1(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
    }
}
