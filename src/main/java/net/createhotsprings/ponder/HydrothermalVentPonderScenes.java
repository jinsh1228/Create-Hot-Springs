package net.createhotsprings.ponder;

import net.createhotsprings.client.StreamFilmElement;
import net.createhotsprings.flow.ChannelEffects;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.worldgen.HydrothermalVentBlock;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

public final class HydrothermalVentPonderScenes {
    private static final BlockPos VENT = new BlockPos(2, 3, 3);

    private HydrothermalVentPonderScenes() {
    }

    public static void vent(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("hydrothermal_vent", "Hydrothermal vents");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 4, 6), Direction.DOWN);
        scene.idle(20);

        var outlet = util.vector().topOf(VENT);
        var bubbles = scene.effects().simpleParticleEmitter(ParticleTypes.BUBBLE_COLUMN_UP, new Vec3(0, 0.06, 0));
        scene.effects().emitParticles(outlet, bubbles, 2, 110);
        scene.overlay().showText(110)
            .text("Hydrothermal vents rise from rocky underwater chimneys and are active only under water.")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        scene.world().setBlock(VENT, HSBlocks.HYDROTHERMAL_VENT.get().defaultBlockState()
            .setValue(HydrothermalVentBlock.HEAT, 6), false);
        scene.effects().emitParticles(outlet, bubbles, 4, 120);
        scene.overlay().showText(120)
            .text("Vent temperatures range from 100 to 350 °C, in six levels of 50 °C.")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(130);

        scene.effects().emitParticles(outlet, bubbles, 4, 110);
        scene.overlay().showOutline(PonderPalette.RED, "hot_water", util.select().position(VENT.above()), 110);
        scene.overlay().showText(110)
            .colored(PonderPalette.RED)
            .text("The extremely hot water near an active vent is dangerous. Keep your distance!")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(120);

        var farther = new BlockPos(5, 3, 3);
        scene.effects().emitParticles(outlet, bubbles, 4, 130);
        scene.overlay().showOutline(PonderPalette.RED, "near_vent", util.select().position(VENT.above()), 130);
        scene.overlay().showOutline(PonderPalette.BLUE, "farther_water", util.select().position(farther), 130);
        scene.overlay().showText(130)
            .text("The surrounding water cools with distance from the vent.")
            .pointAt(util.vector().centerOf(farther)).placeNearTarget().attachKeyFrame();
        scene.idle(140);
        scene.markAsFinished();
    }

    public static void valley(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("hell_valley", "Hell Valley");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(0.62f);
        scene.setSceneOffsetY(-2);
        scene.showBasePlate();
        scene.idle(5);
        scene.world().showSection(util.select().fromTo(0, 1, 0, 8, 4, 5).substract(util.select().fromTo(4, 1, 0, 4, 7, 5)), Direction.DOWN);
        scene.idle(10);
        var gas = scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .12, 0));
        for (var vent : new BlockPos[] { new BlockPos(0, 3, 5), new BlockPos(2, 3, 5), new BlockPos(7, 3, 5) }) {
            scene.effects().emitParticles(util.vector().topOf(vent), gas, .5f, 560);
        }
        scene.overlay().showText(120)
            .text("Hell Valleys lie only where mountains rise around a valley, and never side by side. Gas has turned the ground to Fumarole Ash, Altered Clay, Silicified Rock and Rusty Rock.")
            .pointAt(util.vector().topOf(new BlockPos(2, 1, 1))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.world().showSection(util.select().fromTo(0, 1, 6, 8, 7, 8), Direction.DOWN);
        scene.idle(15);
        scene.world().showSection(util.select().fromTo(4, 1, 0, 4, 7, 5), Direction.DOWN);
        scene.idle(10);
        scene.addInstruction(ponder -> ponder.addElement(StreamFilmElement.falls(new BoundingBox(3, 0, 4, 5, 7, 6))));
        var spray = scene.effects().simpleParticleEmitter(ChannelEffects.SPRAY.get(), new Vec3(0, 0.12, -0.05));
        scene.effects().emitParticles(new Vec3(4.5, 1.95, 4.9), spray, 3, 400);
        scene.overlay().showText(120)
            .text("At least one hot spring lake lies above every valley, higher than its edge. Its water falls over the edge and runs along the floor as a hot river.")
            .pointAt(util.vector().blockSurface(new BlockPos(4, 5, 5), Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.overlay().showText(120)
            .text("The ponds are natural baths, but their water is close to boiling. Fumaroles hiss without pause, and geysers erupt from time to time.")
            .pointAt(util.vector().topOf(new BlockPos(6, 1, 2))).placeNearTarget().attachKeyFrame();
        scene.idle(130);
        scene.markAsFinished();
    }

    public static void geyser(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("geyser", "Geysers in Hell Valley");
        scene.configureBasePlate(0, 0, 7);
        scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 2, 6), Direction.DOWN);
        scene.idle(10);
        var outlet = util.vector().topOf(new BlockPos(2, 1, 3));
        var spray = scene.effects().simpleParticleEmitter(ChannelEffects.SPRAY.get(), new Vec3(0, .15, 0));
        scene.effects().emitParticles(outlet, spray, 3, 90);
        scene.overlay().showText(90)
            .text("In Hell Valley, bubbling and a low rumble warn of a coming eruption.")
            .pointAt(outlet).placeNearTarget().attachKeyFrame();
        scene.idle(100);
        var steam = scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .45, 0));
        scene.effects().emitParticles(outlet, steam, 3, 100);
        scene.overlay().showText(100)
            .text("Keep two blocks away from the scalding jet. It can throw you into the air.")
            .independent(20).attachKeyFrame();
        scene.idle(110);
        scene.overlay().showText(115)
            .text("Place a flume next to the vent facing away from it to collect hot water during eruptions.")
            .pointAt(util.vector().topOf(new BlockPos(3, 1, 3))).placeNearTarget().attachKeyFrame();
        scene.idle(125);
    }
}
