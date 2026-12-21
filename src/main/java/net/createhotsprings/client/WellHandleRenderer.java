package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.well.WellHandleBlock;
import net.createhotsprings.well.WellHandleBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.ModelEvent;

/** Draws the lever of a well handle apart from its body, swinging down and back up about its pivot after every stroke. */
public class WellHandleRenderer implements BlockEntityRenderer<WellHandleBlockEntity> {
    private static final ModelResourceLocation LEVER = ModelResourceLocation.standalone(CreateHotSprings.id("block/well_handle_lever"));
    /** How far the grip dips, in degrees. */
    private static final float DIP = 28;

    public WellHandleRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static void register(ModelEvent.RegisterAdditional event) {
        event.register(LEVER);
    }

    @Override
    public void render(WellHandleBlockEntity handle, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = handle.getLevel();
        if (level == null) {
            return;
        }
        float progress = (level.getGameTime() + partialTick - handle.strokeTime()) / WellHandleBlockEntity.SWING_TICKS;
        float angle = progress >= 0 && progress <= 1 ? -DIP * Mth.sin(progress * Mth.PI) : 0;
        var facing = handle.getBlockState().getValue(WellHandleBlock.FACING);
        var model = Minecraft.getInstance().getModelManager().getModel(LEVER);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0, 14 / 16f, 0);
        pose.mulPose(Axis.XP.rotationDegrees(angle));
        pose.translate(-.5, -14 / 16f, -.5);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
            handle.getBlockState(), model, 1, 1, 1, light, overlay);
        pose.popPose();
    }
}
