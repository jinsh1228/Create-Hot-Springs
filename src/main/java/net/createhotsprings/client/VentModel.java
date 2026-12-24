package net.createhotsprings.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.VentRock;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/**
 * Draws a spring vent as the rock round it, with a cleft in the side its water comes out of. The rock is the model of a neighbouring block, so
 * a vent looks like part of any shore, also one of another mod. Where there is no such block, and in the hand, it is a lump of sinter.
 */
final class VentModel extends BakedModelWrapper<BakedModel> {
    private static final ModelProperty<BlockState> ROCK = new ModelProperty<>();
    private static final ModelProperty<ModelData> WITHIN = new ModelProperty<>();
    /** Which of the {@link #CLEFTS} opens here. */
    private static final ModelProperty<Integer> CLEFT = new ModelProperty<>();
    private static final ResourceLocation THROAT = CreateHotSprings.id("block/spring_vent_throat");
    /** How far the throat lies behind the face, in blocks. */
    private static final float DEEP = 3 / 16f;
    /** How dark the wet rock round the cleft is, and that of its walls. */
    private static final float WET = .7f;
    private static final float WALL = .62f;
    private static final int KEPT = 4096;

    /** The shapes of the cleft, in pixels of the face: {@code #} is open. The rock round it is wet. */
    private static final boolean[][] CLEFTS = {
        cleft("....##....", "...####...", "..#####...", ".#######..", ".########.", "..#######.", "..######..", "...#####..", "....###...", ".....#...."),
        cleft("..........", ".###......", ".######...", "..#######.", ".#########", "########..", ".#######..", "...###.##.", "....#.....", ".........."),
        cleft("......##..", ".....###..", "...#####..", "..#####...", "..######..", ".#######..", ".#####....", "..#####...", "...###....", "....#....."),
        cleft("..........", "...####...", ".#######..", "#########.", "##########", ".#########", "..######..", "...#####..", "......##..", ".........."),
    };

    private record Cut(BakedQuad quad, int cleft) { }

    /** The faces already cut, by the quad they were cut from. Emptied when the models are baked anew. */
    private static final Map<Cut, List<BakedQuad>> CUTS = new ConcurrentHashMap<>();
    private static final Map<Integer, List<BakedQuad>> THROATS = new ConcurrentHashMap<>();

    private VentModel(BakedModel original) {
        super(original);
    }

    private static boolean[] cleft(String... rows) {
        var open = new boolean[256];
        for (int y = 0; y < 10; y++) {
            for (int x = 0; x < 10; x++) {
                open[(y + 3) * 16 + x + 3] = rows[y].charAt(x) == '#';
            }
        }
        return open;
    }

