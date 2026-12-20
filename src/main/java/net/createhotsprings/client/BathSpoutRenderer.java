package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

/** Draws the bath's water surface over its inside, in the colour of the water. No fluid block is placed in the world. */
public class BathSpoutRenderer implements BlockEntityRenderer<BathSpoutBlockEntity> {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");

    public BathSpoutRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(BathSpoutBlockEntity spout, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        var shape = spout.shape();
        var water = spout.water();
        if (!shape.whole() || water.isEmpty() || spout.getLevel() == null) {
            return;
        }
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STILL);
        int color = BathWaterColor.of(water);
        var origin = spout.getBlockPos();
        double surface = shape.surface(water.amount());
        float y = (float) (surface - origin.getY()) - 0.002f;
        var consumer = buffers.getBuffer(RenderType.translucent());
        var pose = poseStack.last();
        for (var column : shape.columns()) {
            // A bath cover lies on the water there.
            if (spout.covered(column)) {
                continue;
            }
            float x0 = column.getX() - origin.getX();
            float z0 = column.getZ() - origin.getZ();
            float x1 = x0 + 1;
            float z1 = z0 + 1;
            int packed = LevelRenderer.getLightColor(spout.getLevel(), column.atY((int) Math.floor(surface)));
            consumer.addVertex(pose, x0, y, z0).setColor(color).setUv(sprite.getU0(), sprite.getV0()).setLight(packed).setNormal(pose, 0, 1, 0);
            consumer.addVertex(pose, x0, y, z1).setColor(color).setUv(sprite.getU0(), sprite.getV1()).setLight(packed).setNormal(pose, 0, 1, 0);
            consumer.addVertex(pose, x1, y, z1).setColor(color).setUv(sprite.getU1(), sprite.getV1()).setLight(packed).setNormal(pose, 0, 1, 0);
            consumer.addVertex(pose, x1, y, z0).setColor(color).setUv(sprite.getU1(), sprite.getV0()).setLight(packed).setNormal(pose, 0, 1, 0);
        }
    }

    @Override
    public boolean shouldRenderOffScreen(BathSpoutBlockEntity spout) {
        return true;
    }

    @Override
    public AABB getRenderBoundingBox(BathSpoutBlockEntity spout) {
        return spout.renderBounds();
    }
}
