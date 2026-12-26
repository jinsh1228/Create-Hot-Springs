package net.createhotsprings.item;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlock;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.block.YuokeBlock;
import net.createhotsprings.flow.ChannelBlock;
import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.flow.ColdSpring;
import net.createhotsprings.flow.Landing;
import net.createhotsprings.registry.HSComponents;
import net.createhotsprings.registry.HSFluids;
import net.createhotsprings.registry.HSItems;
import net.createhotsprings.river.HotStreamBlock;
import net.createhotsprings.river.HotStreams;
import net.createhotsprings.river.RiverPool;
import net.createhotsprings.river.StreamChunk;
import net.createhotsprings.river.StreamSpill;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringSource;
import net.createhotsprings.spring.WaterTemperature;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;

/**
 * A bucket of hot spring water, with the analysis, the temperature and the treatment of the water it was filled with. It is poured into a bath
 * or a flume, or on the ground, where the chunk keeps what the water is ({@link StreamSpill}).
 */
public class HotSpringBucketItem extends Item {
    public static final int VOLUME = 1000;
    private static final String KEY = CreateHotSprings.MOD_ID + ".hot_spring_bucket.";

    public HotSpringBucketItem(Properties properties) {
        super(properties);
    }

    /** A bucket of {@code water}, or nothing when it is no spring's water. */
    public static ItemStack of(FluidStack water) {
        var spring = water.get(HSComponents.SPRING.get());
        if (spring == null || !HSFluids.spring(water.getFluid())) {
            return ItemStack.EMPTY;
        }
        var bucket = new ItemStack(HSItems.HOT_SPRING_WATER_BUCKET.get());
        bucket.set(HSComponents.SPRING.get(), spring);
        bucket.set(HSComponents.TEMPERATURE_K.get(), WaterTemperature.kelvin(water));
        bucket.set(HSComponents.TREATMENT.get(), water.get(HSComponents.TREATMENT.get()));
        return bucket;
    }

    /** The water in a bucket of it, or of plain water; empty for any other item. */
    public static FluidStack contents(ItemStack bucket) {
        if (bucket.is(Items.WATER_BUCKET)) {
            return new FluidStack(Fluids.WATER, VOLUME);
        }
        var spring = bucket.get(HSComponents.SPRING.get());
        if (!(bucket.getItem() instanceof HotSpringBucketItem) || spring == null) {
            return FluidStack.EMPTY;
        }
        var water = water(spring, bucket.getOrDefault(HSComponents.TEMPERATURE_K.get(), (double) spring.sourceKelvin()));
        water.set(HSComponents.TREATMENT.get(), bucket.get(HSComponents.TREATMENT.get()));
        return water;
    }

    private static FluidStack water(SpringData spring, double kelvin) {
        var fluid = spring.ph() < SpringSource.ACIDIC_PH ? HSFluids.ACIDIC_HOT_SPRING_WATER : HSFluids.HOT_SPRING_WATER;
        var water = new FluidStack(fluid.source().get(), VOLUME);
        water.set(HSComponents.SPRING.get(), spring);
        return WaterTemperature.with(water, kelvin);
    }

