package net.createhotsprings.mixin.create;

import com.simibubi.create.content.fluids.OpenEndedPipe;
import net.createhotsprings.flow.PipeStream;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives every open end of a pipe the {@link PipeStream} that hot spring water leaves by. */
@Mixin(value = OpenEndedPipe.class, remap = false)
public abstract class OpenEndedPipeMixin implements PipeStream.Holder {
    @Unique
    private static final String HOT_SPRINGS$KEY = "japanese_hot_springs:stream";
    @Unique
    private PipeStream hotSprings$stream;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void hotSprings$create(BlockFace face, CallbackInfo info) {
        hotSprings$stream = new PipeStream(face.getPos(), face.getFace());
    }

    @Override
    public PipeStream hotSprings$stream() {
        return hotSprings$stream;
    }

    @Inject(method = "manageSource", at = @At("TAIL"))
    private void hotSprings$pour(Level level, BlockEntity pipe, CallbackInfo info) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        boolean told = hotSprings$stream.tick(server);
        if (told || hotSprings$stream.flow() > 0) {
            server.blockEntityChanged(pipe.getBlockPos());
        }
        if (told) {
            server.sendBlockUpdated(pipe.getBlockPos(), pipe.getBlockState(), pipe.getBlockState(), 2);
        }
    }

    @Inject(method = "serializeNBT", at = @At("RETURN"))
    private void hotSprings$save(HolderLookup.Provider registries, CallbackInfoReturnable<CompoundTag> info) {
        info.getReturnValue().put(HOT_SPRINGS$KEY, hotSprings$stream.save(registries));
    }

    @Inject(method = "fromNBT", at = @At("RETURN"))
    private static void hotSprings$load(CompoundTag tag, HolderLookup.Provider registries, BlockPos pos, CallbackInfoReturnable<OpenEndedPipe> info) {
        if (tag.contains(HOT_SPRINGS$KEY)) {
            ((PipeStream.Holder) info.getReturnValue()).hotSprings$stream().load(tag.getCompound(HOT_SPRINGS$KEY), registries);
        }
    }
}
