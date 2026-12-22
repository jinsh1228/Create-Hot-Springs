package net.createhotsprings.client;

import java.util.Optional;
import java.util.function.Function;

import net.createhotsprings.bath.MineralDeposit;
import net.createmod.ponder.api.level.PonderLevel;
import net.createmod.ponder.foundation.element.AnimatedSceneElementBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;

/** The mineral film of a hot river in a Ponder scene, whose blocks do not go through the meshes of a chunk. Loaded only with Create. */
public final class StreamFilmElement extends AnimatedSceneElementBase {
    private final Iterable<BlockPos> water;
    private final Function<BlockPos, Optional<MineralDeposit>> deposits;

    public StreamFilmElement(Iterable<BlockPos> water, Function<BlockPos, Optional<MineralDeposit>> deposits) {
        this.water = water;
        this.deposits = deposits;
    }

    @Override
    protected void renderLayer(PonderLevel world, MultiBufferSource buffer, RenderType type, GuiGraphics graphics, float fade, float pt) {
        // Collected before the water of the scene, which then covers it.
        if (type != RenderType.cutout()) {
            return;
        }
        var film = new StreamFilm(world, graphics.pose().last(), buffer.getBuffer(RenderType.translucent()), BlockPos.ZERO);
        for (var pos : water) {
            film.water(pos, deposits);
        }
    }
}
