package net.createhotsprings.flow;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The sheet, foam, droplets and sound share a landing. Heights are relative to the outlet block. */
public record FlumeFall(float lip, float bottom, float grade, float strength) {
    public static float depth(ChannelEntity part) {
        if (part.spillRate() > 0) {
            return .56f;
        }
        if (part.gate()) {
            return Math.min(.39f, .11f + part.settingIndex() * .125f);
        }
        float running = .34f - .018f * part.grade() + Math.min(.10f, part.flow() * .002f);
        return Math.max(running, .55f * part.amount() / ChannelEntity.CAPACITY);
    }

    public static FlumeFall of(ChannelEntity channel, int index, Direction side, float lip) {
        var pos = channel.getBlockPos();
        float surface = channel.surface(index);
        if (Float.isNaN(surface)) {
            var impact = pos.relative(side).below(channel.fall(index));
            var receiver = channel.getLevel().getBlockEntity(impact);
            if (receiver instanceof ChannelEntity trough) {
                surface = impact.getY() + depth(trough) + (trough.inletOffset() + trough.outletOffset()) / 2;
            } else if (receiver instanceof BathSpoutBlockEntity bath && bath.shape().whole()) {
                surface = (float) bath.shape().surface(bath.water().amount());
            } else {
                surface = impact.getY() + .22f;
            }
        }
        float bottom = surface - pos.getY() - .03f;
        float grade = channel.inletOffset() - channel.outletOffset();
        return new FlumeFall(lip, bottom, grade, strength(channel.fallFlow(index), lip - bottom, grade));
    }

    /** Air in the running water before the lip. The grade here is the drop per horizontal block. */
    public static float aeration(float flow, float grade) {
        return Math.min(.9f, flow / (flow + 12) * (.3f + 1.04f * grade));
    }

    public static float strength(float flow, float drop, float grade) {
        float full = Mth.clamp((flow - 2) / 18, 0, 1);
        float head = Mth.clamp((drop - 1) / 8 + .45f * grade, 0, 1);
        return Mth.clamp(.84f * full + head * (.24f + .2f * full), 0, 1);
    }

    public float height() {
        return Math.max(.05f, lip - bottom);
    }

    public float reach() {
        return Math.min(.42f + .192f * strength, height() / (grade + .1f));
    }

    public float half() {
        return strength <= .5f ? Mth.lerp(strength * 2, .135f, .222f) : Mth.lerp(strength * 2 - 1, .222f, .275f);
    }

    public float force() {
        return .105f + .13f * strength;
    }

    public Vec3 strike(BlockPos pos, Direction side) {
        float away = .5f + reach();
        return new Vec3(pos.getX() + .5 + side.getStepX() * away, pos.getY() + bottom + .03, pos.getZ() + .5 + side.getStepZ() * away);
    }
}
