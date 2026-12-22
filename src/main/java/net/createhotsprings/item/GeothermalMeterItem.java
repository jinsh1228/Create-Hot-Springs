package net.createhotsprings.item;

import java.util.List;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.river.RiverReading;
import net.createhotsprings.spring.SpringSources;
import net.createhotsprings.spring.SpringSurvey;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;

/** Pointed at the ground, reads the geothermal reaction of the chunk and the way to the strongest one nearby. */
public class GeothermalMeterItem extends Item {
    private static final int COOLDOWN = 20;

    public GeothermalMeterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            var survey = SpringSurvey.read(SpringSources.get(level), new ChunkPos(context.getClickedPos()));
            player.displayClientMessage(survey.message(), true);
            RiverReading.read(level, context.getClickedPos()).ifPresent(river -> player.displayClientMessage(river.message(), false));
            float pitch = switch (survey.strength()) {
                case NONE -> 0.6f;
                case COLD -> 1.2f;
                case WEAK -> 1.0f;
                case STRONG -> 1.6f;
            };
            // A cold spring rings a chime rather than the bell, so it is told apart by ear too.
            var sound = survey.strength() == SpringSurvey.Strength.COLD ? SoundEvents.NOTE_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BELL;
            level.playSound(null, context.getClickedPos(), sound.value(), SoundSource.PLAYERS, 0.5f, pitch);
            player.getCooldowns().addCooldown(this, COOLDOWN);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(CreateHotSprings.MOD_ID + ".meter.tooltip").withStyle(ChatFormatting.GRAY));
    }
}
