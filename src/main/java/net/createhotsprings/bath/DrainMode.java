package net.createhotsprings.bath;

import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.INamedIconOptions;
import com.simibubi.create.foundation.gui.AllIcons;

import net.createhotsprings.CreateHotSprings;

/** What a bath drain lets out, set with Create's Value Settings. */
public enum DrainMode implements INamedIconOptions {
    /** Nothing leaves; a full bath overflows its rim. */
    CLOSED("closed", AllIcons.I_DISABLE),
    /** A pump below may draw the bath water out. */
    DRAIN("drain", AllIcons.I_CLEAR),
    /** Only what a full bath overflows comes out, so the bath stays full while fresh water runs through it. */
    OVERFLOW("overflow", AllIcons.I_FILL);

    private final String id;
    private final AllIcons icon;

    DrainMode(String id, AllIcons icon) {
        this.id = id;
        this.icon = icon;
    }

    public String id() {
        return id;
    }

    @Override
    public AllIcons getIcon() {
        return icon;
    }

    @Override
    public String getTranslationKey() {
        return CreateHotSprings.MOD_ID + ".bath_drain.mode." + id;
    }
}
