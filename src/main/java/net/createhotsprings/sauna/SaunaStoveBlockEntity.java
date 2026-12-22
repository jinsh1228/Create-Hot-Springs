package net.createhotsprings.sauna;

import java.util.List;

import net.createhotsprings.registry.HSBlockEntities;
import net.createhotsprings.registry.HSBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * What a sauna stove remembers: the fuel left, the temperature of the room air and the humidity of it. The room is traced every
 * {@link #SURVEY_INTERVAL} ticks, never per player; the bathers inside are heated every {@link Sauna#INTERVAL} ticks.
 */
public class SaunaStoveBlockEntity extends BlockEntity {
    /** The most fuel a stove holds, in ticks of burning: ten minutes. */
    public static final int MAX_FUEL = 12000;
    public static final int SURVEY_INTERVAL = 100;
    public static final double AMBIENT = 20;
    /** The hottest a sauna gets, and the heat of an open room. The heater warms a room of up to about 19 cells all the way. */
    public static final double MAX_CELSIUS = 100;
    public static final double OPEN_CELSIUS = 38;
    public static final double HEATING_CELLS = 1900;
    /** °C per tick a lit stove warms the air toward its target, and a cold or overshooting room cools. */
    public static final double WARMING = 0.04;
    public static final double COOLING = 0.015;
    /** Humidity (0 to 1) a bottle and a bucket of water thrown on the stones make, what it loses per tick, and the faster loss with a vent. */
    public static final float BOTTLE_HUMIDITY = 0.3f;
    public static final float BUCKET_HUMIDITY = 0.7f;
    public static final float DRYING = 0.0003f;
    public static final float VENTED_DRYING = 0.0015f;

    private int fuel;
    private double celsius = AMBIENT;
    private float humidity;
    private int age;
    private SaunaRoom room = new SaunaRoom(java.util.Set.of(), true, false, List.of(), List.of());

    public SaunaStoveBlockEntity(BlockPos pos, BlockState state) {
        super(HSBlockEntities.SAUNA_STOVE.get(), pos, state);
    }

    public int fuel() {
        return fuel;
    }

    public double celsius() {
        return celsius;
    }

    public float humidity() {
        return humidity;
    }

    public SaunaRoom room() {
        return room;
    }

    /** Puts {@code ticks} of burning in the firebox; false when it would overflow. */
    public boolean addFuel(int ticks) {
        if (fuel >= MAX_FUEL) {
            return false;
        }
        fuel = Math.min(MAX_FUEL, fuel + ticks);
        setChanged();
        return true;
    }

    /** Water on the stones: steam, and more humidity, but only while they are hot. */
    public boolean loyly(float amount, ServerLevel level) {
        if (celsius < Sauna.MIN_CELSIUS) {
            return false;
        }
        humidity = Math.min(1, humidity + amount);
        setChanged();
        level.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + .5, worldPosition.getY() + 1.1, worldPosition.getZ() + .5, 14, .25, .1, .25, .04);
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, .7f, 1.2f);
        return true;
    }

    public Component status() {
        return Component.translatable("japanese_hot_springs.sauna.stove", Math.round(celsius), Math.round(humidity * 100),
            Component.translatable("japanese_hot_springs.sauna." + (fuel > 0 ? "burning" : "out")), fuel / 20);
    }

    /** The heater's target temperature for a room: a closed room it can warm, or the draughty air of an open one. */
    public static double target(SaunaRoom room, boolean lit) {
        if (!lit) {
            return AMBIENT;
        }
        if (room.leaky() || room.cells().isEmpty()) {
            return OPEN_CELSIUS;
        }
        return Math.min(MAX_CELSIUS, 30 + HEATING_CELLS / room.cells().size());
    }

    public void serverTick(ServerLevel level) {
        if (age % SURVEY_INTERVAL == 0) {
            room = SaunaRoom.survey(level, worldPosition.above());
        }
        age++;
        boolean lit = fuel > 0;
        if (lit) {
            fuel--;
        }
        BlockState state = getBlockState();
        if (state.getValue(SaunaStoveBlock.LIT) != lit) {
            level.setBlock(worldPosition, state.setValue(SaunaStoveBlock.LIT, lit), 3);
        }
        double target = target(room, lit);
        celsius = celsius < target ? Math.min(target, celsius + WARMING) : Math.max(target, celsius - COOLING);
        if (humidity > 0) {
            humidity = Math.max(0, humidity - (room.vented() || celsius < Sauna.MIN_CELSIUS ? VENTED_DRYING : DRYING));
        }
        if (age % Sauna.INTERVAL == 0) {
            heatRoom(level);
        }
    }

    private void heatRoom(ServerLevel level) {
        setChanged();
        for (var thermometer : room.thermometers()) {
            var shown = level.getBlockState(thermometer);
            if (shown.is(HSBlocks.SAUNA_THERMOMETER.get())) {
                int mark = SaunaThermometerBlock.mark(celsius);
                if (shown.getValue(SaunaThermometerBlock.LEVEL) != mark) {
                    level.setBlock(thermometer, shown.setValue(SaunaThermometerBlock.LEVEL, mark), 3);
                }
            }
        }
        if (celsius < Sauna.MIN_CELSIUS || room.cells().isEmpty()) {
            return;
        }
        var bounds = bounds(room);
        for (Player player : level.getEntitiesOfClass(Player.class, bounds)) {
            if (room.cells().contains(player.blockPosition())) {
                Sauna.heat(player, celsius, humidity, Sauna.INTERVAL, level.getGameTime());
            }
        }
    }

    private static AABB bounds(SaunaRoom room) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var cell : room.cells()) {
            minX = Math.min(minX, cell.getX());
            minY = Math.min(minY, cell.getY());
            minZ = Math.min(minZ, cell.getZ());
            maxX = Math.max(maxX, cell.getX());
            maxY = Math.max(maxY, cell.getY());
            maxZ = Math.max(maxZ, cell.getZ());
        }
        return new AABB(minX, minY, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("fuel", fuel);
        tag.putDouble("celsius", celsius);
        tag.putFloat("humidity", humidity);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuel = tag.getInt("fuel");
        celsius = tag.contains("celsius") ? Mth.clamp(tag.getDouble("celsius"), 0, 200) : AMBIENT;
        humidity = tag.getFloat("humidity");
    }
}
