package com.sagakenichi.tutorialvillager;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class NpcConfigTest {
    @TempDir Path dir;

    private static final String VALID = "npc1|V2VsY29tZQ|SGVsbG8|world|1.5|64|3|0|0";

    @Test void validRegistryPreservesDecodedData() throws Exception {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "npcs:\n- " + VALID + "\n");
        var npc = TutorialVillagerPlugin.readNpcs(file.toFile()).get("npc1");
        assertEquals("Welcome", npc.displayName());
        assertEquals("Hello", npc.message());
        assertEquals(1.5, npc.x());
    }

    @Test void malformedYamlAndMissingListAreRejectedWithoutWriting() throws Exception {
        Path file = dir.resolve("config.yml");
        String broken = "npcs: [unfinished";
        Files.writeString(file, broken);
        assertThrows(org.bukkit.configuration.InvalidConfigurationException.class,
                () -> TutorialVillagerPlugin.readNpcs(file.toFile()));
        assertEquals(broken, Files.readString(file));
        String wrong = "npcs: wrong\n";
        Files.writeString(file, wrong);
        assertThrows(IllegalArgumentException.class,
                () -> TutorialVillagerPlugin.readNpcs(file.toFile()));
        assertEquals(wrong, Files.readString(file));
    }

    @Test void malformedRowsRejectWholeRegistryRatherThanDiscardingThem() throws Exception {
        Path file = dir.resolve("config.yml");
        for (String row : new String[]{"broken", "npc2|!bad!|SGVsbG8|world|1|64|3|0|0",
                "npc2|V2VsY29tZQ|SGVsbG8|world|NaN|64|3|0|0", VALID}) {
            String original = "npcs:\n- " + VALID + "\n- " + row + "\n";
            Files.writeString(file, original);
            assertThrows(IllegalArgumentException.class,
                    () -> TutorialVillagerPlugin.readNpcs(file.toFile()));
            assertEquals(original, Files.readString(file));
        }
    }
}
