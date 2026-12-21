package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.NozzleEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

/** The thin stream of a shower spout: the arc of a flume's waterfall, narrowed to a few pixels, from the pipe's open front down to the water. */
public final class NozzleRenderer implements BlockEntityRenderer<NozzleEntity> {
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");
    private static final ResourceLocation CASCADE = CreateHotSprings.id("block/thermal_cascade");
    private static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/water_still");
    /** The height of the pipe's axis in the block, and half the width of the stream. */
    public static final float AXIS = .5f;
    public static final float HALF_WIDTH = .07f;

    public NozzleRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(NozzleEntity nozzle, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (nozzle.flow() <= 0 || nozzle.getLevel() == null) {
            return;
        }
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        float bottom = nozzle.bottom() - nozzle.getBlockPos().getY();
        float time = (nozzle.getLevel().getGameTime() % 2000 + partial) / 20f;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        // Local -Z is the way the pipe points, as it is for a flume.
        pose.mulPose(Axis.YP.rotationDegrees(180 - nozzle.facing().toYRot()));
        ChannelRenderer.cascade(pose.last(), buffers.getBuffer(RenderType.translucent()), atlas.apply(CASCADE), atlas.apply(FOAM), light,
            nozzle.waterColor(), AXIS - .08f, bottom, 0, HALF_WIDTH, time, Math.max(2, nozzle.flow() / 3));
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(NozzleEntity nozzle) {
        return nozzle.flow() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(NozzleEntity nozzle) {
        var pos = nozzle.getBlockPos();
        int drop = Math.max(0, nozzle.fall());
        return new AABB(pos.getX() - 2, pos.getY() - drop - 1, pos.getZ() - 2, pos.getX() + 3, pos.getY() + 1, pos.getZ() + 3);
    }
}
