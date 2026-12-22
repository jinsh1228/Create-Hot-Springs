package net.createhotsprings.pipe;

import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.client.model.data.ModelProperty;
import org.jetbrains.annotations.Nullable;

/** The pipe inside an {@link EmbeddedPipeBlock}, and the block that fills its frame with the item it was filled with. */
public class EmbeddedPipeBlockEntity extends FluidPipeBlockEntity {
    public static final ModelProperty<BlockState> MATERIAL = new ModelProperty<>();

    @Nullable
    private BlockState material;
    private ItemStack item = ItemStack.EMPTY;

    public EmbeddedPipeBlockEntity(BlockPos pos, BlockState state) {
        super(EmbeddedPipes.ENTITY.get(), pos, state);
    }

    @Nullable
    public BlockState material() {
        return material;
    }

    /** What comes back when the block is taken out. */
    public ItemStack item() {
        return item;
    }

    public void fill(BlockState with, ItemStack from) {
        material = with;
        item = from;
        refill(with.canOcclude() && net.minecraft.world.level.block.Block.isShapeFullBlock(with.getOcclusionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO))
            ? EmbeddedPipeBlock.Fill.SOLID : EmbeddedPipeBlock.Fill.CLEAR);
    }

    /** Takes the block out of the frame and gives back its item. */
    public ItemStack empty() {
        var back = item;
        material = null;
        item = ItemStack.EMPTY;
        refill(EmbeddedPipeBlock.Fill.FRAME);
        return back;
    }

    /** The block stays the same, so the pipe and its flow stay too. */
    private void refill(EmbeddedPipeBlock.Fill fill) {
        if (level != null) {
            level.setBlock(worldPosition, getBlockState().setValue(EmbeddedPipeBlock.FILL, fill), 3);
        }
        light();
        notifyUpdate();
    }

    private void light() {
        if (level == null) {
            return;
        }
        var lights = level.getAuxLightManager(worldPosition);
        if (lights != null) {
            lights.setLightAt(worldPosition, material == null ? 0 : material.getLightEmission(level, worldPosition));
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        light();
    }

    @Override
    public void transform(BlockEntity entity, StructureTransform transform) {
        super.transform(entity, transform);
        if (material != null) {
            material = transform.apply(material);
            notifyUpdate();
        }
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (material != null) {
            tag.put("Material", NbtUtils.writeBlockState(material));
            tag.put("Item", item.saveOptional(registries));
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        var before = material;
        material = tag.contains("Material") ? NbtUtils.readBlockState(blockHolderGetter(), tag.getCompound("Material")) : null;
        item = material == null ? ItemStack.EMPTY : ItemStack.parseOptional(registries, tag.getCompound("Item"));
        if (material != null && material.isAir()) {
            // The mod the block came from is gone.
            material = null;
        }
        if (clientPacket && before != material && level != null) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 16);
            light();
        }
    }

    /** A schematic carries the look, but not what an item may hold. */
    @Override
    public void writeSafe(CompoundTag tag, HolderLookup.Provider registries) {
        super.writeSafe(tag, registries);
        if (material != null) {
            tag.put("Material", NbtUtils.writeBlockState(material));
            tag.put("Item", new ItemStack(item.getItem()).saveOptional(registries));
        }
    }

    @Override
    public ModelData getModelData() {
        return material == null ? ModelData.EMPTY : ModelData.builder().with(MATERIAL, material).build();
    }
}
