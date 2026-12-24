package net.createhotsprings.gametest;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.NozzleBlock;
import net.createhotsprings.flow.NozzleEntity;
import net.createhotsprings.registry.HSAttachments;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.registry.HSMobEffects;
import net.createhotsprings.sauna.SeatEntity;
import net.createhotsprings.spa.ElectricBath;
import net.createhotsprings.spa.ElectrodeBlock;
import net.createhotsprings.spa.JetNozzleBlock;
import net.createhotsprings.spa.SpaState;
import net.createhotsprings.spa.StoneBathBlock;
import net.createhotsprings.spa.StoneBathEntity;
import net.createhotsprings.spa.YumomiBoardItem;
import net.createhotsprings.spa.YumomiRackBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The yumomi board, the sitting bath, the electric bath, the jet bath and the stone bath. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class BathAttractionGameTests {
    private static final BlockPos WEST_PLATE = new BlockPos(1, 2, 1);
    private static final BlockPos EAST_PLATE = new BlockPos(5, 2, 1);
    private static final BlockPos JET = new BlockPos(5, 2, 3);

    private static void face(GameTestHelper h, BlockPos pos, Block block, Direction facing) {
        h.setBlock(pos, block.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
    }

    private static void fill(GameTestHelper h, int amount, double celsius) {
        BathGameTests.spout(h).pour(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), amount, celsius + 273.15), FluidAction.EXECUTE);
    }

    private static void click(GameTestHelper h, BlockPos pos, Player player) {
        var at = h.absolutePos(pos);
        h.getBlockState(pos).useWithoutItem(h.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static ItemStack first(List<ItemStack> stacks, net.minecraft.world.level.ItemLike item) {
        return stacks.stream().filter(stack -> stack.is(item.asItem())).findFirst().orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void strokesOfTheBoardCoolHotWaterALittleWithoutThinningIt(GameTestHelper h) {
        BathGameTests.buildBath(h);
        h.runAfterDelay(5, () -> {
            var bath = BathGameTests.spout(h);
            fill(h, 9000, 50);
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            var inside = h.absolutePos(new BlockPos(3, 2, 2));
            player.setPos(inside.getX() + .5, inside.getY() + 1.2, inside.getZ() + .5);
            player.setXRot(90);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.YUMOMI_BOARD.get()));
            double before = bath.water().kelvin();
            var spring = bath.water().analysis();
            var board = HSItems.YUMOMI_BOARD.get();
            h.assertTrue(board.use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "The board reaches the water of a bath");
            BathGameTests.near(h, before - bath.water().kelvin(), YumomiBoardItem.STROKE_KELVIN, 1e-6, "One stroke in a full bath of nine cells");
            h.assertTrue(bath.water().amount() == 9000 && bath.water().analysis().equals(spring), "The water is neither thinned nor lost");
            h.assertTrue(player.getCooldowns().isOnCooldown(board), "Strokes take time");
            for (int i = 0; i < 200; i++) {
                bath.stir(YumomiBoardItem.STROKE_KELVIN, YumomiBoardItem.STROKE_MILLIBUCKETS, YumomiBoardItem.ENOUGH_KELVIN);
            }
            BathGameTests.near(h, bath.water().kelvin(), YumomiBoardItem.ENOUGH_KELVIN, 1e-6, "Stirring stops cooling at 42 °C");
            h.assertTrue(bath.stir(1, 9000, YumomiBoardItem.ENOUGH_KELVIN) == 0, "and does nothing to water that is cool enough");
            BathGameTests.assertBalanced(h, bath);
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void theStandHoldsThreeBoardsAndGivesThemBack(GameTestHelper h) {
        var pos = new BlockPos(3, 1, 2);
        h.setBlock(pos, HSBlocks.YUMOMI_RACK.get());
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        var at = h.absolutePos(pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
        for (int i = 0; i < 4; i++) {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(HSItems.YUMOMI_BOARD.get()));
            h.getBlockState(pos).useItemOn(player.getMainHandItem(), h.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        }
        h.assertTrue(h.getBlockState(pos).getValue(YumomiRackBlock.BOARDS) == 3 && player.getMainHandItem().getCount() == 1, "Three fit, the fourth stays in the hand");
        var drops = Block.getDrops(h.getBlockState(pos), h.getLevel(), at, null);
        h.assertTrue(drops.stream().filter(stack -> stack.is(HSItems.YUMOMI_BOARD.get())).mapToInt(ItemStack::getCount).sum() == 3
            && first(drops, HSBlocks.YUMOMI_RACK.get()).getCount() == 1, "Broken, it drops itself and its boards: " + drops);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        click(h, pos, player);
        h.assertTrue(h.getBlockState(pos).getValue(YumomiRackBlock.BOARDS) == 2 && player.getInventory().countItem(HSItems.YUMOMI_BOARD.get()) == 1,
            "A bare hand takes one");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "attractions", timeoutTicks = 200)
    public static void platesFaceEachOtherAndTheCurrentComesOnAfterThreeSeconds(GameTestHelper h) {
        BathGameTests.buildBath(h);
        face(h, WEST_PLATE, HSBlocks.BATH_ELECTRODE.get(), Direction.EAST);
        face(h, EAST_PLATE, HSBlocks.BATH_ELECTRODE.get(), Direction.WEST);
        h.runAfterDelay(25, () -> {
            fill(h, 9000, 40);
            var bath = BathGameTests.spout(h);
            h.assertTrue(bath.shape().whole() && bath.shape().capacity() == 9000, "Plates are part of the wall");
            h.assertTrue(bath.fittings().fields().size() == 1, "One pair: " + bath.fittings());
            var player = h.makeMockPlayer(GameType.SURVIVAL);
            click(h, WEST_PLATE, player);
            h.runAfterDelay(10, () -> {
                click(h, EAST_PLATE, player);
                for (var plate : new BlockPos[] {WEST_PLATE, EAST_PLATE}) {
                    h.assertTrue(h.getBlockState(plate).getValue(ElectrodeBlock.STRENGTH) == 2, "Either plate sets both");
                }
            });
            double surface = bath.shape().surface(bath.water().amount());
            var field = bath.fittings().fields().getFirst();
            h.assertTrue(ElectricBath.volts(h.getLevel(), field, surface) == 0, "No current at first");
            h.runAfterDelay(ElectrodeBlock.START_TICKS + 5, () ->
                h.assertTrue(ElectricBath.volts(h.getLevel(), field, surface) == 0, "A new setting restarts the delay"));
            h.runAfterDelay(ElectrodeBlock.START_TICKS + 12, () -> {
                h.assertTrue(ElectricBath.volts(h.getLevel(), field, surface) == 5, "Five volts at the second setting");
                h.assertTrue(ElectricBath.volts(h.getLevel(), field, surface - .8) == 0, "none when the plates stand out of the water");
                player.setShiftKeyDown(true);
                click(h, EAST_PLATE, player);
                h.assertTrue(h.getBlockState(WEST_PLATE).getValue(ElectrodeBlock.STRENGTH) == 0
                    && ElectricBath.volts(h.getLevel(), field, surface) == 0, "Sneaking switches off");
                h.succeed();
            });
        });
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void aStrongCurrentHurtsAndAModerateOneLoosens(GameTestHelper h) {
        h.assertTrue(ElectricBath.feel(5, 0, true) < ElectricBath.SHOCK, "Medium never hurts");
        h.assertTrue(ElectricBath.feel(7, 0, false) >= ElectricBath.SHOCK && ElectricBath.feel(7, 1.5, false) < ElectricBath.SHOCK, "Strong hurts only close to a plate");
        h.assertTrue(ElectricBath.feel(10, 2, false) >= ElectricBath.SHOCK, "Full strength hurts everywhere");
        BathGameTests.buildBath(h);
        face(h, WEST_PLATE, HSBlocks.BATH_ELECTRODE.get(), Direction.EAST);
        face(h, EAST_PLATE, HSBlocks.BATH_ELECTRODE.get(), Direction.WEST);
        h.runAfterDelay(25, () -> {
            fill(h, 9000, 40);
            var bath = BathGameTests.spout(h);
            var pig = h.spawnWithNoFreeWill(EntityType.COW, new Vec3(3.5, 2, 1.5));
            for (int strength : new int[] {2, 4}) {
                for (var plate : new BlockPos[] {WEST_PLATE, EAST_PLATE}) {
                    h.setBlock(plate, h.getBlockState(plate).setValue(ElectrodeBlock.STRENGTH, strength).setValue(ElectrodeBlock.LIVE, true));
                }
                float before = pig.getHealth();
                for (long now = 0; now <= 20; now += 10) {
                    ElectricBath.run(h.getLevel(), bath, 10, now);
                }
                h.assertTrue(strength == 4 == pig.getHealth() < before, "Strength " + strength + ": " + before + " to " + pig.getHealth());
            }
            h.assertTrue(pig.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "A shock stuns");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void aMassageAddsUpToFiveMinutes(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        SpaState.knead(player, 0, 10);
        h.assertTrue(player.hasEffect(HSMobEffects.LIGHTNESS) && player.getEffect(HSMobEffects.LIGHTNESS).getDuration() < 200, "A moment leaves little");
        for (int i = 0; i < 300; i++) {
            SpaState.knead(player, 0, 10);
        }
        h.assertTrue(player.getEffect(HSMobEffects.LIGHTNESS).getDuration() == SpaState.MASSAGE_TICKS, "At most five minutes");
        SpaState.knead(player, 1, 10);
        h.assertTrue(player.getEffect(HSMobEffects.LIGHTNESS).getAmplifier() == 1, "A stronger one takes over");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void jetsPushAwayFromTheWallAndSwitch(GameTestHelper h) {
        BathGameTests.buildBath(h);
        face(h, JET, HSBlocks.JET_NOZZLE.get(), Direction.WEST);
        h.runAfterDelay(25, () -> {
            var bath = BathGameTests.spout(h);
            var level = h.getLevel();
            h.assertTrue(bath.shape().whole() && bath.fittings().jets().size() == 1, "The nozzle is part of the wall: " + bath.fittings());
            var jet = bath.fittings().jets().getFirst();
            h.assertTrue(!JetNozzleBlock.blows(level, jet, bath.shape().bottomY()), "Dry nozzles are still");
            fill(h, 9000, 40);
            double surface = bath.shape().surface(bath.water().amount());
            h.assertTrue(JetNozzleBlock.blows(level, jet, surface), "Under water they blow");
            var before = bath.water().save();
            var near = h.spawnWithNoFreeWill(EntityType.COW, new Vec3(4.4, 2, 3.5));
            near.setDeltaMovement(Vec3.ZERO);
            JetNozzleBlock.push(level, bath);
            h.assertTrue(near.getDeltaMovement().x < 0 && Math.abs(near.getDeltaMovement().z) < 1e-9, "The stream pushes out from the wall: " + near.getDeltaMovement());
            h.assertTrue(JetNozzleBlock.foam(jet, h.absolutePos(JET).getX() - .8, h.absolutePos(JET).getZ() + .5) > .5f
                && JetNozzleBlock.foam(jet, h.absolutePos(JET).getX() - .8, h.absolutePos(JET).getZ() - 1.5) == 0, "Foam only in the stream");
            h.assertTrue(before.equals(bath.water().save()), "The bath's water only goes round");
            click(h, JET, h.makeMockPlayer(GameType.SURVIVAL));
            h.assertTrue(!JetNozzleBlock.blows(level, jet, surface), "Switched off");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "attractions", timeoutTicks = 300)
    public static void aFlumeFeedsARowOfSeatsAndNoWaterIsLost(GameTestHelper h) {
        var behind = new BlockPos(3, 2, 3);
        h.setBlock(behind, HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.NORTH));
        for (int x = 3; x <= 4; x++) {
            face(h, new BlockPos(x, 2, 2), HSBlocks.SITTING_BATHS.get(x == 3 ? "sitting_bath" : "hinoki_sitting_bath").get(), Direction.NORTH);
        }
        for (int x = 3; x <= 4; x++) {
            h.setBlock(new BlockPos(x, 1, 1), HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.NORTH));
            h.setBlock(new BlockPos(x, 1, 0), Blocks.STONE);
            h.setBlock(new BlockPos(x, 2, 0), Blocks.STONE);
        }
        var first = (NozzleEntity) h.getBlockEntity(new BlockPos(3, 2, 2));
        var second = (NozzleEntity) h.getBlockEntity(new BlockPos(4, 2, 2));
        h.assertTrue(h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(new BlockPos(3, 2, 2)), Direction.SOUTH) != null
            && h.getLevel().getCapability(Capabilities.FluidHandler.BLOCK, h.absolutePos(new BlockPos(3, 2, 2)), Direction.NORTH) == null, "Fed from behind only");
        int[] seen = new int[2];
        h.runAfterDelay(5, () -> ((ChannelEntity) h.getBlockEntity(behind)).fill(BathGameTests.water(600, 314), 0, false));
        for (int tick = 10; tick < 250; tick += 5) {
            h.runAfterDelay(tick, () -> {
                seen[0] = Math.max(seen[0], first.flow());
                seen[1] = Math.max(seen[1], second.flow());
            });
        }
        h.runAfterDelay(260, () -> {
            h.assertTrue(seen[0] > 0 && seen[1] > 0, "Both seats run from one flume: " + seen[0] + ", " + seen[1] + "; " + first.amount() + ", " + second.amount() + " mB, flume " + h.getBlockEntity(behind).getBlockState());
            int left = ((ChannelEntity) h.getBlockEntity(behind)).amount() + first.amount() + second.amount();
            int below = 0;
            for (int x = 3; x <= 4; x++) {
                below += ((ChannelEntity) h.getBlockEntity(new BlockPos(x, 1, 1))).amount();
            }
            h.assertTrue(left + below == 600, "Every millibucket arrives: " + left + " above and " + below + " below");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "attractions", timeoutTicks = 100)
    public static void sittingInTheRunningWaterIsAGentleBath(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 2);
        face(h, pos, HSBlocks.SITTING_BATHS.get("sitting_bath").get(), Direction.NORTH);
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        click(h, pos, player);
        h.assertTrue(player.getVehicle() instanceof SeatEntity seat && seat.shouldRiderSit(), "The seat takes a sitter");
        ((NozzleEntity) h.getBlockEntity(pos)).fill(BathGameTests.hotSpringWater(BathGameTests.chloride(h, 60), 400, 314.15), false);
        h.runAfterDelay(30, () -> {
            h.assertTrue(player.getData(HSAttachments.BATHING).soakTicks() > 0, "Water running down the back counts as a bath: " + ((NozzleEntity) h.getBlockEntity(pos)).amount() + " mB, flow " + ((NozzleEntity) h.getBlockEntity(pos)).flow() + " " + player.getVehicle());
            h.assertTrue(!player.hasEffect(HSMobEffects.OVERHEATED) && !player.hasEffect(HSMobEffects.WET), "but as a gentle one");
            h.succeed();
        });
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void heatUnderTheFloorWarmsTheStoneAndItCoolsWithoutIt(GameTestHelper h) {
        var foot = new BlockPos(3, 3, 2);
        for (int x = 2; x <= 5; x++) {
            h.setBlock(new BlockPos(x, 2, 2), Blocks.STONE);
        }
        h.setBlock(new BlockPos(4, 1, 2), HSBlocks.FLUME.get().defaultBlockState().setValue(ChannelBlock.FACING, Direction.EAST));
        ((ChannelEntity) h.getBlockEntity(new BlockPos(4, 1, 2))).fill(BathGameTests.water(100, 273.15 + 46), 0, false);
        var bed = HSBlocks.STONE_BATH.get().defaultBlockState().setValue(StoneBathBlock.FACING, Direction.EAST);
        h.setBlock(foot, bed);
        h.getBlockState(foot).getBlock().setPlacedBy(h.getLevel(), h.absolutePos(foot), h.getBlockState(foot), h.makeMockPlayer(GameType.SURVIVAL), ItemStack.EMPTY);
        h.assertTrue(h.getBlockState(foot.east()).getValue(StoneBathBlock.PART) == BedPart.HEAD, "Two blocks long");
        var stone = (StoneBathEntity) h.getBlockEntity(foot);
        for (int i = 0; i < 70; i++) {
            stone.step(h.getLevel());
        }
        BathGameTests.near(h, stone.celsius(), 46, .3, "Water in a flume under the floor warms the stone to its own heat");
        h.assertTrue(h.getBlockState(foot).getValue(StoneBathBlock.WARM) && h.getBlockState(foot.east()).getValue(StoneBathBlock.WARM), "Both halves are warm");
        h.setBlock(new BlockPos(3, 1, 2), Blocks.MAGMA_BLOCK);
        for (int i = 0; i < 70; i++) {
            stone.step(h.getLevel());
        }
        h.assertTrue(stone.celsius() == StoneBathEntity.MAX_CELSIUS, "Never above 50 °C: " + stone.celsius());
        h.setBlock(new BlockPos(3, 1, 2), Blocks.STONE);
        h.setBlock(new BlockPos(4, 1, 2), Blocks.STONE);
        for (int i = 0; i < 200; i++) {
            stone.step(h.getLevel());
        }
        h.assertTrue(stone.celsius() == StoneBathEntity.AMBIENT && !h.getBlockState(foot).getValue(StoneBathBlock.WARM), "It goes cold again");
        var drops = new java.util.ArrayList<ItemStack>();
        for (var half : new BlockPos[] {foot, foot.east()}) {
            drops.addAll(Block.getDrops(h.getBlockState(half), h.getLevel(), h.absolutePos(half), null));
        }
        h.assertTrue(drops.size() == 1 && drops.getFirst().getCount() == 1, "One bed drops once: " + drops);
        h.setBlock(foot, Blocks.AIR);
        h.assertTrue(h.getBlockState(foot.east()).isAir(), "Both halves go together");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void lyingOnWarmStoneSweatsAndADrinkHelps(GameTestHelper h) {
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        long now = 100000;
        for (int t = 0; t < StoneBathEntity.ENOUGH - 20; t += 20) {
            StoneBathEntity.lie(player, true, 20, now += 20);
        }
        h.assertTrue(player.hasEffect(HSMobEffects.WARMTH) && !player.hasEffect(HSMobEffects.LIGHTNESS), "Warm at once, not yet light");
        StoneBathEntity.lie(player, true, 20, now += 20);
        h.assertTrue(player.hasEffect(HSMobEffects.LIGHTNESS), "Light after a good sweat");
        var slow = h.makeMockPlayer(GameType.SURVIVAL);
        long then = 100000;
        for (int t = 0; t < StoneBathEntity.ENOUGH; t += 20) {
            StoneBathEntity.lie(slow, false, 20, then += 20);
        }
        BathGameTests.near(h, slow.getData(HSAttachments.SPA).sweat, StoneBathEntity.ENOUGH / 2.0, 1, "An open room makes half the sweat");

        var state = player.getData(HSAttachments.SPA);
        double before = state.sweat;
        StoneBathEntity.onDrink(new net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish(player, new ItemStack(Items.POTION), 0, ItemStack.EMPTY));
        h.assertTrue(state.sweat == Math.max(0, before - StoneBathEntity.DRINK), "A drink makes up for it");
        for (int t = 0; t <= StoneBathEntity.TOO_MUCH; t += 20) {
            StoneBathEntity.lie(player, true, 20, now += 20);
        }
        h.assertTrue(player.hasEffect(HSMobEffects.OVERHEATED), "Too long without a drink overheats");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "attractions")
    public static void theBedTakesOneWhoLiesDown(GameTestHelper h) {
        var foot = new BlockPos(3, 1, 2);
        h.setBlock(foot, HSBlocks.STONE_BATH.get().defaultBlockState().setValue(StoneBathBlock.FACING, Direction.EAST));
        h.setBlock(foot.east(), HSBlocks.STONE_BATH.get().defaultBlockState().setValue(StoneBathBlock.FACING, Direction.EAST).setValue(StoneBathBlock.PART, BedPart.HEAD));
        var player = h.makeMockPlayer(GameType.SURVIVAL);
        click(h, foot.east(), player);
        h.assertTrue(player.getVehicle() instanceof SeatEntity seat && seat.lying() && !seat.shouldRiderSit(), "The guest lies on the bed");
        h.assertTrue(player.getForcedPose() == Pose.SLEEPING, "and lies flat");
        var other = h.makeMockPlayer(GameType.SURVIVAL);
        click(h, foot, other);
        h.assertTrue(!other.isPassenger(), "One at a time");
        player.stopRiding();
        h.assertTrue(player.getForcedPose() == null, "Getting up stands up again");
        h.succeed();
    }
}
