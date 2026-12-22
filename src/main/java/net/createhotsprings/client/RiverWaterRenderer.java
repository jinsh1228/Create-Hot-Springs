package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * The colour of the hot spring over a dammed river pool (川湯). The pool is ordinary water, which is drawn after block entities, so the tint
 * waits until that is done and is then laid on the water's surface.
 */
final class RiverWaterRenderer {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    /** Just over the surface of a still water block, which stands 8/9 of a block high. */
    private static final float SURFACE = 0.892f;
    private static final RenderType TINT = RenderType.create("hot_spring_river_tint", DefaultVertexFormat.BLOCK,
        VertexFormat.Mode.QUADS, 65536, false, true, RenderType.CompositeState.builder()
            .setShaderState(RenderType.RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER)
            .setTextureState(RenderType.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderType.LIGHTMAP)
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .setLayeringState(RenderType.VIEW_OFFSET_Z_LAYERING)
            .createCompositeState(false));
    private static final MultiBufferSource.BufferSource BUFFER = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
    private static final List<BathSpoutBlockEntity> WAITING = new ArrayList<>();

    private RiverWaterRenderer() { }

    /** Ponder has a late phase of its own; in the world the pool waits for {@link #finish}. */
    static void draw(BathSpoutBlockEntity pool, PoseStack pose, MultiBufferSource buffers) {
        if (pool.getLevel() == Minecraft.getInstance().level) {
            WAITING.add(pool);
        } else {
            surface(pool, pose.last(), BathSpoutRenderer.translucent(buffers));
        }
    }

    static void finish(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || WAITING.isEmpty()) {
            return;
        }
        var eye = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        for (var pool : WAITING) {
            if (pool.isRemoved()) {
                continue;
            }
            var origin = pool.getBlockPos();
            pose.pushPose();
            pose.translate(origin.getX() - eye.x, origin.getY() - eye.y, origin.getZ() - eye.z);
            surface(pool, pose.last(), BUFFER.getBuffer(TINT));
            pose.popPose();
        }
        WAITING.clear();
        BUFFER.endBatch(TINT);
    }

    private static void surface(BathSpoutBlockEntity pool, PoseStack.Pose pose, VertexConsumer out) {
        var level = pool.getLevel();
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STILL);
        // The blue of the river water below would swallow the thin tint of a bath, so it is laid on thicker.
        int tint = BathWaterColor.of(pool.water());
        int color = Math.min(230, (tint >>> 24) + 72) << 24 | tint & 0xFFFFFF;
        var origin = pool.getBlockPos();
        var above = new BlockPos.MutableBlockPos();
        for (var column : pool.shape().columns()) {
            // The river shows its own colour where it still runs in, and nothing is drawn over a cell not yet filled.
            if (!level.getFluidState(column).is(Fluids.WATER) || pool.covered(column)) {
                continue;
            }
            float x = column.getX() - origin.getX();
            float y = column.getY() - origin.getY() + SURFACE;
            float z = column.getZ() - origin.getZ();
            int light = LevelRenderer.getLightColor(level, above.set(column).move(0, 1, 0));
            for (var side : Direction.Plane.HORIZONTAL) {
                GateWater.beside(level, column, side, origin, column.getY() + SURFACE, pose, out, sprite, color);
            }
            out.addVertex(pose, x, y, z).setColor(color).setUv(sprite.getU0(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
            out.addVertex(pose, x, y, z + 1).setColor(color).setUv(sprite.getU0(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
            out.addVertex(pose, x + 1, y, z + 1).setColor(color).setUv(sprite.getU1(), sprite.getV1()).setLight(light).setNormal(pose, 0, 1, 0);
            out.addVertex(pose, x + 1, y, z).setColor(color).setUv(sprite.getU1(), sprite.getV0()).setLight(light).setNormal(pose, 0, 1, 0);
        }
    }
}
