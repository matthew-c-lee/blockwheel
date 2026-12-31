package dev.blockwheel;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/** Regression coverage for the dependency rejection reported with release 1.0.0. */
class CompatibilityMetadataTest {
    private final String minecraft = System.getProperty("blockwheel.minecraft", "26.2");
    private final boolean minecraft262 = minecraft.equals("26.2");
    private final boolean minecraft264 = minecraft.equals("26.4");
    private JsonObject dependencies() throws Exception {
        try (var stream = getClass().getClassLoader().getResourceAsStream("fabric.mod.json")) {
            assertNotNull(stream, "The processed release metadata must be on the test classpath");
            var metadata = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("blockwheel", metadata.get("id").getAsString());
            return metadata.getAsJsonObject("depends");
        }
    }

    private boolean accepts(String dependency, String version) throws Exception {
        String predicate = dependencies().get(dependency).getAsString();
        return VersionPredicate.parse(predicate).test(Version.parse(version));
    }

    @Test void acceptsTheSelectedBuildBaseline() throws Exception {
        assertTrue(accepts("fabricloader", minecraft264 ? "0.20.1" : "0.19.5"));
        assertTrue(accepts("fabric-api", (minecraft262 ? "0.160.0+" : "0.169.4+") + minecraft));
        assertTrue(accepts("minecraft", minecraft));
    }

    @Test void allowsNewerLoaderAndApiVersions() throws Exception {
        assertTrue(accepts("fabricloader", minecraft264 ? "0.21.0" : "0.20.1"));
        assertTrue(accepts("fabric-api", (minecraft262 ? "0.161.0+" : "0.170.0+") + minecraft));
    }

    @Test void rejectsVersionsBelowTheTestedBaseline() throws Exception {
        assertFalse(accepts("fabricloader", minecraft264 ? "0.20.0" : "0.19.4"));
        assertFalse(accepts("fabric-api", (minecraft262 ? "0.159.0+" : "0.169.3+") + minecraft));
        assertFalse(accepts("minecraft", "26.1"));
    }

    @Test void rejectsOtherMinecraftBuildsAndNextDrop() throws Exception {
        for (String other : new String[]{"26.2", "26.3", "26.4", "26.5"}) {
            if (!other.equals(minecraft)) assertFalse(accepts("minecraft", other), other);
        }
    }
}
