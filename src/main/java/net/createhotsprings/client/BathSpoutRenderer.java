package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.BathWaterColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Draws the bath's water surface over its inside, in the colour of the water. No fluid block is placed in the world. */
public class BathSpoutRenderer implements BlockEntityRenderer<BathSpoutBlockEntity> {
    private static final ResourceLocation STILL = ResourceLocation.withDefaultNamespace("block/water_still");
    /** The even white of water too cloudy to look into, tinted with the colour of the water. */
    static final ResourceLocation CLOUD = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/snow");

    // The surface is a block entity, not chunk terrain. Keep the depth test against opaque
    // geometry, but never occlude a swimmer whose skin or armour is submitted in a later batch.
    private static final RenderType SURFACE = RenderType.create("hot_spring_surface", DefaultVertexFormat.BLOCK,
        VertexFormat.Mode.QUADS, 262144, false, true, RenderType.CompositeState.builder()
            .setShaderState(RenderType.RENDERTYPE_TRANSLUCENT_MOVING_BLOCK_SHADER)
            .setTextureState(RenderType.BLOCK_SHEET_MIPPED)
            .setLightmapState(RenderType.LIGHTMAP)
            .setTransparencyState(RenderType.TRANSLUCENT_TRANSPARENCY)
            .setOutputState(RenderType.ITEM_ENTITY_TARGET)
            .setWriteMaskState(RenderType.COLOR_WRITE)
            .createCompositeState(false));

    private static java.lang.reflect.Method lateBuffer;
    private static Class<?> superBuffer;
    private static boolean looked;

    /**
     * Ponder draws what a block entity asks for before the blocks of the scene, so a translucent surface that writes depth would hide the walls
     * behind it. Its buffers have a late phase, drawn after the blocks: use it there (found by reflection, since Create is optional).
     */
    static VertexConsumer translucent(MultiBufferSource buffers) {
        if (!looked) {
            looked = true;
            try {
                superBuffer = Class.forName("net.createmod.catnip.render.SuperRenderTypeBuffer");
                lateBuffer = superBuffer.getMethod("getLateBuffer", RenderType.class);
            } catch (ReflectiveOperationException | LinkageError e) {
                lateBuffer = null;
            }
        }
        if (lateBuffer != null && superBuffer.isInstance(buffers)) {
            try {
                return (VertexConsumer) lateBuffer.invoke(buffers, RenderType.translucent());
            } catch (ReflectiveOperationException e) {
                lateBuffer = null;
            }
        }
        return buffers.getBuffer(RenderType.translucent());
    }

    /** Blocks within which a bath is drawn with all that belongs to it. */
    private static final int NEAR = 144;
    private static final org.joml.Vector3f UP = new org.joml.Vector3f();
    private final VibraFoam froth = new VibraFoam();

