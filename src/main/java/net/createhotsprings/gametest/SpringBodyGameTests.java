package net.createhotsprings.gametest;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathShape;
import net.createhotsprings.bath.SpringBody;
import net.createhotsprings.bath.SpringDrag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What hot spring water does to the things in it, as the water of the game does. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpringBodyGameTests {
    /** A river running east in the middle of a block of stone, two blocks over the floor of the test. */
    private static BlockPos river(GameTestHelper h) {
        for (var pos : BlockPos.betweenClosed(0, 1, 0, 6, 3, 4)) {
            h.setBlock(pos.immutable(), Blocks.STONE);
        }
        var at = new BlockPos(0, 3, 2);
        HotRiverGameTests.lay(h, at, 7, 41);
        return at;
    }

    @GameTest(template = "empty", batch = "spring_body")
    public static void bodiesGetWetInAHotRiver(GameTestHelper h) {
        var river = river(h);
        var wolf = h.spawnWithNoFreeWill(EntityType.WOLF, river.east(3));
        var dry = h.spawnWithNoFreeWill(EntityType.WOLF, river.offset(3, 1, 2));
        h.startSequence()
            .thenIdle(5)
            .thenExecute(() -> {
                h.assertTrue(SpringBody.wet(wolf) && wolf.isInWaterRainOrBubble(), "A dog in the river is wet");
                h.assertTrue(!wolf.isInWater(), "But not in the water of the game, which would move it a second time");
                h.assertTrue(!SpringBody.wet(dry) && !dry.isInWaterRainOrBubble(), "One on the bank is not");
            })
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "spring_body")
    public static void aHotRiverSlowsWhatIsThrownIntoIt(GameTestHelper h) {
        var river = river(h);
        var at = h.absoluteVec(river.east(1).getCenter());
        var ball = new Snowball(h.getLevel(), at.x, at.y - .1, at.z);
        ball.setDeltaMovement(.2, 0, 0);
        h.getLevel().addFreshEntity(ball);
        h.startSequence()
            .thenIdle(4)
            .thenExecute(() -> h.assertTrue(ball.getDeltaMovement().x < .14, "Slowed like in water: " + ball.getDeltaMovement()))
            .thenSucceed();
    }

    @GameTest(template = "empty", batch = "spring_body")
    public static void concreteSetsAndAcidWaterDoesNotFeedFields(GameTestHelper h) {
        var river = river(h);
        var beside = h.absolutePos(river.offset(4, 0, 1));
        var powder = Blocks.WHITE_CONCRETE_POWDER.defaultBlockState();
        h.assertTrue(powder.updateShape(Direction.NORTH, h.getLevel().getBlockState(beside.north()), h.getLevel(), beside, beside.north())
            .is(Blocks.WHITE_CONCRETE), "Concrete powder sets beside the river");
        var types = net.createhotsprings.registry.HSFluids.all();
        var farmland = Blocks.FARMLAND.defaultBlockState();
        var pos = h.absolutePos(river);
        h.assertTrue(farmland.canBeHydrated(h.getLevel(), pos, types.get(0).flowing().get().defaultFluidState(), pos), "Farmland drinks hot spring water");
        h.assertTrue(!farmland.canBeHydrated(h.getLevel(), pos, types.get(1).flowing().get().defaultFluidState(), pos), "But no acid water");
        h.succeed();
    }

    /** The water of a bath is none of the game's fluids, so the bath itself carries what lies in it. */
    @GameTest(template = "empty", batch = "spring_body", timeoutTicks = 200)
    public static void itemsComeUpInABathAndFireGoesOut(GameTestHelper h) {
        for (var pos : BlockPos.betweenClosed(2, 1, 1, 4, 2, 3)) {
            h.setBlock(pos.immutable(), pos.getX() == 3 && pos.getZ() == 2 ? (Block) Blocks.AIR : Blocks.STONE);
        }
        var bottom = h.absolutePos(new BlockPos(3, 1, 2));
        var shape = new BathShape(BathShape.Problem.WHOLE, bottom.above().west(), List.of(bottom), 2, List.of());
        int amount = shape.capacity();
        double surface = shape.surface(amount);
        var item = new ItemEntity(h.getLevel(), bottom.getX() + .5, bottom.getY() + .05, bottom.getZ() + .5, new ItemStack(Items.STICK), 0, 0, 0);
        h.getLevel().addFreshEntity(item);
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 1, 2));
        pig.igniteForSeconds(20);
        SpringDrag.apply(h.getLevel(), shape, amount);
        h.assertTrue(!pig.isOnFire() && SpringBody.wet(pig), "The water puts it out");
        pig.discard();
        h.onEachTick(() -> SpringDrag.apply(h.getLevel(), shape, amount));
        h.startSequence()
            .thenIdle(80)
            .thenExecute(() -> {
                h.assertTrue(Math.abs(surface - item.getY() - .2) < .12, "It lies in the surface: " + (surface - item.getY()));
                h.assertTrue(Math.abs(item.getDeltaMovement().y - item.getGravity()) < .02, "And stays there: " + item.getDeltaMovement());
            })
            .thenSucceed();
    }

    /** Coming down a fall or standing in the river, a boat is carried as by the water of the game. */
    @GameTest(template = "empty", batch = "spring_body", timeoutTicks = 200)
    public static void boatsAndFloatsStayOnAHotRiver(GameTestHelper h) {
        for (var pos : BlockPos.betweenClosed(0, 1, 0, 6, 3, 4)) {
            h.setBlock(pos.immutable(), Blocks.STONE);
        }
        for (int z = 1; z < 4; z++) {
            for (int y = 2; y < 4; y++) {
                HotRiverGameTests.lay(h, new BlockPos(0, y, z), 7, 41);
            }
        }
        // Nothing carries it away from here.
        for (int z = 1; z < 4; z++) {
            h.setBlock(new BlockPos(6, 3, z), Blocks.STONE);
        }
        var boat = h.spawn(EntityType.BOAT, new BlockPos(2, 4, 2));
        h.startSequence()
            .thenIdle(60)
            .thenExecute(() -> h.assertTrue(boat.getY() > h.absolutePos(new BlockPos(0, 3, 0)).getY() + .3, "The boat floats: " + h.relativeVec(boat.position())))
            .thenSucceed();
    }
}
