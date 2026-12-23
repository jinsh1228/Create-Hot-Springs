package net.createhotsprings.ponder;

import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

/** A cave spring and what grows round it (the cave_spring storyboard). */
public final class CaveSpringPonderScenes {
    private static final BlockPos VENT = new BlockPos(6, 1, 5);
    private static final BlockPos CENTRE = new BlockPos(3, 1, 5);
    private static final BlockPos SINTER = new BlockPos(4, 5, 6);
    private static final BlockPos STEAM = new BlockPos(6, 1, 1);

    private CaveSpringPonderScenes() {
    }

    public static void cave(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = new CreateSceneBuilder(builder);
        scene.title("cave_spring", "Hot springs in caves");
        scene.configureBasePlate(0, 0, 9);
        scene.scaleSceneView(.8f);
        scene.showBasePlate();
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 3, 6, 2, 7), Direction.DOWN);
        scene.idle(10);
        scene.world().showSection(util.select().fromTo(1, 1, 8, 6, 5, 8), Direction.NORTH);
        scene.idle(10);
        for (int step = 1; step <= 6; step++) {
            NaturalPoolPonderScenes.pour(scene, VENT, 2000, 345.15);
            scene.idle(5);
        }
        scene.overlay().showText(130)
            .text("Hot springs also well up in caves: pools of a few blocks, and lakes in the great caverns. Find them in newly generated chunks.")
            .pointAt(util.vector().topOf(CENTRE)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        scene.world().showSection(util.select().fromTo(1, 3, 6, 6, 5, 7), Direction.DOWN);
        scene.idle(15);
        var drip = scene.effects().simpleParticleEmitter(ParticleTypes.DRIPPING_DRIPSTONE_WATER, Vec3.ZERO);
        scene.effects().emitParticles(new Vec3(SINTER.getX() + .5, 3.3, SINTER.getZ() + .5), drip, .15f, 270);
        scene.effects().emitParticles(new Vec3(2.5, 4.3, 6.5), drip, .1f, 270);
        scene.overlay().showOutline(PonderPalette.BLUE, "sinter", util.select().position(SINTER), 120);
        scene.overlay().showText(130)
            .text("Dripping Sinter lets hot spring water seep through the roof. Drops fall from its underside, or from the tip of a stalactite hanging below it.")
            .pointAt(util.vector().blockSurface(SINTER, Direction.NORTH)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        var vapour = scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .02, 0));
        scene.effects().emitParticles(new Vec3(3.5, 2.6, 5.5), vapour, .5f, 120);
        scene.overlay().showText(120)
            .text("A cave closes the vapour in. The haze thins toward an opening to the sky, so sea caves keep less of it.")
            .pointAt(new Vec3(3.5, 3, 5.5)).placeNearTarget().attachKeyFrame();
        scene.idle(130);

        scene.world().showSection(util.select().fromTo(5, 1, 0, 7, 2, 2), Direction.DOWN);
        scene.idle(15);
        scene.overlay().showText(130)
            .text("Sulfur Crystals give off a faint light. Mine a full one with a pickaxe for 2 to 4 yunohana; Silk Touch takes the crystal itself.")
            .pointAt(util.vector().centerOf(6, 2, 2)).placeNearTarget().attachKeyFrame();
        scene.idle(140);

        var hiss = scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .08, 0));
        var burst = scene.effects().simpleParticleEmitter(ParticleTypes.CLOUD, new Vec3(0, .5, 0));
        scene.effects().emitParticles(util.vector().topOf(STEAM), hiss, .5f, 40);
        scene.idle(40);
        scene.effects().emitParticles(util.vector().topOf(STEAM), burst, 3, 80);
        scene.overlay().showText(140)
            .colored(PonderPalette.RED)
            .text("A Steam Vent hisses for 2 seconds, then blows scalding steam 6 blocks high for 4 seconds. Step away, or cover it with a solid block.")
            .pointAt(util.vector().topOf(STEAM)).placeNearTarget().attachKeyFrame();
        scene.idle(150);

        scene.overlay().showText(150)
            .text("Where the sea stands shallow in a cave, the ground itself is hot. Dig it down to the water and wall it in with stones, as by a river: the Ponder of Hot Spring Gravel shows how.")
            .independent(20).attachKeyFrame();
        scene.idle(160);
        scene.markAsFinished();
    }
}