    public BathSpoutRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(BathSpoutBlockEntity spout, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int light, int overlay) {
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        // From afar only the surface shows.
        boolean far = spout.getLevel() == Minecraft.getInstance().level && !Vec3.atCenterOf(spout.getBlockPos()).closerThan(eye, NEAR);
        if (!far) {
            MineralFilm.bath(spout, poseStack, buffers, light);
        }
        var shape = spout.shape();
        var water = spout.water();
        if (spout.getLevel() == null) {
            return;
        }
        // Hot gravel open to the river has no pool, yet its water shows on the river.
        if (spout.riverbed()) {
            RiverWaterRenderer.draw(spout, poseStack, buffers);
        }
        if (!shape.whole()) {
            return;
        }
        if (!far) {
            YuzuRenderer.draw(spout, partialTick, poseStack, buffers, light);
        }
        if (water.isEmpty() || ShaderPacks.shadows()) {
            return;
        }
        if (spout.riverbed()) {
            LakeSteam.draw(spout, shape.surface(water.amount()), partialTick, poseStack);
            JetFoot.bath(spout, poseStack, buffers);
            return;
        }
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(STILL);
        var foam = far || spout.foamCells.isEmpty() ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(FOAM);
        int base = shape.muddy() ? 0xED967E69 : BathWaterColor.of(water);
        if (spout.origin() == net.createhotsprings.bath.SpringVentBlock.Origin.SEA_CAVE) {
            base = BathWaterColor.grotto(base);
        }
        boolean naturalTint = !shape.muddy() && base != BathWaterColor.MURKY && base != BathWaterColor.ROTTEN;
        var origin = spout.getBlockPos();
        double surface = shape.surface(water.amount());
        float y = (float) (surface - origin.getY()) - 0.002f;
        var pose = poseStack.last();
        var look = Minecraft.getInstance().gameRenderer.getMainCamera().getLookVector();
        boolean large = shape.columns().size() > 256 && spout.getLevel() == Minecraft.getInstance().level;
        boolean packs = spout.getLevel() == Minecraft.getInstance().level && ShaderPacks.active();
        boolean below = packs && eye.y < surface;
        // The water of a blue grotto is clear, however deep its colour.
        float clearness = !packs || below || spout.origin() == net.createhotsprings.bath.SpringVentBlock.Origin.SEA_CAVE ? Float.POSITIVE_INFINITY
            : ShaderWater.clearness(base);
        var body = clearness == Float.POSITIVE_INFINITY ? null : buffers.getBuffer(RenderType.solid());
        var white = body == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CLOUD);
        // Ponder draws its scene into a target of its own, which SURFACE's output target is not: use the plain translucent type there.
        var consumer = packs ? ShaderWater.SURFACE
            : spout.getLevel() == Minecraft.getInstance().level ? buffers.getBuffer(SURFACE) : translucent(buffers);
        var view = BathView.of(spout);
        view.begin(shape);
        int level = (int) Math.floor(surface);
        var columns = shape.columns();
        pose.transformNormal(0, 1, 0, UP);
        float u0 = sprite.getU0();
        float u1 = sprite.getU1();
        float v0 = sprite.getV0();
        float v1 = sprite.getV1();
        var matrix = pose.pose();
        var mouth = view.mouth(spout);
        float bottom = (float) (Math.ceil(surface - 1e-3) - 1 - origin.getY());
        for (int i = 0, count = columns.size(); i < count; i++) {
            var column = columns.get(i);
            // Include a margin for the water extending into an adjacent gate.
            if (large && (column.getX() + .5 - eye.x) * look.x() + (surface - eye.y) * look.y()
                    + (column.getZ() + .5 - eye.z) * look.z() < -1.6) {
                continue;
            }
            // A bath cover lies on the water there.
            double depth = surface - (shape.uniform() ? shape.bottomY() : shape.bottomY(column));
            if (depth <= .002) {
                continue;
            }
            view.look(spout, i, column, level);
            if (view.covered(i)) {
                continue;
            }
            int color = depth <= 1 || shape.uniform() ? base : deepColour(base, depth);
            float x0 = column.getX() - origin.getX();
            float z0 = column.getZ() - origin.getZ();
            float x1 = x0 + 1;
            float z1 = z0 + 1;
            int packed = view.light(i);
            // The bath goes on into a sluice gate in its wall, as far as the board, even when it is closed.
            for (var side : BathView.sides()) {
                if (!view.gates(i)) {
                    break;
                }
                if (view.gate(i, side) && (!large || !shape.contains(column.getX() + side.getStepX(), column.getZ() + side.getStepZ()))) {
                    GateWater.beside(spout.getLevel(), column, side, origin, origin.getY() + y, pose, consumer, sprite, color);
                }
            }
            boolean running = mouth.near(i);
            if (running) {
                mouth.draw(spout.getLevel(), i, pose, consumer, sprite, x0, y, z0, bottom, color, packed);
            } else {
                Mesh.vertex(matrix, consumer, x0, y, z0, color, u0, v0, packed, UP);
                Mesh.vertex(matrix, consumer, x0, y, z1, color, u0, v1, packed, UP);
                Mesh.vertex(matrix, consumer, x1, y, z1, color, u1, v1, packed, UP);
                Mesh.vertex(matrix, consumer, x1, y, z0, color, u1, v0, packed, UP);
                if (below) {
                    // Shader packs show the waves from below as well.
                    Mesh.vertex(matrix, consumer, x1, y, z0, color, u1, v0, packed, UP);
                    Mesh.vertex(matrix, consumer, x1, y, z1, color, u1, v1, packed, UP);
                    Mesh.vertex(matrix, consumer, x0, y, z1, color, u0, v1, packed, UP);
                    Mesh.vertex(matrix, consumer, x0, y, z0, color, u0, v0, packed, UP);
                }
            }
            if (body != null && clearness < depth - .02) {
                ShaderWater.body(matrix, body, white, column, x0, y - clearness, z0, base, packed);
            }
            if (foam != null && spout.foamCells.containsKey(column)) {
                froth.draw(packs ? ShaderWater.FOAM : consumer, pose, foam, packed, column, spout.foamCells, spout.foamJets, column.getX() - origin.getX(), y,
                    column.getZ() - origin.getZ(), (spout.getLevel().getGameTime() % 24000) + partialTick,
                    eye.distanceToSqr(origin.getX(), surface, origin.getZ()) < 144 && spout.foamCells.size() < 40 ? 16 : 4);
            }
            // Thin tint layers inside the water, so a body standing in it is darkened below the waterline
            // and reads as submerged instead of pasted on top of the surface.
            if (!packs && !far && !large && shape.columns().size() <= 256) {
                int opacity = color >>> 24;
                // Suspended minerals also scatter light below the surface in dense, fresh baths.
                int layerAlpha = Math.max(16, opacity / 2);
                if (naturalTint && opacity > 176) {
                    layerAlpha += (opacity - 176) * 3 / 2;
                }
                int layerColor = layerAlpha << 24 | (color & 0xFFFFFF);
                for (int k = 1; k <= 4 && k * .4 < depth - .05; k++) {
                    float ly = y - k * .4f;
                    int c00 = running ? FallLip.faded(layerColor, mouth.still(i, 0, 0)) : layerColor;
                    int c01 = running ? FallLip.faded(layerColor, mouth.still(i, 0, 1)) : layerColor;
                    int c11 = running ? FallLip.faded(layerColor, mouth.still(i, 1, 1)) : layerColor;
                    int c10 = running ? FallLip.faded(layerColor, mouth.still(i, 1, 0)) : layerColor;
                    Mesh.vertex(matrix, consumer, x0, ly, z0, c00, u0, v0, packed, UP);
                    Mesh.vertex(matrix, consumer, x0, ly, z1, c01, u0, v1, packed, UP);
                    Mesh.vertex(matrix, consumer, x1, ly, z1, c11, u1, v1, packed, UP);
                    Mesh.vertex(matrix, consumer, x1, ly, z0, c10, u1, v0, packed, UP);
                }
            }
        }
        if (far) {
            return;
        }
        if (spout.getLevel() != Minecraft.getInstance().level) {
            IndoorSteam.drawScene(spout, poseStack, buffers);
        }
        Overflow.bath(spout, poseStack, buffers);
        if (spout.vent() || !shape.mouths().isEmpty()) {
            Welling.draw(spout, surface, partialTick, poseStack, buffers);
        }
        JetFoot.bath(spout, poseStack, buffers);
        LakeSteam.draw(spout, surface, partialTick, poseStack);
    }

    /** Red light attenuates faster than blue. Preserve the mineral tint at every depth. */
    private static int deepColour(int base, double depth) {
        double metres = Math.min(7, depth - 1);
        int alpha = Math.min(248, (base >>> 24) + (int) (metres * 9));
        int red = (int) ((base >> 16 & 255) * (1 - .089 * metres));
        int green = (int) ((base >> 8 & 255) * (1 - .054 * metres));
        int blue = (int) ((base & 255) * (1 - .032 * metres));
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    @Override
    public int getViewDistance() {
        return NEAR; // Keep the far-shore vent visible across an alpine lake.
    }

    /** The water of a natural pool is seen as far as the ground it lies in: a lake must not look empty beside its river. */
    @Override
    public boolean shouldRender(BathSpoutBlockEntity spout, Vec3 eye) {
        int reach = spout.vent() ? Math.max(NEAR, Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + 16) : NEAR;
        return Vec3.atCenterOf(spout.getBlockPos()).closerThan(eye, reach);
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
