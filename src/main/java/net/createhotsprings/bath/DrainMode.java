package net.createhotsprings.bath;


import net.createhotsprings.CreateHotSprings;

/** What a bath drain lets out. */
public enum DrainMode {
    /** Nothing leaves; a full bath overflows its rim. */
    CLOSED("closed"),
    /** A pump below may draw the bath water out. */
    DRAIN("drain"),
    /** Only what a full bath overflows comes out, so the bath stays full while fresh water runs through it. */
    OVERFLOW("overflow");

    private final String id;

    DrainMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public String getTranslationKey() {
        return CreateHotSprings.MOD_ID + ".bath_drain.mode." + id;
    }
}
