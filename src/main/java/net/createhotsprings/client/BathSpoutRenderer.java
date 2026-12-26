package net.createhotsprings.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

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
    static final ResourceLocation FOAM = ResourceLocation.withDefaultNamespace("block/snow");
    /**
     * Without a shader pack the clearest water of a spring would leave the bed of a lake as plain as if it were dry. Its surface is at least as
     * opaque as this at the shore, more with every block of depth, and nowhere more than the last of these.
     */
    private static final int SHORE = 0xB0;
    private static final int PER_BLOCK = 32;
    private static final int DEEPEST = 0xFF;
    /** The fewest columns of a hot spring lake. The smaller natural pools are all narrower, or a single block deep. */
    private static final int LAKE_COLUMNS = 100;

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
    /** How deep a swimmer reaches down from the surface, and how far from the eye it matters. */
    private static final double BODY = 2;
    private static final int CLOSE = 20;
    /** Deeper water is not cloudier to look into. */
    private static final double HAZE_ENDS = 12;
    private static final org.joml.Vector3f UP = new org.joml.Vector3f();
    private static final org.joml.Matrix4f CLIP = new org.joml.Matrix4f();
    private static final org.joml.FrustumIntersection FRUSTUM = new org.joml.FrustumIntersection();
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
        boolean volume = clearness != Float.POSITIVE_INFINITY && RayWater.loaded() && ShaderPacks.rayOverlay();
        var body = volume || clearness == Float.POSITIVE_INFINITY ? null : buffers.getBuffer(RenderType.solid());
        var white = body == null ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CLOUD);
        // Where a pack paints all water alike, the colour of cloudy water lies on it. That of a blue grotto is clear.
        var veil = !packs || below || spout.origin() == net.createhotsprings.bath.SpringVentBlock.Origin.SEA_CAVE || !ShaderPacks.paintsWater()
            || ShaderWater.veilAlpha(base >>> 24) == 0 ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(CLOUD);
        // Ponder draws its scene into a target of its own: use the plain translucent type there.
        boolean kept = !packs && spout.getLevel() == Minecraft.getInstance().level && WaterBuffer.fits(pose);
        var consumer = kept ? null : packs ? ShaderWater.SURFACE.layer(volume ? RayWater.CLOUD : RayWater.SURFACE)
            : spout.getLevel() == Minecraft.getInstance().level ? WorldWater.surface() : translucent(buffers);
        // In clear and in blue water, nothing does.
        var haze = volume || below || spout.origin() == net.createhotsprings.bath.SpringVentBlock.Origin.SEA_CAVE ? Haze.NONE
            : Haze.of(base >>> 24, shape.depth(), far ? 1 : large ? 2 : columnsLimit(shape.columns().size()));
        // A swimmer stands in the uppermost blocks of a lake, where two sheets for all of its depth would leave them in plain sight.
        var fine = large && !far && haze.layers() == 2 && haze.reach() > BODY ? Haze.of(base >>> 24, BODY, 6) : null;
        double clock = spout.getLevel().getGameTime() % 240000 + partialTick;
        boolean above = spout.getLevel() == Minecraft.getInstance().level && eye.y > surface;
        var murk = kept || haze.layers() == 0 ? null : packs ? ShaderWater.HAZE : above ? WorldWater.clouds() : consumer;
        var cloud = haze.layers() == 0 ? null : Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(packs ? CLOUD : FOAM);
        // The ripples of the texture would look like gravel on thick water, so they lie on it more softly.
        float calm = packs ? 1 : 1 - .6f * Haze.thickness(base >>> 24);
        boolean lake = !packs && spout.vent() && spout.origin() != net.createhotsprings.bath.SpringVentBlock.Origin.SEA_CAVE && shape.depth() > 1
            && shape.columns().size() >= LAKE_COLUMNS;
        var paint = new Paint(eye, look, sprite, foam, white, cloud, veil, base, surface, y, clearness, volume, far, large, packs, below, haze, fine, clock,
            calm, lake);
        if (kept) {
            keep(spout, paint, above, pose);
        } else {
            boolean cullBath = spout.getLevel() == Minecraft.getInstance().level && LakeSteam.canCull();
            boolean bathVisible = true;
            if (cullBath) {
                CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                    .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
                FRUSTUM.set(CLIP, false);
                var b = spout.renderBounds();
                bathVisible = FRUSTUM.testAab((float) (b.minX - eye.x) - 1f, (float) (b.minY - eye.y) - 1f, (float) (b.minZ - eye.z) - 1f,
                    (float) (b.maxX - eye.x) + 1f, (float) (b.maxY - eye.y) + 1f, (float) (b.maxZ - eye.z) + 1f);
            }
            if (bathVisible) {
                paint(spout, paint, pose, consumer, murk, body, false);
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

    /** All that the look of the water of a bath depends on in a frame. */
    private record Paint(Vec3 eye, org.joml.Vector3f look, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite,
        net.minecraft.client.renderer.texture.TextureAtlasSprite foam, net.minecraft.client.renderer.texture.TextureAtlasSprite white,
        net.minecraft.client.renderer.texture.TextureAtlasSprite cloud, net.minecraft.client.renderer.texture.TextureAtlasSprite veil, int base,
        double surface, float y, float clearness, boolean volume, boolean far, boolean large, boolean packs, boolean below, Haze haze, Haze fine, double clock,
        float calm, boolean lake) { }

    /** The surface of a bath and the cloudiness below it, as they were last worked out for the world without a shader pack. */
    static final class Kept {
        private final WaterBuffer surface = new WaterBuffer(0);
        private final WaterBuffer clouds = new WaterBuffer(1);
        private net.createhotsprings.bath.BathShape shape;
        private int base;
        private float y;
        private boolean far;
        private boolean above;
        private Haze haze;
        private long surfaceNext;
        private long cloudsNext;
    }

    /** Within so many blocks the clouds in the water are seen to drift, and light and covers are looked at as soon as they may be. */
    private static final int DRIFTS = 40;
    private static final int WATCHED = 64;
    /** Milliseconds between two steps of the drift, and between two looks at a bath that is far away. */
    private static final long STEP = 50;
    private static final long SELDOM = 1000;

    /** Draws the water from the graphics card, after working it out again if it may have changed. */
    private void keep(BathSpoutBlockEntity spout, Paint paint, boolean above, PoseStack.Pose pose) {
        var view = BathView.of(spout);
        var kept = view.water;
        long now = net.minecraft.Util.getMillis();
        boolean stateChanged = kept.shape != spout.shape() || kept.base != paint.base || kept.y != paint.y
            || kept.far != paint.far || kept.above != above || !paint.haze.equals(kept.haze);
        boolean rebuildSurface = kept.surface.lost() || stateChanged || now >= kept.surfaceNext
            || (!above && (kept.clouds.lost() || now >= kept.cloudsNext));
        boolean rebuildClouds = above && paint.haze.layers() > 0
            && (kept.clouds.lost() || stateChanged || rebuildSurface || now >= kept.cloudsNext);
        if (rebuildSurface || rebuildClouds) {
            double away = spout.shape().bounds().distanceToSqr(paint.eye);
            long lookStep = away < WATCHED * WATCHED ? net.createhotsprings.flow.ChannelEntity.LOOK_AGAIN
                : SELDOM + (spout.getBlockPos().hashCode() & 255);
            long driftStep = paint.haze.layers() > 0 && away < DRIFTS * DRIFTS ? STEP : lookStep;
            var order = com.mojang.blaze3d.vertex.VertexSorting.byDistance(above ? at -> -at.y() : at -> at.y());
            if (rebuildSurface) {
                kept.surfaceNext = now + lookStep;
                kept.cloudsNext = now + driftStep;
                kept.shape = spout.shape();
                kept.base = paint.base;
                kept.y = paint.y;
                kept.far = paint.far;
                kept.above = above;
                kept.haze = paint.haze;
                var out = kept.surface.fill();
                var clouds = kept.clouds.fill();
                paint(spout, paint, new PoseStack().last(), out, paint.haze.layers() == 0 ? null : above ? clouds : out, null, true);
                kept.surface.filled(order, above ? 1 : 0);
                kept.clouds.filled(order, above ? 1 : 0);
            } else {
                kept.cloudsNext = now + driftStep;
                var clouds = kept.clouds.fill();
                paint(spout, paint, new PoseStack().last(), null, clouds, null, true);
                kept.clouds.filled(order, 1);
            }
        }
        WorldWater.clouds(kept.clouds, pose);
        WorldWater.surface(kept.surface, pose);
        if (paint.foam != null) {
            drawCachedFroth(spout, view, paint, pose, WorldWater.surface());
        }
    }

    private void drawCachedFroth(BathSpoutBlockEntity spout, BathView view, Paint paint, PoseStack.Pose pose, VertexConsumer out) {
        var origin = spout.getBlockPos();
        int n = paint.eye.distanceToSqr(origin.getX(), paint.surface, origin.getZ()) < 144 && spout.foamCells.size() < 40 ? 16 : 4;
        long step = Math.round(paint.clock * 1.5);
        int foamHash = spout.foamCells.size() * 31 + spout.foamJets.size();
        if (view.frothStep != step || view.frothY != paint.y || view.frothSubdiv != n || view.frothHash != foamHash
                || view.frothSprite != paint.foam) {
            view.frothStep = step;
            view.frothY = paint.y;
            view.frothSubdiv = n;
            view.frothHash = foamHash;
            view.frothSprite = paint.foam;
            view.frothMesh.clear();
            var identity = new PoseStack().last();
            var shape = spout.shape();
            int level = (int) Math.floor(paint.surface);
            float time = (float) (paint.clock % 24000);
            for (int i = 0; i < shape.columns().size(); i++) {
                var column = shape.columns().get(i);
                if (spout.foamCells.containsKey(column) && paint.surface - shape.bottomY(column) > .002) {
                    view.look(spout, i, column, level);
                    if (!view.covered(i)) {
                        froth.draw(view.frothMesh, identity, paint.foam, view.light(i), column, spout.foamCells, spout.foamJets,
                            column.getX() - origin.getX(), paint.y, column.getZ() - origin.getZ(), time, n);
                    }
                }
            }
        }
        view.frothMesh.drawLit(pose, out);
    }

    private void froth(BathSpoutBlockEntity spout, Paint paint, PoseStack.Pose pose, VertexConsumer out, net.minecraft.core.BlockPos column, int light) {
        var origin = spout.getBlockPos();
        froth.draw(out, pose, paint.foam, light, column, spout.foamCells, spout.foamJets, column.getX() - origin.getX(), paint.y,
            column.getZ() - origin.getZ(), (float) (paint.clock % 24000),
            paint.eye.distanceToSqr(origin.getX(), paint.surface, origin.getZ()) < 144 && spout.foamCells.size() < 40 ? 16 : 4);
    }

    /** Puts out the vertices of the water: its surface, what hangs in it ({@code murk}, may be null) and what shader packs need below it. */
    private void paint(BathSpoutBlockEntity spout, Paint paint, PoseStack.Pose pose, VertexConsumer consumer, VertexConsumer murk, VertexConsumer body, boolean kept) {
        var shape = spout.shape();
        var origin = spout.getBlockPos();
        var eye = paint.eye;
        var look = paint.look;
        var sprite = paint.sprite;
        var cloud = paint.cloud;
        int base = paint.base;
        double surface = paint.surface;
        float y = paint.y;
        float clearness = paint.clearness;
        boolean far = paint.far;
        boolean large = paint.large;
        boolean packs = paint.packs;
        boolean below = paint.below;
        var haze = paint.haze;
        var fine = paint.fine;
        double clock = paint.clock;
        float calm = paint.calm;
        // One that is kept is drawn in whatever direction the eye turns.
        boolean ahead = large && !kept;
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
        mouth.colored(spout, base);
        float bottom = (float) (Math.ceil(surface - 1e-3) - 1 - origin.getY());
        boolean cullColumns = !kept && columns.size() > 16 && spout.getLevel() == Minecraft.getInstance().level && LakeSteam.canCull();
        if (cullColumns) {
            CLIP.set(com.mojang.blaze3d.systems.RenderSystem.getProjectionMatrix())
                .mul(com.mojang.blaze3d.systems.RenderSystem.getModelViewMatrix());
            FRUSTUM.set(CLIP, false);
        }
        // How far the water of a lake stands below its brim.
        double drained = columns.isEmpty() ? 0 : Math.max(0, columns.getFirst().getY() + 1 - surface);
        for (int i = 0, count = columns.size(); i < count; i++) {
            var column = columns.get(i);
            // Include a margin for the water extending into an adjacent gate.
            if (ahead && (column.getX() + .5 - eye.x) * look.x() + (surface - eye.y) * look.y()
                    + (column.getZ() + .5 - eye.z) * look.z() < -1.6) {
                continue;
            }
            // A bath cover lies on the water there.
            double depth = surface - (shape.uniform() ? shape.bottomY() : shape.bottomY(column));
            if (depth <= .002) {
                continue;
            }
            if (cullColumns) {
                float reach = 1.9f + .5f * (float) depth;
                if (!FRUSTUM.testSphere((float) (column.getX() + .5 - eye.x), (float) (surface - .5 * depth - eye.y),
                        (float) (column.getZ() + .5 - eye.z), reach)) {
                    continue;
                }
            }
            view.look(spout, i, column, level);
            if (view.covered(i)) {
                continue;
            }
            int color = paint.volume || depth <= 1 || shape.uniform() ? base : deepColour(base, 1 + (depth - 1) * mouth.deep(i));
            int ripples = calm == 1 ? color : Math.round((color >>> 24) * calm) << 24 | color & 0xFFFFFF;
            float x0 = column.getX() - origin.getX();
            float z0 = column.getZ() - origin.getZ();
            float x1 = x0 + 1;
            float z1 = z0 + 1;
            int packed = view.light(i);
            // The bath goes on into a sluice gate in its wall, as far as the board, even when it is closed.
            if (consumer != null) {
                for (var side : BathView.sides()) {
                    if (!view.gates(i)) {
                        break;
                    }
                    if (view.gate(i, side) && (!large || !shape.contains(column.getX() + side.getStepX(), column.getZ() + side.getStepZ()))) {
                        GateWater.beside(spout.getLevel(), column, side, origin, origin.getY() + y, pose, consumer, sprite, ripples);
                        if (paint.veil != null) {
                            GateWater.beside(spout.getLevel(), column, side, origin, origin.getY() + y + ShaderWater.VEIL_RISE, pose, ShaderWater.SKIN,
                                paint.veil, ShaderWater.veilAlpha(color >>> 24) << 24 | color & 0xFFFFFF);
                        }
                    }
                }
            }
            // Over a lake the light goes smoothly from corner to corner, as the depth does: in the dark its steps would show through the water.
            int l00 = packed;
            int l01 = packed;
            int l11 = packed;
            int l10 = packed;
            if (paint.lake || paint.volume) {
                l00 = view.cornerLight(column.getX(), column.getZ(), packed);
                l01 = view.cornerLight(column.getX(), column.getZ() + 1, packed);
                l11 = view.cornerLight(column.getX() + 1, column.getZ() + 1, packed);
                l10 = view.cornerLight(column.getX() + 1, column.getZ(), packed);
            }
            boolean running = mouth.near(i);
            if (consumer != null) {
                if (running) {
                    mouth.draw(spout.getLevel(), i, pose, consumer, sprite, x0, y, z0, bottom,
                        paint.lake ? hiding(ripples, lakeAlpha(depth), mouth.deep(i), calm) : ripples, packed);
                } else {
                    int c00 = ripples;
                    int c01 = ripples;
                    int c11 = ripples;
                    int c10 = ripples;
                    if (paint.lake) {
                        // Corner by corner, so that the depth does not show in squares.
                        float deep = mouth.deep(i);
                        c00 = lakeColour(base, depthAtCorner(shape, column.getX(), column.getZ(), drained), deep, calm);
                        c01 = lakeColour(base, depthAtCorner(shape, column.getX(), column.getZ() + 1, drained), deep, calm);
                        c11 = lakeColour(base, depthAtCorner(shape, column.getX() + 1, column.getZ() + 1, drained), deep, calm);
                        c10 = lakeColour(base, depthAtCorner(shape, column.getX() + 1, column.getZ(), drained), deep, calm);
                    }
                    Mesh.vertex(matrix, consumer, x0, y, z0, c00, u0, v0, l00, UP);
                    Mesh.vertex(matrix, consumer, x0, y, z1, c01, u0, v1, l01, UP);
                    Mesh.vertex(matrix, consumer, x1, y, z1, c11, u1, v1, l11, UP);
                    Mesh.vertex(matrix, consumer, x1, y, z0, c10, u1, v0, l10, UP);
                    if (below) {
                        // Shader packs show the waves from below as well.
                        Mesh.vertex(matrix, consumer, x1, y, z0, ripples, u1, v0, packed, UP);
                        Mesh.vertex(matrix, consumer, x1, y, z1, ripples, u1, v1, packed, UP);
                        Mesh.vertex(matrix, consumer, x0, y, z1, ripples, u0, v1, packed, UP);
                        Mesh.vertex(matrix, consumer, x0, y, z0, ripples, u0, v0, packed, UP);
                    }
                }
            }
            if (consumer != null && paint.veil != null) {
                veil(matrix, paint, column, x0, z0, color, running ? mouth : null, i, packed);
            }
            if (body != null && clearness < depth - .02) {
                ShaderWater.body(matrix, body, paint.white, column, x0, y - clearness, z0, base, packed);
            }
            if (paint.foam != null && !kept && consumer != null && spout.foamCells.containsKey(column)) {
                froth(spout, paint, pose, packs ? ShaderWater.FOAM.layer(RayWater.FOAM) : consumer, column, packed);
            }
            // What hangs in the water hides what stands in it, the more the deeper it is.
            if (murk != null && (body == null || clearness >= depth - .02)) {
                boolean close = fine != null && Math.abs(column.getX() + .5 - eye.x) < CLOSE && Math.abs(column.getZ() + .5 - eye.z) < CLOSE;
                haze(matrix, murk, cloud, close ? fine : haze, depth, column, clock, eye, eye.y - surface, x0, y, z0, base, running ? mouth : null, i, l00, l01, l11, l10);
                if (close && depth > BODY + .1) {
                    haze(matrix, murk, cloud, Haze.below(base >>> 24, BODY, Math.min(depth, HAZE_ENDS)), depth, column, clock, eye, eye.y - surface, x0, y, z0,
                        base, running ? mouth : null, i, l00, l01, l11, l10);
                }
            }
            // Thin tint layers inside the water, so a body standing in it is darkened below the waterline
            // and reads as submerged instead of pasted on top of the surface.
            if (consumer != null && !packs && !far && !large && shape.columns().size() <= 256) {
                int opacity = color >>> 24;
                int layerColor = Math.max(16, opacity / 2) << 24 | (color & 0xFFFFFF);
                for (int k = 1; k <= 4 && k * .4 < Math.min(depth - .05, haze.reach()); k++) {
                    float ly = y - k * .4f;
                    int c00 = running ? FallLip.faded(layerColor, mouth.still(i, 0, 0)) : layerColor;
                    int c01 = running ? FallLip.faded(layerColor, mouth.still(i, 0, 1)) : layerColor;
                    int c11 = running ? FallLip.faded(layerColor, mouth.still(i, 1, 1)) : layerColor;
                    int c10 = running ? FallLip.faded(layerColor, mouth.still(i, 1, 0)) : layerColor;
                    Mesh.vertex(matrix, consumer, x0, ly, z0, c00, u0, v0, l00, UP);
                    Mesh.vertex(matrix, consumer, x0, ly, z1, c01, u0, v1, l01, UP);
                    Mesh.vertex(matrix, consumer, x1, ly, z1, c11, u1, v1, l11, UP);
                    Mesh.vertex(matrix, consumer, x1, ly, z0, c10, u1, v0, l10, UP);
                }
            }
        }
    }

    /** The least opacity of a lake's surface over water this deep. */
    private static int lakeAlpha(double depth) {
        return Math.min(DEEPEST, SHORE + (int) Math.round(PER_BLOCK * Math.max(0, depth - 1)));
    }

    /** How deep the water is at a corner of the blocks, of all the columns that meet there. */
    private static double depthAtCorner(net.createhotsprings.bath.BathShape shape, int x, int z, double drained) {
        int sum = 0;
        int count = 0;
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                int depth = shape.depthAt(x + dx, z + dz);
                if (depth > 0) {
                    sum += depth;
                    count++;
                }
            }
        }
        return count == 0 ? 0 : (double) sum / count - drained;
    }

    /** The colour of a lake's surface over water this deep. */
    private static int lakeColour(int base, double depth, float deep, float calm) {
        int color = depth <= 1 ? base : deepColour(base, 1 + (depth - 1) * deep);
        int ripples = calm == 1 ? color : Math.round((color >>> 24) * calm) << 24 | color & 0xFFFFFF;
        return hiding(ripples, lakeAlpha(depth), deep, calm);
    }

    /**
     * A colour made at least as opaque as a lake's surface has to be.
     *
     * @param deep how far from a river, from 0 to 1: at its mouth the lake is as opaque as the river
     * @param calm how softly the ripples lie on thick water, whose clouds hide the bed without them
     */
    private static int hiding(int color, int lake, float deep, float calm) {
        int least = Math.round((HotStreamClient.LEAST_ALPHA + (lake - HotStreamClient.LEAST_ALPHA) * deep) * calm);
        return color >>> 24 >= least ? color : least << 24 | color & 0xFFFFFF;
    }

    /** The veil over one column, drifting and gleaming as the sheets of haze do. */
    private static void veil(org.joml.Matrix4f matrix, Paint paint, net.minecraft.core.BlockPos cell, float x, float z, int color, RiverMouth mouth,
            int column, int light) {
        int tint = ShaderWater.veilAlpha(color >>> 24) << 24 | color & 0xFFFFFF;
        double height = paint.eye.y - paint.surface;
        float murk = mouth == null ? 0 : Haze.murk(color >>> 24);
        float y = paint.y + ShaderWater.VEIL_RISE;
        for (int corner = 0; corner < 4; corner++) {
            int dx = corner >> 1;
            int dz = corner == 1 || corner == 2 ? 1 : 0;
            Mesh.vertex(matrix, ShaderWater.SKIN, x + dx, y, z + dz,
                corner(tint, cell.getX() + dx, cell.getZ() + dz, height, paint.clock, paint.eye, light, mouth, column, dx, dz, murk),
                paint.veil.getU(dx), paint.veil.getV(dz), light, UP);
        }
    }

    /** The most sheets of haze for a bath of this many columns. */
    private static int columnsLimit(int columns) {
        return columns <= 64 ? 11 : 5;
    }

    /** The sheets of cloudy water over one column. Each hides an equal part of what is left to see below it. */
    private static void haze(org.joml.Matrix4f matrix, VertexConsumer out, net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, Haze haze,
            double depth, net.minecraft.core.BlockPos cell, double clock, Vec3 eye, double height, float x, float y, float z, int base, RiverMouth mouth, int column,
            int l00, int l01, int l11, int l10) {
        // A single texel, without a pattern. For shader packs it has to be the whole texture, whose fainter copies they are given.
        boolean plain = out != ShaderWater.HAZE;
        int color = haze.alpha() << 24 | base & 0xFFFFFF;
        float murk = mouth == null ? 0 : Haze.murk(base >>> 24);
        int c0 = corner(color, cell.getX(), cell.getZ(), height, clock, eye, l00, mouth, column, 0, 0, murk);
        int c1 = corner(color, cell.getX(), cell.getZ() + 1, height, clock, eye, l01, mouth, column, 0, 1, murk);
        int c2 = corner(color, cell.getX() + 1, cell.getZ() + 1, height, clock, eye, l11, mouth, column, 1, 1, murk);
        int c3 = corner(color, cell.getX() + 1, cell.getZ(), height, clock, eye, l10, mouth, column, 1, 0, murk);
        for (int layer = 0; layer < haze.layers(); layer++) {
            float down = haze.depth(layer);
            if (down > depth - .02) {
                return;
            }
            for (int corner = 0; corner < 4; corner++) {
                int dx = corner >> 1;
                int dz = corner == 1 || corner == 2 ? 1 : 0;
                int tint = corner == 0 ? c0 : corner == 1 ? c1 : corner == 2 ? c2 : c3;
                int light = corner == 0 ? l00 : corner == 1 ? l01 : corner == 2 ? l11 : l10;
                Mesh.vertex(matrix, out, x + dx, y - down, z + dz, tint, plain ? sprite.getU(.5f) : sprite.getU(dx), plain ? sprite.getV(.5f) : sprite.getV(dz), light, UP);
            }
        }
    }

    private static int corner(int color, int x, int z, double height, double clock, Vec3 eye, int light, RiverMouth mouth, int column, int dx, int dz, float murk) {
        return mouth == null ? Haze.shaded(color, x, z, height, clock, eye, light, 1)
            : FallLip.faded(Haze.shaded(color, x, z, height, clock, eye, light, mouth.still(column, dx, dz)), mouth.cloud(column, dx, dz, murk));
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
