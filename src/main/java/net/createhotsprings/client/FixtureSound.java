package net.createhotsprings.client;

import net.createhotsprings.decor.FaucetBlock;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.worldgen.SteamVentBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

final class FixtureSound extends AbstractTickableSoundInstance {
    private final Level level;
    private final BlockPos pos;
    private final boolean faucet;

    static void play(Level level, BlockPos pos, SoundEvent sound, float volume) {
        var mc = Minecraft.getInstance();
        if (mc.level == level && pos.closerToCenterThan(mc.gameRenderer.getMainCamera().getPosition(), 16)) {
            mc.getSoundManager().play(new FixtureSound(level, pos, sound, volume));
        }
    }

    private FixtureSound(Level level, BlockPos pos, SoundEvent sound, float volume) {
        super(sound, SoundSource.BLOCKS, RandomSource.create());
        this.level = level;
        this.pos = pos.immutable();
        this.faucet = sound == HSSounds.TAP_RUN.get();
        this.volume = volume;
        x = pos.getX() + .5;
        y = pos.getY() + (SpringAudio.enabled() ? faucet ? .39 : 1.01 : .5);
        z = pos.getZ() + .5;
    }

    @Override
    public void tick() {
        if (Minecraft.getInstance().level != level || !level.hasChunkAt(pos)) {
            stop();
            return;
        }
        var state = level.getBlockState(pos);
        if (faucet) {
            if (!(state.getBlock() instanceof FaucetBlock) || !state.getValue(FaucetBlock.OPEN)) {
                stop();
            }
        } else if (!(state.getBlock() instanceof SteamVentBlock) || SteamVentBlock.blocked(level, pos.above())) {
            stop();
        }
    }
}
