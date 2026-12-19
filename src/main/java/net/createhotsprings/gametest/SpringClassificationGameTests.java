package net.createhotsprings.gametest;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;

import com.google.gson.JsonParser;

import net.createhotsprings.CreateHotSprings;
import net.createhotsprings.spring.Constituent;
import net.createhotsprings.spring.SpringClassification;
import net.createhotsprings.spring.SpringData;
import net.createhotsprings.spring.SpringType;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.StringDecomposer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The spring type and name of analyses like real ones, read in the Japanese the names are defined in. */
@GameTestHolder(CreateHotSprings.MOD_ID)
@PrefixGameTestTemplate(false)
public class SpringClassificationGameTests {
    private static SpringData spring(double celsius, double ph, Object... amounts) {
        var constituents = new EnumMap<Constituent, Float>(Constituent.class);
        for (int index = 0; index < amounts.length; index += 2) {
            constituents.put((Constituent) amounts[index], ((Number) amounts[index + 1]).floatValue());
        }
        return new SpringData(Level.OVERWORLD, 0, 0, (float) (celsius + 273.15), (float) ph, constituents);
    }

    private static void assertName(GameTestHelper h, SpringData spring, String expected) {
        String name = japanese(() -> SpringClassification.of(spring).fullName().getString());
        h.assertTrue(expected.equals(name), "Expected " + expected + " but was " + name);
    }

    /** Reads with ja_jp.json in place of the server's language, which is English, and puts that back. */
    private static String japanese(Supplier<String> text) {
        var previous = Language.getInstance();
        Language.inject(japanese());
        try {
            return text.get();
        } finally {
            Language.inject(previous);
        }
    }

    private static Language japanese() {
        var stream = CreateHotSprings.class.getResourceAsStream("/assets/" + CreateHotSprings.MOD_ID + "/lang/ja_jp.json");
        if (stream == null) {
            throw new IllegalStateException("No ja_jp.json");
        }
        Map<String, String> entries = new java.util.HashMap<>();
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().entrySet().forEach(entry -> entries.put(entry.getKey(), entry.getValue().getAsString()));
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
        return new Language() {
            @Override
            public String getOrDefault(String key, String fallback) {
                return entries.getOrDefault(key, fallback);
            }

            @Override
            public boolean has(String key) {
                return entries.containsKey(key);
            }

            @Override
            public boolean isDefaultRightToLeft() {
                return false;
            }

            @Override
            public FormattedCharSequence getVisualOrder(FormattedText text) {
                return sink -> text.visit((style, part) -> StringDecomposer.iterateFormatted(part, style, sink)
                    ? Optional.empty() : FormattedText.STOP_ITERATION, Style.EMPTY).isPresent();
            }
        };
    }

    @GameTest(template = "empty")
    public static void aWeakSpringAboveTwentyFiveDegreesIsAnAlkalineSimpleSpring(GameTestHelper h) {
        var spring = spring(60, 9.2,
            Constituent.SODIUM, 120, Constituent.CHLORIDE, 50, Constituent.HYDROGEN_CARBONATE, 150, Constituent.METASILICIC_ACID, 80);
        var classification = SpringClassification.of(spring);
        h.assertTrue(classification.therapeutic(), "Warm enough to be therapeutic");
        h.assertTrue(classification.types().equals(Set.of(SpringType.SIMPLE)), "Simple: " + classification.types());
        h.assertTrue(Math.abs(classification.dissolvedSolids() - 400) < 0.01, "Dissolved solids: " + classification.dissolvedSolids());
        assertName(h, spring, "アルカリ性単純温泉（低張性アルカリ性高温泉）");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aSaltySpringIsNamedByItsMainIons(GameTestHelper h) {
        var spring = spring(70, 7.0,
            Constituent.SODIUM, 3000, Constituent.CALCIUM, 200, Constituent.CHLORIDE, 5000, Constituent.SULFATE, 200,
            Constituent.HYDROGEN_CARBONATE, 100, Constituent.METASILICIC_ACID, 150, Constituent.CARBON_DIOXIDE, 30);
        var classification = SpringClassification.of(spring);
        h.assertTrue(classification.types().equals(Set.of(SpringType.CHLORIDE)), "Chloride: " + classification.types());
        h.assertTrue(Math.abs(classification.dissolvedSolids() - 8650) < 0.01, "Gases are not dissolved solids: " + classification.dissolvedSolids());
        assertName(h, spring, "ナトリウム－塩化物泉（等張性中性高温泉）");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void anAcidicVolcanicSpringListsItsSpecialConstituentsFirst(GameTestHelper h) {
        var spring = spring(65, 2.0,
            Constituent.HYDROGEN, 10, Constituent.ALUMINIUM, 150, Constituent.FERROUS, 30, Constituent.CALCIUM, 60, Constituent.SODIUM, 40,
            Constituent.SULFATE, 900, Constituent.CHLORIDE, 400, Constituent.METASILICIC_ACID, 200, Constituent.HYDROGEN_SULFIDE, 50);
        var classification = SpringClassification.of(spring);
        h.assertTrue(classification.types().equals(Set.of(SpringType.ACIDIC, SpringType.IRON, SpringType.SULFUR, SpringType.SULFATE, SpringType.CHLORIDE)),
            "Types: " + classification.types());
        h.assertTrue(classification.hydrogenSulfideType(), "Mostly hydrogen sulfide");
        h.assertTrue(Math.abs(classification.totalSulfur() - 50 * 32.06 / 34.076) < 0.01, "Total sulfur: " + classification.totalSulfur());
        assertName(h, spring, "酸性・含鉄（Ⅱ）・硫黄－アルミニウム－硫酸塩・塩化物泉（硫化水素型）（低張性酸性高温泉）");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void aSpringWithOnlyASpecialConstituentTakesItsName(GameTestHelper h) {
        assertName(h, spring(30, 8.0, Constituent.RADON, 200, Constituent.SODIUM, 50, Constituent.HYDROGEN_CARBONATE, 100),
            "単純放射能温泉（低張性弱アルカリ性低温泉）");
        // Sulfur from hydrosulfide and thiosulfate is not the hydrogen sulfide type, and below 25 °C it is a cold mineral spring.
        var sulfur = spring(18, 8.6, Constituent.HYDROSULFIDE, 3, Constituent.THIOSULFATE, 1, Constituent.HYDROGEN_SULFIDE, 0.5);
        h.assertTrue(!SpringClassification.of(sulfur).hydrogenSulfideType(), "Not the hydrogen sulfide type");
        assertName(h, sulfur, "単純硫黄冷鉱泉（低張性アルカリ性冷鉱泉）");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void coldWaterWithoutEnoughInItIsNotATherapeuticSpring(GameTestHelper h) {
        var spring = spring(20, 7.0, Constituent.SODIUM, 10, Constituent.CHLORIDE, 15, Constituent.FERRIC, 5);
        var classification = SpringClassification.of(spring);
        h.assertTrue(!classification.therapeutic() && classification.types().isEmpty(), "Not therapeutic: " + classification.types());
        assertName(h, spring, "療養泉の基準に満たない水（低張性中性冷鉱泉）");
        // One milligram of sulfur is a mineral spring by law but not yet a therapeutic sulfur spring.
        var faint = spring(20, 7.0, Constituent.HYDROGEN_SULFIDE, 1.5);
        h.assertTrue(!SpringClassification.of(faint).therapeutic(), "1.41 mg of sulfur is below 2 mg");
        h.succeed();
    }
}
