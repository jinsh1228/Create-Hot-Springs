package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.createhotsprings.flow.ChannelEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

/** Animated sheets follow the outlet direction, curve over the lip and narrow as the fall accelerates. */
public final class ChannelRenderer implements BlockEntityRenderer<ChannelEntity> {
    private static final ResourceLocation FLOW = ResourceLocation.withDefaultNamespace("block/water_flow");

    public ChannelRenderer(BlockEntityRendererProvider.Context context) { }

    @Override
    public void render(ChannelEntity channel, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (channel.amount() == 0 && channel.flow() == 0) {
            return;
        }
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FLOW);
        var out = buffers.getBuffer(RenderType.translucent());
        float time = (channel.getLevel().getGameTime() % 2000 + partial) / 20f;
        float width = Math.min(.34f, .165f + .025f * (float) Math.sqrt(channel.flow()));
        float y = .3375f - .023f * channel.grade() + Math.min(.115f, channel.flow() * .002f);
        int color = channel.kelvin() > 318 ? 0xd350c8bf : 0xd34baac2;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        if (channel.slope()) {
            sheet(pose, out, sprite, light, color, channel.facing(), .5f, y + channel.inletOffset(),
                width, -.5f, y + channel.outletOffset(), width);
            y += channel.outletOffset();
        } else if (!channel.heater()) {
            sheet(pose, out, sprite, light, color, channel.facing(), .5f, y + .02f, width, -.14f, y, width);
        }
        for (int i = 0; i < 3; i++) {
            int drop = channel.fall(i);
            if (drop < 0) {
                continue;
            }
            var side = switch (i) {
                case 1 -> channel.facing().getCounterClockWise();
                case 2 -> channel.facing().getClockWise();
                default -> channel.facing();
            };
            float end = drop == 0 ? -.5f : -.535f;
            if (!channel.slope()) {
                sheet(pose, out, sprite, light, color, side, 0, y, width, end, y - .012f, width);
            }
            if (drop == 0) {
                continue;
            }
            float x = end;
            float top = y - .012f;
            float w = width;
            int steps = Math.min(64, 4 + drop * 2);
            for (int s = 1; s <= steps; s++) {
                float t = s / (float) steps;
                float next = end - .41f * Math.min(1, t * (2 + (float) Math.sqrt(drop)));
                float bottom = y - .012f - (drop + y - .17f) * t * t;
                float narrow = width * (1 - .38f * t) + .009f * (float) Math.sin(19 * t - time * 6);
                sheet(pose, out, sprite, light, s == steps ? 0xe0b5f2eb : 0xb96bd6d4, side, x, top, w, next, bottom, narrow);
                top = bottom;
                x = next;
                w = narrow;
            }
        }
        pose.popPose();
    }

    private static void sheet(PoseStack pose, VertexConsumer out, TextureAtlasSprite sprite, int light, int color,
        Direction side, float z, float y, float w, float end, float bottom, float narrow) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - side.toYRot()));
        var p = pose.last();
        out.addVertex(p, -w, y, z).setColor(color).setUv(sprite.getU0(), sprite.getV1()).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, w, y, z).setColor(color).setUv(sprite.getU1(), sprite.getV1()).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, narrow, bottom, end).setColor(color).setUv(sprite.getU1(), sprite.getV0()).setLight(light).setNormal(p, 0, 1, 0);
        out.addVertex(p, -narrow, bottom, end).setColor(color).setUv(sprite.getU0(), sprite.getV0()).setLight(light).setNormal(p, 0, 1, 0);
        if (y - bottom > .016f) {
            // The back of a waterfall is visible from the cliff as well.
            out.addVertex(p, -narrow, bottom, end).setColor(color).setUv(sprite.getU0(), sprite.getV0()).setLight(light).setNormal(p, 0, 0, 1);
            out.addVertex(p, narrow, bottom, end).setColor(color).setUv(sprite.getU1(), sprite.getV0()).setLight(light).setNormal(p, 0, 0, 1);
            out.addVertex(p, w, y, z).setColor(color).setUv(sprite.getU1(), sprite.getV1()).setLight(light).setNormal(p, 0, 0, 1);
            out.addVertex(p, -w, y, z).setColor(color).setUv(sprite.getU0(), sprite.getV1()).setLight(light).setNormal(p, 0, 0, 1);
        }
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(ChannelEntity channel) {
        return channel.flow() > 0;
    }

    @Override
    public AABB getRenderBoundingBox(ChannelEntity channel) {
        int drop = Math.max(0, Math.max(channel.fall(0), Math.max(channel.fall(1), channel.fall(2))));
        return new AABB(channel.getBlockPos()).inflate(1, 0, 1).expandTowards(0, -drop, 0)
            .expandTowards(0, channel.inletOffset(), 0);
    }
}
