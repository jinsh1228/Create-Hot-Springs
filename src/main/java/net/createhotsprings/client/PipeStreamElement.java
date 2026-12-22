package net.createhotsprings.client;

import net.createhotsprings.flow.PipeStream;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.ponder.api.level.PonderLevel;
import net.createmod.ponder.foundation.element.AnimatedSceneElementBase;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Water falling from the open end of a pipe in a Ponder scene, which has no server to pour it. Loaded only with Create. */
public final class PipeStreamElement extends AnimatedSceneElementBase {
    private final PipeStream stream;

    public PipeStreamElement(PipeStream stream) {
        this.stream = stream;
    }

    @Override
    protected void renderLayer(PonderLevel level, MultiBufferSource buffer, RenderType type, GuiGraphics graphics, float fade, float pt) {
        if (type != RenderType.translucent()) {
            return;
        }
        var pose = graphics.pose();
        var pos = stream.pipe();
        pose.pushPose();
        pose.translate(pos.getX(), pos.getY(), pos.getZ());
        PipeStreams.draw(stream, level, stream, pose, buffer, BathSpoutRenderer.translucent(buffer), LightTexture.FULL_BRIGHT, (AnimationTickHolder.getTicks() + pt) / 20f);
        pose.popPose();
    }
}
