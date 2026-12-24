package net.createhotsprings.food;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.flow.ChannelEntity;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.createhotsprings.registry.HSRecipes;
import net.createhotsprings.registry.HSSounds;
import net.createhotsprings.river.StreamChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Four places in a steaming basket, each with the time its item has had in the steam. */
public final class FoodSteamerBlockEntity extends BlockEntity {
    public static final int PLACES = 4;
    /** Blocks whose steam or heat cooks above them. One that can be lit has to burn. */
    public static final TagKey<Block> STEAM_SOURCES = TagKey.create(Registries.BLOCK, CreateHotSprings.id("steam_sources"));
    /** Water of a river or a flume this hot steams enough to cook (80 °C). */
    public static final double LEAST_KELVIN = 353.15;
    /** Ticks between two looks at the basket. */
    private static final int INTERVAL = 10;

    /** Hoppers put in raw food only and draw out finished food only. */
    private final ItemStackHandler items = new ItemStackHandler(PLACES) {
        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return level != null && recipe(stack).isPresent();
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return done(slot) ? super.extractItem(slot, amount, simulate) : ItemStack.EMPTY;
        }

        @Override
        protected void onContentsChanged(int slot) {
            time[slot] = 0;
            changed();
        }
    };
    private final int[] time = new int[PLACES];

    public FoodSteamerBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.FOOD_STEAMER.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, HSBlockEntities.FOOD_STEAMER.get(), (steamer, side) -> steamer.items);
    }

    /** Whether steam comes up from the block below: a vent, a fire, or a river or flume of water hot enough. */
    public static boolean steamBelow(Level level, BlockPos pos) {
        var below = pos.below();
        var state = level.getBlockState(below);
        if (state.is(STEAM_SOURCES)) {
            return !state.hasProperty(BlockStateProperties.LIT) || state.getValue(BlockStateProperties.LIT);
        }
        if (state.is(HSBlocks.HOT_STREAM.get())) {
            return StreamChunk.at(level, below).flatMap(water -> water.reach(below)).filter(reach -> reach.kelvin() >= LEAST_KELVIN).isPresent();
        }
        return level.getBlockEntity(below) instanceof ChannelEntity channel && !channel.covered() && channel.amount() + channel.flow() > 0
            && channel.kelvin() >= LEAST_KELVIN;
    }

    Optional<SteamingRecipe> recipe(ItemStack stack) {
        if (stack.isEmpty() || level == null) {
            return Optional.empty();
        }
        return level.getRecipeManager().getRecipeFor(HSRecipes.STEAMING.get(), new SingleRecipeInput(stack), level).map(holder -> holder.value());
    }

    /** What lies in a place cannot be steamed any further. */
    public boolean done(int place) {
        var stack = items.getStackInSlot(place);
        return !stack.isEmpty() && recipe(stack).isEmpty();
    }

    public ItemStack item(int place) {
        return items.getStackInSlot(place);
    }

    /** Puts one of a stack into a free place. */
    public boolean add(ItemStack stack) {
        for (int i = 0; i < PLACES; i++) {
            if (items.getStackInSlot(i).isEmpty()) {
                items.setStackInSlot(i, stack.split(1));
                return true;
            }
        }
        return false;
    }

    /** Fills every place with the same item, for a scene that only shows the basket. */
    public void show(ItemStack stack) {
        for (int i = 0; i < PLACES; i++) {
            items.setStackInSlot(i, stack.copyWithCount(1));
        }
    }

    /** Takes out all that is done, or everything. */
    public List<ItemStack> take(boolean everything) {
        var taken = new ArrayList<ItemStack>();
        for (int i = 0; i < PLACES; i++) {
            if (!items.getStackInSlot(i).isEmpty() && (everything || done(i))) {
                taken.add(items.getStackInSlot(i));
                items.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
        return taken;
    }

    NonNullList<ItemStack> contents() {
        var list = NonNullList.withSize(PLACES, ItemStack.EMPTY);
        for (int i = 0; i < PLACES; i++) {
            list.set(i, items.getStackInSlot(i));
        }
        return list;
    }

    static void tick(Level level, BlockPos pos, BlockState state, FoodSteamerBlockEntity steamer) {
        if ((level.getGameTime() + pos.hashCode()) % INTERVAL != 0) {
            return;
        }
        boolean steam = steamBelow(level, pos);
        if (steam != state.getValue(FoodSteamerBlock.STEAMING)) {
            level.setBlock(pos, state.setValue(FoodSteamerBlock.STEAMING, steam), Block.UPDATE_CLIENTS);
        }
        if (!steam) {
            return;
        }
        boolean done = false;
        for (int i = 0; i < PLACES; i++) {
            var stack = steamer.items.getStackInSlot(i);
            var recipe = steamer.recipe(stack);
            if (recipe.isEmpty()) {
                continue;
            }
            steamer.time[i] += INTERVAL;
            steamer.setChanged();
            if (steamer.time[i] >= recipe.get().getCookingTime()) {
                steamer.items.setStackInSlot(i, recipe.get().assemble(new SingleRecipeInput(stack), level.registryAccess()));
                done = true;
            }
        }
        if (done) {
            level.playSound(null, pos, HSSounds.STEAMER_DONE.get(), SoundSource.BLOCKS, .15f, 1);
        }
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("Items", items.serializeNBT(registries));
        tag.putIntArray("Time", time);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        items.deserializeNBT(registries, tag.getCompound("Items"));
        var saved = tag.getIntArray("Time");
        System.arraycopy(saved, 0, time, 0, Math.min(saved.length, PLACES));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
