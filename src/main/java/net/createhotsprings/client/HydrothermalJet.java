package net.createhotsprings.client;

import net.createhotsprings.registry.HSBlocks;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.NoRenderParticle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;

/** One short emitter per server pulse. Only the client simulates individual eddies. */
final class HydrothermalJet extends NoRenderParticle {
    private final SpriteSet sprites;
    private final BlockPos nozzle;
    private final float intensity;

    HydrothermalJet(ClientLevel level, double x, double y, double z, double heat, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        this.nozzle = BlockPos.containing(x, y, z).below();
        this.intensity = (float) Mth.clamp(heat / 6.0, .16, 1);
        lifetime = 20;
    }

    @Override
    public void tick() {
        if (age++ >= lifetime || !level.getBlockState(nozzle).is(HSBlocks.HYDROTHERMAL_VENT.get())
            || !level.getFluidState(nozzle.above()).is(FluidTags.WATER)) {
            remove();
            return;
        }
        double dx = random.nextGaussian() * .065;
        double dz = random.nextGaussian() * .065;
        double phase = level.getGameTime() * .33 + nozzle.getX() * 1.7 + nozzle.getZ();
        double lift = .29 + intensity * .13 + .045 * Math.sin(phase);
        double radialX = .16 * Math.cos(phase);
        double radialZ = .16 * Math.sin(phase);
        level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, x + dx, y, z + dz, dx * .3, lift, dz * .3);
        if (age % 2 == 0) {
            level.addParticle(ParticleTypes.BUBBLE, x - dx, y, z - dz, -dx, lift, -dz);
        }
        // The tight, bright core expands into overlapping blue-grey clouds.
        var engine = net.minecraft.client.Minecraft.getInstance().particleEngine;
        engine.add(new Eddy(level, x + dx, y, z + dz, lift, sprites, true));
        engine.add(new Eddy(level, x - dx, y + lift * .5, z - dz, lift, sprites, true));
        if (age % 2 == 0) {
            engine.add(new Eddy(level, x + radialX, y, z + radialZ, lift, sprites, false));
        }
        // Use world time so a packet boundary cannot reset the burst rhythm.
        long clock = level.getGameTime() + nozzle.asLong();
        if (Math.floorMod(clock, 32) == 0) {
            double angle = random.nextDouble() * Math.PI * 2;
            double speed = .74 + intensity * .19;
            for (int i = 0; i < 19; i++) {
                double direction = angle + i * 2.4;
                double spread = .018 * (i % 6);
                double vx = .04 * Math.cos(angle) + spread * Math.cos(direction);
                double vz = .04 * Math.sin(angle) + spread * Math.sin(direction);
                var puff = new Eddy(level, x + vx, y, z + vz, speed, sprites, false);
                puff.launch(vx, speed * (1 - .008 * i), vz);
                engine.add(puff);
                level.addParticle(ParticleTypes.BUBBLE, x + vx, y, z + vz, vx, speed, vz);
            }
        }
        level.addParticle(ParticleTypes.BUBBLE_COLUMN_UP, x - radialX, y, z - radialZ,
            -radialX * .4, lift, -radialZ * .4);
    }

    private static final class Eddy extends WaterParticle {
        private final boolean core;
        private boolean burst;
        private final float radius;
        private final float spin;
        private final float opacity;

        Eddy(ClientLevel level, double x, double y, double z, double speed, SpriteSet sprites, boolean core) {
            super(level, x, y, z);
            this.core = core;
            pickSprite(sprites);
            setSize(.06f, .06f);
            lifetime = core ? 14 + random.nextInt(6) : 38 + random.nextInt(22);
            radius = core ? .85f : 1.60f + .58f * random.nextFloat();
            spin = (random.nextFloat() - .5f) * .12f;
            roll = oRoll = random.nextFloat() * Mth.TWO_PI;
            opacity = core ? 1f : .82f;
            if (core) {
                setColor(.81f, .96f, 1f);
            } else {
                setColor(.59f, .80f, .89f);
            }
            alpha = 0;
            xd = random.nextGaussian() * (core ? .021 : .041);
            yd = speed * (.85 + random.nextDouble() * .33);
            zd = random.nextGaussian() * (core ? .021 : .041);
            friction = core ? .965f : .971f;
        }

        void launch(double vx, double vy, double vz) {
            burst = true;
            xd = vx;
            yd = vy;
            zd = vz;
            friction = .981f;
            lifetime = 54 + random.nextInt(12);
            setColor(.79f, .93f, 1f);
        }

        @Override
        public void tick() {
            super.tick();
            if (yd <= 0 || !level.getFluidState(BlockPos.containing(x, y, z)).is(FluidTags.WATER)) {
                remove();
                return;
            }
            if (!core) {
                double swirl = (age * .17 + spin * 65);
                xd += .003 * Math.cos(swirl);
                zd += .003 * Math.sin(swirl);
            }
            oRoll = roll;
            roll += spin;
            float progress = age / (float) lifetime;
            alpha = opacity * Math.min(1, progress * (core ? 18 : burst ? 16 : 5)) * (1 - progress * progress);
        }

        @Override
        protected int getLightColor(float partialTick) {
            int light = super.getLightColor(partialTick);
            int minimum = core ? 208 : burst ? 176 : 144;
            return (light & 0xffff0000) | Math.max(light & 0xffff, minimum);
        }

        @Override
        public float getQuadSize(float partialTick) {
            float t = (age + partialTick) / lifetime;
            if (burst) {
                return .44f + radius * (.45f * Mth.sqrt(t) + .53f * t);
            }
            return (core ? .33f : .28f) + radius * Mth.sqrt(t);
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