    static void register(IEventBus bus) {
        bus.addListener((ModelEvent.ModifyBakingResult event) -> {
            for (var block : blocks()) {
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    event.getModels().computeIfPresent(BlockModelShaper.stateToModelLocation(state), (key, model) -> new VentModel(model));
                }
            }
        });
        bus.addListener((ModelEvent.BakingCompleted event) -> {
            CUTS.clear();
            THROATS.clear();
        });
        bus.addListener((RegisterColorHandlersEvent.Block event) -> event.register((state, level, pos, index) -> {
            var rock = level == null || pos == null ? null : VentRock.pick(level, pos, VentRock.mouth(state));
            return rock == null ? -1 : event.getBlockColors().getColor(rock, level, pos, index);
        }, blocks()));
    }

    private static Block[] blocks() {
        return new Block[] { HSBlocks.SPRING_VENT.get(), HSBlocks.UPWARD_SPRING_VENT.get(), HSBlocks.SMALL_SPRING_VENT.get() };
    }

    private static BakedModel of(BlockState rock) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(rock);
    }

    @Override
    public ModelData getModelData(BlockAndTintGetter level, BlockPos pos, BlockState state, ModelData data) {
        var rock = VentRock.pick(level, pos, VentRock.mouth(state));
        if (rock == null) {
            return data;
        }
        return data.derive().with(ROCK, rock).with(WITHIN, of(rock).getModelData(level, pos, rock, ModelData.EMPTY))
            .with(CLEFT, (int) (state.getSeed(pos) >>> 7 & 7)).build();
    }

    private static ModelData within(ModelData data) {
        var within = data.get(WITHIN);
        return within == null ? ModelData.EMPTY : within;
    }

    @Override
    public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource random, ModelData data, @Nullable RenderType type) {
        var rock = data.get(ROCK);
        if (rock == null || state == null) {
            return originalModel.getQuads(state, side, random, data, type);
        }
        var model = of(rock);
        var within = within(data);
        boolean drawn = type == null || model.getRenderTypes(rock, random, within).contains(type);
        if (side != VentRock.mouth(state)) {
            return drawn ? model.getQuads(rock, side, random, within, type) : List.of();
        }
        int cleft = data.get(CLEFT);
        var quads = new ArrayList<BakedQuad>();
        if (drawn) {
            for (var quad : model.getQuads(rock, side, random, within, type)) {
                if (CUTS.size() >= KEPT) {
                    CUTS.clear();
                }
                quads.addAll(CUTS.computeIfAbsent(new Cut(quad, cleft), VentModel::cut));
            }
        }
        if (type == null || type == RenderType.solid()) {
            quads.addAll(THROATS.computeIfAbsent(cleft << 3 | side.ordinal(), key -> throat(side, cleft)));
        }
        return quads;
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
        var rock = data.get(ROCK);
        return rock == null ? super.getRenderTypes(state, random, data)
            : ChunkRenderTypeSet.union(ChunkRenderTypeSet.of(RenderType.solid()), of(rock).getRenderTypes(rock, random, within(data)));
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        var rock = data.get(ROCK);
        return rock == null ? super.getParticleIcon(data) : of(rock).getParticleIcon(within(data));
    }

    // ---- The cleft ----

    /** Half of the clefts are mirrored, so that there are eight of them. */
    private static boolean open(int cleft, int s, int t) {
        return s >= 0 && s < 16 && t >= 0 && t < 16 && CLEFTS[cleft & 3][t * 16 + ((cleft & 4) != 0 ? 15 - s : s)];
    }

    private static boolean wet(int cleft, int s, int t) {
        return open(cleft, s + 1, t) || open(cleft, s - 1, t) || open(cleft, s, t + 1) || open(cleft, s, t - 1);
    }

    /** The first of the two axes that lie in a face, then the second. */
    private static int across(Direction side) {
        return side.getAxis() == Direction.Axis.X ? 2 : 0;
    }

    private static int down(Direction side) {
        return side.getAxis() == Direction.Axis.Y ? 2 : 1;
    }

    /** A pixel of the cleft at a height of the face: the shapes are drawn from the top, and the blocks count from below. */
    private static int row(Direction side, int t) {
        return side.getAxis() == Direction.Axis.Y ? t : 15 - t;
    }

    /** The rest of one quad of the rock's face round the cleft, with the texture where it was. */
    private static List<BakedQuad> cut(Cut from) {
        var quad = from.quad();
        var side = quad.getDirection();
        var corners = quad.getVertices();
        int a = across(side);
        int b = down(side);
        float s0 = Float.MAX_VALUE;
        float t0 = Float.MAX_VALUE;
        float s1 = -Float.MAX_VALUE;
        float t1 = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float s = value(corners, i, a);
            float t = value(corners, i, b);
            s0 = Math.min(s0, s);
            s1 = Math.max(s1, s);
            t0 = Math.min(t0, t);
            t1 = Math.max(t1, t);
        }
        for (int i = 0; i < 4; i++) {
            float s = value(corners, i, a);
            float t = value(corners, i, b);
            if (Math.min(s - s0, s1 - s) > 1e-3 || Math.min(t - t0, t1 - t) > 1e-3 || s1 - s0 < 1e-3 || t1 - t0 < 1e-3) {
                return List.of(quad);
            }
        }
        var pieces = new ArrayList<BakedQuad>();
        for (int row = 0; row < 16; row++) {
            int t = row(side, row);
            int start = 0;
            while (start < 16) {
                int kind = kind(from.cleft(), start, t);
                int end = start + 1;
                while (end < 16 && kind(from.cleft(), end, t) == kind) {
                    end++;
                }
                // Rows without a cleft are laid together with those that follow.
                int rows = 1;
                if (start == 0 && end == 16) {
                    while (row + rows < 16 && plain(from.cleft(), row(side, row + rows))) {
                        rows++;
                    }
                }
                if (kind != 0) {
                    float from0 = Math.max(s0, start / 16f);
                    float to0 = Math.min(s1, end / 16f);
                    float from1 = Math.max(t0, row / 16f);
                    float to1 = Math.min(t1, (row + rows) / 16f);
                    if (to0 - from0 > 1e-4 && to1 - from1 > 1e-4) {
                        pieces.add(piece(quad, a, b, s0, t0, s1, t1, from0, from1, to0, to1, kind == 1 ? WET : 1));
                    }
                }
                if (rows > 1) {
                    row += rows - 1;
                }
                start = end;
            }
        }
        if (s1 - s0 > .99f && t1 - t0 > .99f) {
            walls(pieces, quad, from.cleft(), corners(quad.getVertices(), a, b, s0, t0, s1, t1));
        }
        return List.copyOf(pieces);
    }

    /** 0 for a pixel of the cleft, 1 for wet rock beside it, 2 for the rest. */
    private static int kind(int cleft, int s, int t) {
        return open(cleft, s, t) ? 0 : wet(cleft, s, t) ? 1 : 2;
    }

    private static boolean plain(int cleft, int t) {
        for (int s = 0; s < 16; s++) {
            if (kind(cleft, s, t) != 2) {
                return false;
            }
        }
        return true;
    }

    private static float value(int[] vertices, int vertex, int offset) {
        return Float.intBitsToFloat(vertices[vertex * IQuadTransformer.STRIDE + offset]);
    }

    /** The part of an upright quad between the given edges. */
    private static BakedQuad piece(BakedQuad quad, int a, int b, float s0, float t0, float s1, float t1, float from0, float from1, float to0, float to1,
            float shade) {
        var whole = quad.getVertices();
        var part = whole.clone();
        var uv = corners(whole, a, b, s0, t0, s1, t1);
        for (int i = 0; i < 4; i++) {
            float s = value(whole, i, a) > (s0 + s1) / 2 ? to0 : from0;
            float t = value(whole, i, b) > (t0 + t1) / 2 ? to1 : from1;
            int at = i * IQuadTransformer.STRIDE;
            part[at + a] = Float.floatToRawIntBits(s);
            part[at + b] = Float.floatToRawIntBits(t);
            var place = between(uv, (s - s0) / (s1 - s0), (t - t0) / (t1 - t0));
            part[at + IQuadTransformer.UV0] = Float.floatToRawIntBits(place[0]);
            part[at + IQuadTransformer.UV0 + 1] = Float.floatToRawIntBits(place[1]);
            part[at + IQuadTransformer.COLOR] = darker(whole[at + IQuadTransformer.COLOR], shade);
        }
        return new BakedQuad(part, quad.getTintIndex(), quad.getDirection(), quad.getSprite(), quad.isShade(), quad.hasAmbientOcclusion());
    }

    /** The places in the texture at the corners of a quad, the near ones first. */
    private static float[][] corners(int[] vertices, int a, int b, float s0, float t0, float s1, float t1) {
        float[][] uv = new float[4][];
        for (int i = 0; i < 4; i++) {
            boolean farS = value(vertices, i, a) > (s0 + s1) / 2;
            boolean farT = value(vertices, i, b) > (t0 + t1) / 2;
            uv[(farS ? 1 : 0) + (farT ? 2 : 0)] = new float[] { value(vertices, i, IQuadTransformer.UV0), value(vertices, i, IQuadTransformer.UV0 + 1) };
        }
        return uv;
    }

    /** The texture lies evenly over the face: its slope can be read off three corners. */
    private static float[] between(float[][] uv, float s, float t) {
        return new float[] { uv[0][0] + (uv[1][0] - uv[0][0]) * s + (uv[2][0] - uv[0][0]) * t,
            uv[0][1] + (uv[1][1] - uv[0][1]) * s + (uv[2][1] - uv[0][1]) * t };
    }

    private static int darker(int color, float shade) {
        int out = color & 0xFF000000;
        for (int bits = 0; bits < 24; bits += 8) {
            out |= (int) ((color >>> bits & 0xFF) * shade) << bits;
        }
        return out;
    }

    /** The walls of the cleft: every pixel of the rock beside it goes on inward. */
    private static void walls(List<BakedQuad> out, BakedQuad quad, int cleft, float[][] uv) {
        var side = quad.getDirection();
        for (int t = 0; t < 16; t++) {
            for (int s = 0; s < 16; s++) {
                if (!open(cleft, s, row(side, t))) {
                    continue;
                }
                for (int turn = 0; turn < 4; turn++) {
                    int ds = turn == 0 ? -1 : turn == 1 ? 1 : 0;
                    int dt = turn == 2 ? -1 : turn == 3 ? 1 : 0;
                    if (open(cleft, s + ds, row(side, t + dt))) {
                        continue;
                    }
                    float edgeS = s + Math.max(ds, 0);
                    float edgeT = t + Math.max(dt, 0);
                    float[][] at = { point(side, edgeS, edgeT, 0), point(side, edgeS + Math.abs(dt), edgeT + Math.abs(ds), 0),
                        point(side, edgeS + Math.abs(dt), edgeT + Math.abs(ds), DEEP), point(side, edgeS, edgeT, DEEP) };
                    var place = between(uv, (s + ds + .5f) / 16, (t + dt + .5f) / 16);
                    var facing = Direction.fromAxisAndDirection(Direction.Axis.VALUES[ds != 0 ? across(side) : down(side)],
                        ds + dt < 0 ? Direction.AxisDirection.POSITIVE : Direction.AxisDirection.NEGATIVE);
                    // The light is that before the mouth: the blocks beside the vent are dark, being solid.
                    float shade = facing == Direction.UP ? 1.3f : facing == Direction.DOWN ? .75f : 1;
                    out.add(quad(quad.getSprite(), quad.getTintIndex(), side, facing, at, new float[][] { place, place, place, place },
                        darker(-1, WALL * shade)));
                }
            }
        }
    }

    /** What is seen through the cleft: the dark rock behind it. */
    private static List<BakedQuad> throat(Direction side, int cleft) {
        var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(THROAT);
        var quads = new ArrayList<BakedQuad>();
        for (int row = 0; row < 16; row++) {
            int t = row(side, row);
            for (int start = 0; start < 16; start++) {
                if (!open(cleft, start, t)) {
                    continue;
                }
                int end = start + 1;
                while (open(cleft, end, t)) {
                    end++;
                }
                quads.add(plane(sprite, side, start, row, end, row + 1));
                start = end;
            }
        }
        return List.copyOf(quads);
    }

    private static float[] point(Direction side, float s, float t, float deep) {
        var at = new float[3];
        at[across(side)] = s / 16;
        at[down(side)] = t / 16;
        boolean far = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        at[3 - across(side) - down(side)] = far ? 1 - deep : deep;
        return at;
    }

    private static BakedQuad plane(TextureAtlasSprite sprite, Direction side, int s0, int t0, int s1, int t1) {
        float[][] at = { point(side, s0, t0, DEEP), point(side, s1, t0, DEEP), point(side, s1, t1, DEEP), point(side, s0, t1, DEEP) };
        float u0 = sprite.getU(s0 / 16f);
        float u1 = sprite.getU(s1 / 16f);
        float v0 = sprite.getV(t0 / 16f);
        float v1 = sprite.getV(t1 / 16f);
        return quad(sprite, -1, side, side, at, new float[][] { { u0, v0 }, { u1, v0 }, { u1, v1 }, { u0, v1 } }, -1);
    }

    /** The corners are turned round where they would face away. A face is lit as those towards {@code lit} are. */
    private static BakedQuad quad(TextureAtlasSprite sprite, int tint, Direction lit, Direction facing, float[][] at, float[][] uv, int color) {
        float[] a = { at[1][0] - at[0][0], at[1][1] - at[0][1], at[1][2] - at[0][2] };
        float[] b = { at[2][0] - at[1][0], at[2][1] - at[1][1], at[2][2] - at[1][2] };
        float along = (a[1] * b[2] - a[2] * b[1]) * facing.getStepX() + (a[2] * b[0] - a[0] * b[2]) * facing.getStepY()
            + (a[0] * b[1] - a[1] * b[0]) * facing.getStepZ();
        var vertices = new int[4 * IQuadTransformer.STRIDE];
        int normal = (byte) (facing.getStepX() * 127) & 0xFF | ((byte) (facing.getStepY() * 127) & 0xFF) << 8
            | ((byte) (facing.getStepZ() * 127) & 0xFF) << 16;
        for (int i = 0; i < 4; i++) {
            int from = along >= 0 ? i : 3 - i;
            int to = i * IQuadTransformer.STRIDE;
            for (int c = 0; c < 3; c++) {
                vertices[to + c] = Float.floatToRawIntBits(at[from][c]);
            }
            vertices[to + IQuadTransformer.COLOR] = color;
            vertices[to + IQuadTransformer.UV0] = Float.floatToRawIntBits(uv[from][0]);
            vertices[to + IQuadTransformer.UV0 + 1] = Float.floatToRawIntBits(uv[from][1]);
            vertices[to + IQuadTransformer.NORMAL] = normal;
        }
        return new BakedQuad(vertices, tint, lit, sprite, true);
    }
}
