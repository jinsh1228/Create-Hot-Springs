package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.bath.BathSpoutBlockEntity;
import net.createhotsprings.bath.CloudyMineral;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A yunohana that is stirred into a bath, on its water or at its spout, and clouds it (docs/bath.md). */
public class CloudyMineralItem extends Item {
    private static final String KEY = CreateHotSprings.MOD_ID + ".cloud.";
    /** Ticks before the next one, while the button is held. */
    private static final int PAUSE = 8;

    private final CloudyMineral mineral;

    public CloudyMineralItem(CloudyMineral mineral, Properties properties) {
        super(properties);
        this.mineral = mineral;
    }

    public CloudyMineral mineral() {
        return mineral;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (level instanceof ServerLevel server) {
            var surface = SpringWaterReading.bath(server, player);
            if (surface.isEmpty()) {
                return InteractionResultHolder.pass(stack);
            }
            if (!stir(server, player, stack, surface.get().bath(), surface.get().point())) {
                return InteractionResultHolder.fail(stack);
            }
            player.swing(hand, true);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Puts one of the stack into the bath and tells the player what became of it. Returns whether it went in. */
    public boolean stir(ServerLevel level, Player player, ItemStack stack, BathSpoutBlockEntity bath, Vec3 at) {
        var result = bath.stirIn(mineral);
        player.displayClientMessage(switch (result) {
            case STIRRED -> Component.translatable(KEY + "stirred", stack.getHoverName(), Math.round(bath.water().cloud().strength() * 100));
            case NO_WATER -> Component.translatable(CreateHotSprings.MOD_ID + ".bath.no_water");
            case OTHER_SPRING -> Component.translatable(KEY + "other_spring", stack.getHoverName(), mineral.springs());
            case FULL -> Component.translatable(KEY + "full");
        }, true);
        if (result != BathSpoutBlockEntity.Stirred.STIRRED) {
            return false;
        }
        stack.consume(1, player);
        player.getCooldowns().addCooldown(this, PAUSE);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, .7f, 1.4f);
        level.sendParticles(new DustParticleOptions(Vec3.fromRGB24(mineral.color()).toVector3f(), 1.1f), at.x, at.y + .08, at.z, 14, .2, .04, .2, 0);
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(KEY + "tooltip", mineral.springs()).withStyle(ChatFormatting.GRAY));
    }
}
