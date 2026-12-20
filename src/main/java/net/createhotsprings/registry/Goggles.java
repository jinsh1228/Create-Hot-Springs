package net.createhotsprings.registry;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;

import net.createhotsprings.bath.BathDrainBlockEntity;
import net.createhotsprings.bath.BathFilterBlockEntity;
import net.createhotsprings.bath.NoticeBoardBlockEntity;
import net.createhotsprings.yubatake.YubatakeBlockEntity;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Loaded only when Create is installed. */
final class Goggles {
    static net.createhotsprings.flow.ChannelEntity channel(BlockPos pos, BlockState state) {
        return new Channel(pos, state);
    }

    private static final class Channel extends net.createhotsprings.flow.ChannelEntity implements IHaveGoggleInformation {
        Channel(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    private Goggles() { }

    static WellheadBlockEntity makeWellhead(BlockPos pos, BlockState state) {
        return new Wellhead(pos, state);
    }

    private static final class Wellhead extends WellheadBlockEntity implements IHaveGoggleInformation {
        Wellhead(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    static BathSpoutBlockEntity makeBathSpout(BlockPos pos, BlockState state) {
        return new BathSpout(pos, state);
    }

    private static final class BathSpout extends BathSpoutBlockEntity implements IHaveGoggleInformation {
        BathSpout(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    static BathDrainBlockEntity makeBathDrain(BlockPos pos, BlockState state) {
        return new BathDrain(pos, state);
    }

    private static final class BathDrain extends BathDrainBlockEntity implements IHaveGoggleInformation {
        BathDrain(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    static BathFilterBlockEntity makeBathFilter(BlockPos pos, BlockState state) {
        return new BathFilter(pos, state);
    }

    private static final class BathFilter extends BathFilterBlockEntity implements IHaveGoggleInformation {
        BathFilter(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    static NoticeBoardBlockEntity makeNoticeBoard(BlockPos pos, BlockState state) {
        return new NoticeBoard(pos, state);
    }

    private static final class NoticeBoard extends NoticeBoardBlockEntity implements IHaveGoggleInformation {
        NoticeBoard(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    static YubatakeBlockEntity makeYubatake(BlockPos pos, BlockState state) {
        return new Yubatake(pos, state);
    }

    private static final class Yubatake extends YubatakeBlockEntity implements IHaveGoggleInformation {
        Yubatake(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }
}