    /** Leaves an empty bucket in the hand of a player who has poured, on the server. */
    public static void emptied(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (!player.hasInfiniteMaterials()) {
            player.setItemInHand(hand, new ItemStack(Items.BUCKET));
        }
        level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 1, 1);
    }

    private static void fill(Level level, BlockPos pos, Player player, InteractionHand hand, FluidStack water) {
        var filled = water.is(Fluids.WATER) ? new ItemStack(Items.WATER_BUCKET) : of(water);
        if (player instanceof ServerPlayer server) {
            CriteriaTriggers.FILLED_BUCKET.trigger(server, filled);
        }
        player.setItemInHand(hand, ItemUtils.createFilledResult(player.getItemInHand(hand), player, filled));
        level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1, 1);
    }

    /** Whether a bucket held to the bath's water is filled from the bath. A river pool that holds only the river's water yet is left to the game. */
    public static boolean fills(BathSpoutBlockEntity bath) {
        return bath.shape().whole() && !bath.water().isEmpty()
            && (!bath.riverbed() || bath.water().amount() >= VOLUME && bath.water().mainSpring().isPresent());
    }

    /** Fills the empty bucket in {@code hand} from a bath, on the server. What is taken is written in the bath's ledger as drained. */
    public static void fillFrom(Level level, BathSpoutBlockEntity bath, Player player, InteractionHand hand) {
        if (bath.drain(VOLUME, FluidAction.SIMULATE).getAmount() < VOLUME) {
            player.displayClientMessage(Component.translatable(KEY + "short"), true);
            return;
        }
        fill(level, player.blockPosition(), player, hand, bath.drain(VOLUME, FluidAction.EXECUTE));
    }

    /** Fills the empty bucket in {@code hand} at the cold spring at {@code pos}. */
    public static void fillFromColdSpring(Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (level instanceof ServerLevel server) {
            var spring = ColdSpring.source(server, pos);
            fill(level, pos, player, hand, water(spring, spring.sourceKelvin()));
        }
    }

    /** Fills the empty bucket in {@code hand} from a flume, on the server. */
    public static void fillFromFlume(Level level, BlockPos pos, ChannelEntity flume, Player player, InteractionHand hand) {
        if (!level.mayInteract(player, pos)) {
            return;
        }
        var water = flume.covered() ? FluidStack.EMPTY : flume.scoop(VOLUME);
        if (water.isEmpty()) {
            player.displayClientMessage(Component.translatable(KEY + (flume.covered() ? "covered" : flume.owes() ? "wait" : "short")), true);
            return;
        }
        fill(level, pos, player, hand, water);
    }

    /** What the player looks at, water included. */
    private static BlockHitResult look(Level level, Player player) {
        return look(level, player, ClipContext.Fluid.ANY);
    }

    private static BlockHitResult look(Level level, Player player, ClipContext.Fluid fluids) {
        var start = player.getEyePosition();
        var end = start.add(player.calculateViewVector(player.getXRot(), player.getYRot()).scale(player.blockInteractionRange()));
        return level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, fluids, player));
    }

    /** The bath whose water the player looks at. Bath water is no block, and that of a river pool is ordinary water. */
    private static Optional<BathSpoutBlockEntity> bath(Level level, Player player, BlockHitResult hit) {
        var bath = BathSpoutBlockEntity.pointed(level, player.getEyePosition(), hit.getLocation());
        if (bath.isEmpty() && hit.getType() == HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) {
            bath = RiverPool.at(level, hit.getBlockPos());
        }
        return bath.filter(found -> level.mayInteract(player, found.getBlockPos()));
    }

    /**
     * An empty bucket dipped into a bath, a river pool, a hot river or a falling cold spring. Sneaking takes the ordinary water of a river pool
     * away, as without the mod. Water that has run out of a river is too shallow, like any that is not a source; what a bucket poured is taken up.
     */
    public static void onUseItem(PlayerInteractEvent.RightClickItem event) {
        if (!event.getItemStack().is(Items.BUCKET)) {
            return;
        }
        var player = event.getEntity();
        var level = event.getLevel();
        var hand = event.getHand();
        var hit = look(level, player);
        var bath = bath(level, player, hit);
        if (bath.isPresent()) {
            var found = bath.get();
            if (!fills(found) || found.riverbed() && player.isShiftKeyDown()) {
                return;
            }
            if (!level.isClientSide) {
                fillFrom(level, found, player, hand);
            }
            took(event);
            return;
        }
        var falling = ColdSpring.pointed(level, player.getEyePosition(), hit.getLocation());
        if (falling.isPresent()) {
            if (level.mayInteract(player, falling.get())) {
                fillFromColdSpring(level, falling.get(), player, hand);
                took(event);
            }
            return;
        }
        var pos = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.mayInteract(player, pos)) {
            return;
        }
        var state = level.getBlockState(pos);
        if (HotStreamBlock.poured(state)) {
            if (level instanceof ServerLevel server) {
                StreamSpill.take(server, pos).ifPresent(poured -> {
                    var water = water(poured.water(), poured.kelvin());
                    water.set(HSComponents.TREATMENT.get(), poured.treatment().orElse(null));
                    fill(level, pos, player, hand, water);
                });
            }
            took(event);
            return;
        }
        if (!HotStreamBlock.river(state)) {
            return;
        }
        HotStreams.reach(level, pos).ifPresent(reach -> {
            if (!level.isClientSide) {
                fill(level, pos, player, hand, water(reach.water(), reach.kelvin()));
            }
            took(event);
        });
    }

    private static void took(PlayerInteractEvent.RightClickItem event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    /** Sneaking pours into a spout or a flume all the same, rather than throwing the water away beside it. */
    @Override
    public boolean doesSneakBypassUse(ItemStack stack, LevelReader level, BlockPos pos, Player player) {
        var block = level.getBlockState(pos).getBlock();
        return block instanceof BathSpoutBlock || block instanceof ChannelBlock;
    }

    /** Pours into the bath looked at, or else on the ground. Sneaking throws the water away there. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        var water = contents(stack);
        if (water.isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        var hit = look(level, player);
        var bath = bath(level, player, hit);
        if (bath.isPresent()) {
            if (!level.isClientSide && bath.get().pour(water, FluidAction.EXECUTE) == VOLUME) {
                emptied(level, player.blockPosition(), player, hand);
            }
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
        }
        if (!player.isShiftKeyDown()) {
            return place(level, player, hand, stack, water);
        }
        if (level instanceof ServerLevel server) {
            var at = hit.getLocation();
            server.sendParticles(ParticleTypes.SPLASH, at.x, at.y + .1, at.z, 40, .3, .05, .3, 0);
            if (YuokeItem.of(WaterTemperature.kelvin(water)) == YuokeBlock.Water.HOT) {
                server.sendParticles(ChannelEffects.STEAM.get(), at.x, at.y + .1, at.z, 8, .3, .05, .3, .01);
            }
            emptied(level, BlockPos.containing(at), player, hand);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    /** Puts the water down where a water bucket would. A place inside a bath gets it as bath water. */
    private static InteractionResultHolder<ItemStack> place(Level level, Player player, InteractionHand hand, ItemStack stack, FluidStack water) {
        var hit = look(level, player, ClipContext.Fluid.NONE);
        if (hit.getType() != HitResult.Type.BLOCK) {
            return InteractionResultHolder.pass(stack);
        }
        var clicked = hit.getBlockPos();
        // Grass and snow give way, and the water does not come to stand over them.
        var pos = level.getBlockState(clicked).canBeReplaced() ? clicked : clicked.relative(hit.getDirection());
        if (!level.mayInteract(player, clicked) || !level.mayInteract(player, pos) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel server) {
            var bath = Landing.existing(server, pos);
            if (bath != null) {
                if (bath.pour(water, FluidAction.EXECUTE) == VOLUME) {
                    emptied(level, pos, player, hand);
                }
                return InteractionResultHolder.consume(player.getItemInHand(hand));
            }
        }
        if (!StreamSpill.takes(level, pos)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(KEY + "where"), true);
            }
            return InteractionResultHolder.fail(stack);
        }
        if (level instanceof ServerLevel server) {
            if (level.dimensionType().ultraWarm()) {
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .5f, 2.6f);
                server.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5, 8, .3, .3, .3, 0);
            } else {
                StreamSpill.pour(server, pos, new StreamChunk.Reach(WaterTemperature.kelvin(water), 0, water.get(HSComponents.SPRING.get()),
                    Optional.ofNullable(water.get(HSComponents.TREATMENT.get()))));
                level.gameEvent(player, GameEvent.FLUID_PLACE, pos);
            }
            emptied(level, pos, player, hand);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var spring = stack.get(HSComponents.SPRING.get());
        if (spring != null) {
            tooltip.add(SpringClassification.of(spring).fullName().copy().withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable(KEY + "temperature", String.format(Locale.ROOT, "%.1f",
                WaterTemperature.kelvin(contents(stack)) - 273.15)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(Component.translatable(KEY + "hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerItem(Capabilities.FluidHandler.ITEM, (stack, context) -> new Contents(stack), HSItems.HOT_SPRING_WATER_BUCKET.get());
    }

    /** Lets a tank empty the bucket, all at once. */
    private static final class Contents implements IFluidHandlerItem {
        private ItemStack container;

        private Contents(ItemStack container) {
            this.container = container;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidStack getFluidInTank(int tank) {
            return contents(container);
        }

        @Override
        public int getTankCapacity(int tank) {
            return VOLUME;
        }

        @Override
        public boolean isFluidValid(int tank, FluidStack stack) {
            return false;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            return FluidStack.isSameFluidSameComponents(resource, contents(container)) ? drain(resource.getAmount(), action) : FluidStack.EMPTY;
        }

        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            var water = maxDrain < VOLUME || container.getCount() != 1 ? FluidStack.EMPTY : contents(container);
            if (!water.isEmpty() && action.execute()) {
                container = new ItemStack(Items.BUCKET);
            }
            return water;
        }
    }
}
