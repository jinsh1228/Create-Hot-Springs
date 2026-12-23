package net.createhotsprings.client;

import java.io.IOException;

import net.irisshaders.iris.Iris;

/** Changes the shader pack between documentation screenshots. Needs Iris and Sodium in run/mods. */
final class DocShotsShaders {
    private static String used;

    private DocShotsShaders() { }

    /** @param pack a file in run/shaderpacks, or empty for the game's own picture */
    static void use(String pack) {
        if (pack.equals(used)) {
            return;
        }
        used = pack;
        var config = Iris.getIrisConfig();
        config.setShaderPackName(pack.isEmpty() ? null : pack);
        config.setShadersEnabled(!pack.isEmpty());
        try {
            config.save();
            Iris.reload();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot use the shader pack " + pack, e);
        }
    }
}
