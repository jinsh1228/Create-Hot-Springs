package net.createhotsprings.ponder;

import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.fluids.FluidStack;

/** Building a well: pipes from bedrock, the wellhead on top, a pump or a hand pump at its side; over-pumping and the analysis. */
public final class WellheadPonderScenes {
    private static final BlockPos WELLHEAD = new BlockPos(2, 4, 2);
    private static final BlockPos PUMP = new BlockPos(1, 4, 2);
    private static final BlockPos TANK = new BlockPos(0, 4, 2);

    private WellheadPonderScenes() {
    }

    public static void well(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("wellhead", "Drawing water from a hot spring");
        scene.configureBasePlate(0, 0, 5);
        scene.showBasePlate();
        scene.idle(10);
        scene.overlay().showText(80)
            .text("A well is dug where a spring rises under the chunk. Find one with the Geothermal Meter.")
            .independent(20).attachKeyFrame();
        scene.idle(90);

        for (int y = 1; y <= 3; y++) {
            scene.world().showSection(util.select().position(2, y, 2), Direction.DOWN);
            scene.idle(6);
        }
        scene.overlay().showText(110)
            .text("Stack Create pipes straight up from the block above bedrock. Copper, glass and encased pipes count; branches, pumps and valves do not.")
            .pointAt(util.vector().centerOf(2, 2, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().showSection(util.select().position(WELLHEAD), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showText(90)
            .text("Put the Wellhead on top of the column. Water never flows through the column, so no pumps are needed down the well.")
            .pointAt(util.vector().topOf(WELLHEAD)).placeNearTarget().attachKeyFrame();
        scene.idle(100);

        scene.world().showSection(util.select().fromTo(0, 4, 1, 1, 4, 2), Direction.EAST);
        scene.idle(10);
        scene.world().setKineticSpeed(util.select().fromTo(1, 4, 1, 1, 4, 2), 64);
        scene.world().modifyBlockEntity(TANK, FluidTankBlockEntity.class, tank -> tank.getTankInventory()
            .fill(new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), 6000), net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE));
        scene.overlay().showText(100)
            .text("Water comes out of the Wellhead's sides. With Create, a Mechanical Pump draws it automatically, up to twice the spring's proper yield.")
            .pointAt(util.vector().centerOf(PUMP)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(110)
            .text("Drawing more than the sustainable rate lowers the water level, and with it the temperature and the most it gives. Within it, the spring recovers over a day.")
            .pointAt(util.vector().topOf(WELLHEAD)).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().setKineticSpeed(util.select().fromTo(1, 4, 1, 1, 4, 2), 0);
        var handle = WELLHEAD.above();
        scene.world().setBlock(handle, net.createhotsprings.registry.HSBlocks.WELL_HANDLE.get().defaultBlockState()
            .setValue(net.createhotsprings.well.WellHandleBlock.FACING, Direction.SOUTH), false);
        scene.world().showSection(util.select().position(handle), Direction.DOWN);
        scene.idle(10);
        scene.overlay().showControls(util.vector().centerOf(handle), Pointing.DOWN, 60).rightClick();
        for (int stroke = 0; stroke < 3; stroke++) {
            scene.idle(12);
            scene.world().modifyBlockEntity(handle, net.createhotsprings.well.WellHandleBlockEntity.class,
                lever -> lever.stroke(lever.getLevel().getGameTime()));
        }
        scene.overlay().showText(100)
            .text("Without Create, stand a Well Handle on top of the Wellhead and work it with a bare hand: each stroke pushes 100 mB into a flume (its front facing away) or a tank beside the Wellhead.")
            .pointAt(util.vector().centerOf(handle)).placeNearTarget().attachKeyFrame();
        scene.idle(110);
        scene.world().hideSection(util.select().position(handle), Direction.UP);
        scene.idle(10);

        scene.overlay().showControls(util.vector().blockSurface(WELLHEAD, Direction.UP), Pointing.DOWN, 50).rightClick()
            .withItem(new ItemStack(Items.GLASS_BOTTLE));
        scene.idle(60);
        scene.overlay().showControls(util.vector().blockSurface(WELLHEAD, Direction.UP), Pointing.DOWN, 50).rightClick()
            .withItem(new ItemStack(HSItems.ANALYSIS_SHEET.get()));
        scene.overlay().showText(120)
            .text("Fill a Glass Bottle at the Wellhead and craft the sample with paper into an analysis sheet. Post the sheet on the Wellhead and goggles show the spring type. The bottle itself can be drunk for the spring's effects.")
            .pointAt(util.vector().topOf(WELLHEAD)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }
}
