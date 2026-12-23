package net.createhotsprings.sauna;

import java.util.ArrayList;
import java.util.List;

import net.createhotsprings.flow.ChannelEffects;
import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * What a sauna stove remembers: the fuel left, the heat stored in its stones, and the temperature and humidity of the air. The fire heats the stones and
 * the stones heat the room, so a room stays warm for a while after the fire is out, and water thrown on the stones cools them.
 *
 * <p>All stoves of a room share its air. One of them leads: it traces the room every {@link #SURVEY_STEPS} steps, warms the air with the stones of all and
 * tells the others. A step is {@link Sauna#INTERVAL} ticks. A stove that is out and cold does nothing at all.
 */
public class SaunaStoveBlockEntity extends BlockEntity implements IItemHandler {
    /** The most fuel a stove holds, in ticks of burning: ten minutes. */
    public static final int MAX_FUEL = 12000;
    /** Hoppers and other machines only add fuel while less than this is left. */
    public static final int AUTO_FUEL = 1600;
    public static final int SURVEY_STEPS = 5;
    public static final double AMBIENT = 20;
    /** The hottest the air of a sauna gets, and what stoves warm an open room by. */
    public static final double MAX_CELSIUS = 100;
    public static final double OPEN_WARMTH = 18;
    /** Kelvin by which one stove with hot stones warms a room, times the heat its walls let out ({@link SaunaRoom#loss}). */
    public static final double HEATING = 6600;
    /** How much more heat a room with a ventilation fan lets out. */
    public static final double VENTED_LOSS = 1.5;
    /** °C per step by which the air warms and cools at most. */
    public static final double WARMING = 0.9;
    public static final double COOLING = 0.3;

    /** The heat of the stones over a fire, the share of the way there they cover in a step, and the same for cooling. */
    public static final double MAX_STONES = 350;
    public static final double STONE_WARMING = 1 / 60d;
    public static final double STONE_COOLING = 1 / 240d;
    /** Stones of this heat warm the air as well as they can. */
    public static final double FULL_STONES = 260;
    /** Below this, water on the stones makes no steam; it makes all it can from {@link #HOT_STONES} on, where the stones glow. */
    public static final double STEAM_STONES = 100;
    public static final double HOT_STONES = 230;

    /** Humidity (0 to 1) one ladle of water makes on hot stones in a small room, and how much it cools them. */
    public static final double LADLE_HUMIDITY = 0.15;
    public static final double LADLE_COOLING = 14;
    /** Up to this many cells of air the steam is at its thickest. */
    public static final double SMALL_ROOM = 60;
    public static final int BOTTLE_LADLES = 2;
    public static final int BUCKET_LADLES = 6;
    /** Humidity lost in a step, and the faster loss with a fan, in an open room or in one too cool to be a sauna. */
    public static final double DRYING = 0.006;
    public static final double VENTED_DRYING = 0.03;

    /** Warmer or cooler air by height above the floor: {@link #FLOOR_AIR} on it, and more with every block up to two. */
    public static final double FLOOR_AIR = -4;
    public static final double AIR_PER_BLOCK = 6;
    /** Humidity a towel needs to have anything to fan, the steps the hot wind lasts, and what it adds to the heat taken in. */
    public static final double FAN_HUMIDITY = 0.2;
    public static final int FAN_STEPS = 30;
    public static final double FAN_HEAT = 1.25;

    private int fuel;
    private double stones = AMBIENT;
    private double celsius = AMBIENT;
    private double humidity;
    private int age;
    private int untilSurvey;
    /** Steps for which another stove answers for the air; it says so again with every survey. */
    private int led;
    private SaunaStoveBlockEntity lead = this;
    private List<SaunaStoveBlockEntity> followers = List.of();
    private int fanned;
    private SaunaRoom room = SaunaRoom.NONE;

    public SaunaStoveBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.SAUNA_STOVE.get(), pos, state);
    }

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, HSBlockEntities.SAUNA_STOVE.get(), (stove, side) -> stove);
    }

    public int fuel() {
        return fuel;
    }

    /** The heat of the stones in °C. */
    public double stones() {
        return stones;
    }

    /** The temperature of the air of the room. */
    public double celsius() {
        return celsius;
    }

    public double humidity() {
        return humidity;
    }

    public SaunaRoom room() {
        return room;
    }

    public boolean fanned() {
        return air().fanned > 0;
    }

    /** The stove that keeps the air this one stands in. */
    private SaunaStoveBlockEntity air() {
        return led > 0 && !lead.isRemoved() ? lead : this;
    }

    /** Puts {@code ticks} of burning in the firebox; false when it is full. */
    public boolean addFuel(int ticks) {
        if (fuel >= MAX_FUEL) {
            return false;
        }
        fuel = Math.min(MAX_FUEL, fuel + ticks);
        setChanged();
        show();
        return true;
    }

    /** How long {@code stack} burns in the stove. Fuel that leaves something behind, like a bucket, is not taken. */
    public static int burnTime(ItemStack stack) {
        return stack.isEmpty() || stack.hasCraftingRemainingItem() ? 0 : stack.getBurnTime(RecipeType.SMELTING);
    }

    /** {@code ladles} of water on the stones: steam, but only while they are hot. The hotter they are and the smaller the room, the thicker it is. */
    public boolean loyly(int ladles, ServerLevel level) {
        if (stones < STEAM_STONES) {
            return false;
        }
        var air = air();
        double share = Mth.clamp((stones - STEAM_STONES) / (HOT_STONES - STEAM_STONES), .25, 1);
        double thickness = air.room.leaky() ? .4 : Mth.clamp(SMALL_ROOM / air.room.cells().size(), .4, 1);
        air.humidity = Math.min(1, air.humidity + ladles * LADLE_HUMIDITY * share * thickness);
        humidity = air.humidity;
        stones = Math.max(AMBIENT, stones - ladles * LADLE_COOLING);
        air.setChanged();
        setChanged();
        show();
        double x = worldPosition.getX() + .5, y = worldPosition.getY() + 1, z = worldPosition.getZ() + .5;
        level.sendParticles(ChannelEffects.STEAM.get(), x, y, z, 10 + 5 * Math.min(4, ladles), .22, .08, .22, .05);
        level.sendParticles(ChannelEffects.PLUME.get(), x, y + .4, z, Math.min(3, ladles), .2, .1, .2, .02);
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .35f + .1f * Math.min(4, ladles), 1.3f - .08f * Math.min(4, ladles));
        return true;
    }

    /** A towel swung through the steam carries it to everybody in the room; false when there is too little of it. */
    public boolean fan() {
        var air = air();
        if (air.humidity < FAN_HUMIDITY) {
            return false;
        }
        air.fanned = FAN_STEPS;
        return true;
    }

    public Component status(ServerLevel level) {
        if (led == 0) {
            survey(level);
        }
        String key = "japanese_hot_springs.sauna.";
        return Component.translatable(key + "stove", Math.round(stones), Math.round(celsius), Math.round(humidity * 100),
            Component.translatable(key + (fuel > 0 ? "burning" : "out")), fuel / 20,
            room.leaky() ? Component.translatable(key + "open") : Component.translatable(key + "reaches", Math.round(target(room, Math.max(1, room.stoves().size())))));
    }

    /** The temperature the air of {@code room} settles at with the warmth of {@code stoves} stoves (1 for one with hot stones, less for cooler ones). */
    public static double target(SaunaRoom room, double stoves) {
        if (stoves <= 0) {
            return AMBIENT;
        }
        if (room.leaky() || room.cells().isEmpty()) {
            return AMBIENT + OPEN_WARMTH * Math.min(1, stoves);
        }
        return Math.min(MAX_CELSIUS, AMBIENT + HEATING * stoves / Math.max(1, room.loss() * (room.vented() ? VENTED_LOSS : 1)));
    }

    private double warmth() {
        return Mth.clamp((stones - AMBIENT) / (FULL_STONES - AMBIENT), 0, 1);
    }

    public void serverTick(ServerLevel level) {
        if (age++ % Sauna.INTERVAL == 0) {
            step(level);
        }
    }

    /** {@link Sauna#INTERVAL} ticks of burning and of warming the stones, and, for the stove that leads, the air and the bathers. */
    private void step(ServerLevel level) {
        if (fuel == 0 && stones <= AMBIENT && celsius <= AMBIENT && humidity <= 0) {
            untilSurvey = 0;
            led = Math.max(0, led - 1);
            if (led == 0) {
                room = SaunaRoom.NONE;
                followers = List.of();
            }
            show();
            return;
        }
        if (fuel > 0) {
            fuel = Math.max(0, fuel - Sauna.INTERVAL);
            stones += (MAX_STONES - stones) * STONE_WARMING;
        } else {
            // The last degree goes at once, so that a stove comes to rest.
            stones = stones < AMBIENT + 1 ? AMBIENT : stones - (stones - AMBIENT) * STONE_COOLING;
        }
        setChanged();
        show();
        if (led > 0) {
            led--;
            return;
        }
        if (untilSurvey-- <= 0) {
            survey(level);
            if (led > 0) {
                return;
            }
        }
        double warmth = warmth();
        for (var follower : followers) {
            warmth += follower.isRemoved() ? 0 : follower.warmth();
        }
        double target = target(room, warmth);
        celsius = celsius < target ? Math.min(target, celsius + WARMING) : Math.max(target, celsius - COOLING);
        humidity = Math.max(0, humidity - (room.vented() || room.leaky() || celsius < Sauna.MIN_CELSIUS ? VENTED_DRYING : DRYING));
        fanned = Math.max(0, fanned - 1);
        for (var follower : followers) {
            follower.celsius = celsius;
            follower.humidity = humidity;
        }
        thermometers(level);
        heat(level);
    }

    /** Traces the room and settles who leads: a stove of the room that already does, or else the one with the lowest position. */
    private void survey(ServerLevel level) {
        untilSurvey = SURVEY_STEPS - 1;
        room = SaunaRoom.survey(level, worldPosition.above());
        followers = List.of();
        if (room.leaky()) {
            return;
        }
        var others = new ArrayList<SaunaStoveBlockEntity>();
        for (var pos : room.stoves()) {
            if (!pos.equals(worldPosition) && level.getBlockEntity(pos) instanceof SaunaStoveBlockEntity other) {
                // An idle stove, or one from which the room is too wide to trace, knows no closed room and cannot lead.
                if (other.led == 0 && !other.room.leaky() && pos.compareTo(worldPosition) < 0) {
                    follow(other);
                    return;
                }
                others.add(other);
            }
        }
        for (var other : others) {
            other.follow(this);
        }
        followers = others;
    }

    private void follow(SaunaStoveBlockEntity other) {
        lead = other;
        led = SURVEY_STEPS + 1;
        room = other.room;
        followers = List.of();
        celsius = other.celsius;
        humidity = other.humidity;
    }

    /** The fire in the window and the glow of the stones. */
    private void show() {
        if (level == null || level.isClientSide) {
            return;
        }
        var state = getBlockState();
        var shown = state.setValue(SaunaStoveBlock.LIT, fuel > 0)
            .setValue(SaunaStoveBlock.HEAT, stones < STEAM_STONES ? 0 : stones < HOT_STONES ? 1 : 2);
        if (shown != state) {
            level.setBlock(worldPosition, shown, 3);
        }
    }

    private void thermometers(ServerLevel level) {
        int mark = SaunaThermometerBlock.mark(celsius);
        for (var thermometer : room.thermometers()) {
            var shown = level.getBlockState(thermometer);
            if (shown.is(HSBlocks.SAUNA_THERMOMETER.get()) && shown.getValue(SaunaThermometerBlock.LEVEL) != mark) {
                level.setBlock(thermometer, shown.setValue(SaunaThermometerBlock.LEVEL, mark), 3);
            }
        }
    }

    /** What the air feels like {@code height} blocks above the floor. A towel mixes it, so that the heat from under the ceiling comes down. */
    public double celsiusAt(double height) {
        double layer = FLOOR_AIR + AIR_PER_BLOCK * Mth.clamp(height, 0, 2);
        return celsius + (fanned() ? Math.max(layer, AIR_PER_BLOCK + FLOOR_AIR) : layer);
    }

    private void heat(ServerLevel level) {
        // The top of a room can be a sauna while its floor is not yet one.
        if (room.cells().isEmpty() || celsiusAt(2) < Sauna.MIN_CELSIUS) {
            return;
        }
        boolean seen = false;
        for (var player : level.getEntitiesOfClass(Player.class, room.bounds())) {
            if (room.holds(player)) {
                seen = true;
                // The feet of a sitter hang below the seat.
                double height = (player.getVehicle() instanceof SeatEntity seat ? seat : player).getY() - room.bounds().minY;
                Sauna.heat(player, celsiusAt(height), humidity, fanned > 0, Sauna.INTERVAL, level.getGameTime(), worldPosition);
            }
        }
        if (seen && humidity > FAN_HUMIDITY) {
            // The steam hangs under the ceiling.
            var box = room.bounds();
            int puffs = 1 + (int) (3 * humidity);
            level.sendParticles(ChannelEffects.STEAM.get(), box.getCenter().x, box.maxY - .6, box.getCenter().z, puffs,
                box.getXsize() * .22, .15, box.getZsize() * .22, .004);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("fuel", fuel);
        tag.putDouble("stones", stones);
        tag.putDouble("celsius", celsius);
        tag.putDouble("humidity", humidity);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuel = Mth.clamp(tag.getInt("fuel"), 0, MAX_FUEL);
        celsius = tag.contains("celsius") ? Mth.clamp(tag.getDouble("celsius"), AMBIENT, MAX_CELSIUS) : AMBIENT;
        // Stoves of older versions had no stones of their own: those of a hot room are hot.
        stones = tag.contains("stones") ? Mth.clamp(tag.getDouble("stones"), AMBIENT, MAX_STONES)
            : AMBIENT + (FULL_STONES - AMBIENT) * (celsius - AMBIENT) / (MAX_CELSIUS - AMBIENT);
        humidity = Mth.clamp(tag.getDouble("humidity"), 0, 1);
    }

    // Hoppers, chutes and funnels put fuel straight into the fire.

    @Override
    public int getSlots() {
        return 1;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (fuel >= AUTO_FUEL || burnTime(stack) <= 0) {
            return stack;
        }
        if (!simulate) {
            addFuel(burnTime(stack));
        }
        return stack.copyWithCount(stack.getCount() - 1);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        return ItemStack.EMPTY;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 1;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return burnTime(stack) > 0;
    }
}
