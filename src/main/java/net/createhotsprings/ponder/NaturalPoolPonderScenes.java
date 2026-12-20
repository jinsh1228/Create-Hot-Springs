package net.createhotsprings.ponder;

import java.util.Map;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.WaterTemperature;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A natural pool over a hot spring that wells up at the surface, and its spring vent (the natural_pool storyboard). */
public final class NaturalPoolPonderScenes {
    private static final BlockPos VENT = new BlockPos(1, 1, 3);
    private static final BlockPos CENTRE = new BlockPos(3, 1, 3);
    /** A simple sulfur spring at 72 °C, as mountain springs often are. */
    private static final SpringData SULFUR = new SpringData(Level.OVERWORLD, 0, 0, 345.15f, 6.6f, Map.of(Constituent.SODIUM, 80f,
        Constituent.CALCIUM, 30f, Constituent.HYDROGEN_CARBONATE, 150f, Constituent.CHLORIDE, 40f, Constituent.HYDROGEN_SULFIDE, 25f,
        Constituent.HYDROSULFIDE, 5f));

    private NaturalPoolPonderScenes() {
    }

    private static void pour(CreateSceneBuilder scene, int amount, double kelvin) {
        scene.world().modifyBlockEntity(VENT, BathSpoutBlockEntity.class, vent -> {
            vent.refreshShape();
            var stack = new FluidStack(HSFluids.HOT_SPRING_WATER.source().get(), amount);
            stack.set(HSComponents.SPRING.get(), SULFUR);
            vent.pour(WaterTemperature.with(stack, kelvin), IFluidHandler.FluidAction.EXECUTE);
        });
    }

    public static void pool(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("spring_vent", "Natural pools and spring vents");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 1, 5, 1, 5), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(130)
            .text("Now and then a hot spring wells up at the surface into a natural pool, most often in the mountains. The world generator digs it into the ground of the spring's chunk.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        for (int step = 1; step <= 6; step++) {
            pour(scene, 1500, 315.15);
            scene.idle(6);
        }
        scene.overlay().showText(130)
            .text("Its Spring Vent is where the water rises: a trickle of the chunk's spring at the source temperature, half its yield in mountain regions and a twenty-fifth elsewhere.")
            .pointAt(util.vector().blockSurface(VENT, Direction.EAST)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.overlay().showText(150)
            .text("The pool settles where the heat the trickle brings meets the heat its surface gives off: hotter over a hot, strong spring, cooler on a cold mountainside. Goggles on the vent show both.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(150)
            .text("As much runs over the rim as wells up, so the pool is source flowing. It is a bath like any other: bathe in it, pipe water in to cool it, or set a drain in its floor.")
            .pointAt(util.vector().topOf(new BlockPos(5, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(160);
        scene.overlay().showText(100)
            .text("A Spring Vent cannot be crafted, and gives nothing back when broken.")
            .pointAt(util.vector().blockSurface(VENT, Direction.UP)).placeNearTarget();
        scene.idle(110);
        scene.markAsFinished();
    }
}
