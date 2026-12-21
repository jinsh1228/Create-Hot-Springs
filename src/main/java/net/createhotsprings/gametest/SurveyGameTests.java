package net.createhotsprings.gametest;

import java.util.List;
import java.util.Map;
import java.util.Optional;



import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringArchetype;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringRegion;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.spring.SpringSteam;
import net.createhotsprings.spring.SpringSurvey;
import net.createhotsprings.well.WellheadBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The geothermal meter, steam, and the sample and analysis sheet that name a spring. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SurveyGameTests {
    static SpringSource spring(ResourceKey<Level> dimension, ChunkPos chunk, double celsius, boolean artesian) {
        var data = new SpringData(dimension, chunk.x, chunk.z, (float) (celsius + 273.15), 6.8f,
            Map.of(Constituent.CALCIUM, 420f, Constituent.SODIUM, 300f, Constituent.SULFATE, 1500f, Constituent.METASILICIC_ACID, 60f));
        return new SpringSource(data, 4, artesian, SpringRegion.ARID, SpringArchetype.SULFATE);
    }

    @GameTest(template = "empty")
    public static void theMeterReadsTheChunkAndPointsToTheStrongestSpringNearby(GameTestHelper h) {
        var level = h.getLevel();
        var sources = SpringSources.get(level);
        var centre = new ChunkPos(52000, -48000);
        var dimension = level.dimension();
        for (int dx = -SpringSurvey.RANGE; dx <= SpringSurvey.RANGE; dx++) {
            for (int dz = -SpringSurvey.RANGE; dz <= SpringSurvey.RANGE; dz++) {
                sources.place(new ChunkPos(centre.x + dx, centre.z + dz), Optional.empty());
            }
        }
        var nothing = SpringSurvey.read(sources, centre);
        h.assertTrue(nothing.strength() == SpringSurvey.Strength.NONE && nothing.band().isEmpty() && nothing.strongest().isEmpty(),
            "Nothing around: " + nothing);

        // A cold mineral spring reads as one, and is pointed to apart from the geothermal reactions, never as the strongest.
        var cold = new ChunkPos(centre.x - 1, centre.z);
        var farCold = new ChunkPos(centre.x + 2, centre.z + 2);
        sources.place(cold, Optional.of(spring(dimension, cold, 15, false)));
        sources.place(farCold, Optional.of(spring(dimension, farCold, 20, false)));
        var coldAround = SpringSurvey.read(sources, centre);
        h.assertTrue(coldAround.strength() == SpringSurvey.Strength.NONE && coldAround.strongest().isEmpty()
            && coldAround.cold().equals(Optional.of(SpringSurvey.Heading.WEST)), "The nearest cold spring lies west: " + coldAround);
        var overCold = SpringSurvey.read(sources, cold);
        h.assertTrue(overCold.strength() == SpringSurvey.Strength.COLD && overCold.band().equals(Optional.of(SpringSurvey.Band.COLD))
            && overCold.cold().equals(Optional.of(SpringSurvey.Heading.HERE)) && overCold.strongest().isEmpty(),
            "Over the cold spring itself: " + overCold);
        h.assertTrue(coldAround.message().getString().contains(SpringSurvey.Heading.WEST.displayName().getString())
            && !SpringSteam.steams(level, cold), "The message points to it, and it sends up no steam: " + coldAround.message().getString());

        sources.place(centre, Optional.of(spring(dimension, centre, 45, false)));
        var hot = new ChunkPos(centre.x + 2, centre.z - 1);
        sources.place(hot, Optional.of(spring(dimension, hot, 85, false)));
        var survey = SpringSurvey.read(sources, centre);
        h.assertTrue(survey.strength() == SpringSurvey.Strength.WEAK, "A 45 °C spring reacts weakly: " + survey);
        h.assertTrue(survey.band().equals(Optional.of(SpringSurvey.Band.HOT)), "In the 40 to 60 °C band: " + survey);
        h.assertTrue(survey.strongest().equals(Optional.of(SpringSurvey.Heading.NORTH_EAST)), "The 85 °C spring lies north-east: " + survey);
        h.assertTrue(survey.cold().equals(Optional.of(SpringSurvey.Heading.WEST)), "The cold spring is still pointed to: " + survey);
        var there = SpringSurvey.read(sources, hot);
        h.assertTrue(there.strength() == SpringSurvey.Strength.STRONG && there.strongest().equals(Optional.of(SpringSurvey.Heading.HERE)),
            "Over the hot spring itself: " + there);
        h.assertTrue(there.band().equals(Optional.of(SpringSurvey.Band.BOILING)), "80 °C or more: " + there);
        h.assertTrue(!survey.message().getString().isEmpty(), "A message for the action bar");

        h.assertTrue(SpringSteam.steams(level, hot) && !SpringSteam.steams(level, centre), "Steam over 60 °C springs only");
        h.assertTrue(SpringSurvey.Heading.of(0, 1) == SpringSurvey.Heading.SOUTH && SpringSurvey.Heading.of(-1, 0) == SpringSurvey.Heading.WEST
            && SpringSurvey.Heading.of(0, -3) == SpringSurvey.Heading.NORTH && SpringSurvey.Heading.of(2, 0) == SpringSurvey.Heading.EAST
            && SpringSurvey.Heading.of(-1, 1) == SpringSurvey.Heading.SOUTH_WEST, "Compass points");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "wellhead_sample", timeoutTicks = 100)
    public static void aSampleFromTheWellheadIsAnalysedAndTheSheetPostedThere(GameTestHelper h) {
        var level = h.getLevel();
        var wellheadPos = new BlockPos(2, 3, 2);
        var chunk = new ChunkPos(h.absolutePos(wellheadPos));
        var source = spring(level.dimension(), chunk, 52, false);
        SpringSources.get(level).place(chunk, Optional.of(source));
        h.setBlock(new BlockPos(2, 1, 2), Blocks.BEDROCK);
        h.setBlock(new BlockPos(2, 2, 2), Blocks.LIGHTNING_ROD.defaultBlockState());
        h.setBlock(wellheadPos, HSBlocks.WELLHEAD.get());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var hit = new BlockHitResult(Vec3.atCenterOf(h.absolutePos(wellheadPos)), Direction.EAST, h.absolutePos(wellheadPos), false);
        h.runAfterDelay(2, () -> {
            var wellhead = (WellheadBlockEntity) h.getBlockEntity(wellheadPos);
            h.assertTrue(wellhead.column().whole(), "The column is whole: " + wellhead.column());
            h.assertTrue(wellhead.flowingSource().equals(Optional.of(source)), "The well has its spring");
            var centre = Vec3.atCenterOf(h.absolutePos(wellheadPos));
            // Look horizontally from inside the test structure. The view vector uses head yaw.
            player.moveTo(centre.x + 2, centre.y - player.getEyeHeight(), centre.z, 90, 0);
            player.setYHeadRot(90);
            var eye = player.getEyePosition();
            var target = level.clip(new net.minecraft.world.level.ClipContext(eye,
                eye.add(player.getViewVector(1).scale(player.blockInteractionRange())),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.ANY, player));
            h.assertTrue(target.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK
                && target.getBlockPos().equals(h.absolutePos(wellheadPos)), "Player targets the wellhead: " + target.getBlockPos() + " from " + eye);
            var sources = SpringSources.get(level);
            int pumped = sources.pumpedThisTick(chunk);
            var reading = net.createhotsprings.item.SpringWaterReading.find(level, player);
            h.assertTrue(reading.isPresent() && reading.get().spring().equals(source.data()), "Meter reads the well's actual spring");
            BathGameTests.near(h, reading.get().kelvin(), sources.outletKelvin(chunk, source), 0.1, "Well outlet temperature");
            h.assertTrue(sources.pumpedThisTick(chunk) == pumped, "Reading a well does not pump water");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
            h.getBlockState(wellheadPos).useItemOn(player.getMainHandItem(), level, player, InteractionHand.MAIN_HAND, hit);
            var sample = player.getMainHandItem();
            h.assertTrue(sample.is(HSItems.HOT_SPRING_SAMPLE.get()), "The bottle is filled: " + sample);
            h.assertTrue(source.data().equals(sample.get(HSComponents.SPRING.get())), "With the spring");

            var input = CraftingInput.of(2, 1, List.of(sample.copy(), new ItemStack(Items.PAPER)));
            var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
            h.assertTrue(recipe.isPresent(), "Sample and paper make an analysis sheet");
            var sheet = recipe.get().value().assemble(input, level.registryAccess());
            h.assertTrue(sheet.is(HSItems.ANALYSIS_SHEET.get()) && source.data().equals(sheet.get(HSComponents.SPRING.get())), "The sheet: " + sheet);
            var left = recipe.get().value().getRemainingItems(input);
            h.assertTrue(left.stream().anyMatch(stack -> stack.is(Items.GLASS_BOTTLE)), "The bottle comes back: " + left);
            var noPaper = CraftingInput.of(2, 1, List.of(sample.copy(), new ItemStack(Items.STICK)));
            h.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, noPaper, level).isEmpty(), "Paper is needed");

            var otherChunk = new ChunkPos(chunk.x + 7, chunk.z);
            var other = new ItemStack(HSItems.ANALYSIS_SHEET.get());
            other.set(HSComponents.SPRING.get(), spring(level.dimension(), otherChunk, 52, false).data());
            player.setItemInHand(InteractionHand.MAIN_HAND, other);
            h.getBlockState(wellheadPos).useItemOn(other, level, player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(!wellhead.analyzed(), "Another spring's sheet is not posted");
            player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
            h.getBlockState(wellheadPos).useItemOn(sheet, level, player, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(wellhead.analyzed(), "Its own sheet is posted");
            h.assertTrue(player.getMainHandItem().is(HSItems.ANALYSIS_SHEET.get()), "And kept");
            h.succeed();
        });
    }
}
