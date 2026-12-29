package io.github.omegau371.trueimpact.damage;

import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Fake public APIs keep the optional mods out of the JUnit classpath. */
class CoverMaterialReaderTest {
    static class Single {
        String cover;
        public String getMaterial() { return cover; }
    }
    record Storage(Set<String> states) {
        public Set<String> getAllMaterials() { return states; }
    }
    record Multi(Storage storage) {
        public Storage getMaterialItemStorage() { return storage; }
        public String getMaterial() { return "default part"; }
    }
    record BlockContent(String state) {
        public String getState() { return state; }
    }
    record Camo(Object content) {
        public Object getContent() { return content; }
    }
    record Framed(Camo camo) {
        public Camo getCamo() { return camo; }
    }
    record DoubleFramed(Camo first, Camo second) {
        public Camo getCamo() { return first; }
        public Camo getCamoTwo() { return second; }
    }
    static class Broken {
        public Object getMaterial() { throw new IllegalStateException("missing data"); }
    }

    @Test void readsCurrentMaterialWithoutCachingCoverOrEntity() {
        Single panel = new Single();
        assertNull(CoverMaterialReader.read(panel));
        panel.cover = "glass";
        assertEquals("glass", CoverMaterialReader.read(panel));
        panel.cover = "obsidian";
        assertEquals("obsidian", CoverMaterialReader.read(panel));
        assertNull(CoverMaterialReader.read(new Single()));
    }

    @Test void copycatsNeverUsesAnArbitraryDefaultPart() {
        assertNull(CoverMaterialReader.read(new Multi(null)));
        assertNull(CoverMaterialReader.read(new Multi(new Storage(Set.of()))));
        assertNull(CoverMaterialReader.read(new Multi(new Storage(Set.of("glass", "oak")))));
        assertEquals("oak", CoverMaterialReader.read(new Multi(new Storage(Set.of("oak")))));
    }

    @Test void framedBlocksOnlyAcceptsBlockContent() {
        assertEquals("oak", CoverMaterialReader.read(new Framed(new Camo(new BlockContent("oak")))));
        assertNull(CoverMaterialReader.read(new Framed(new Camo(new Object()))));
        assertNull(CoverMaterialReader.read(new Framed(new Camo(null))));
        assertNull(CoverMaterialReader.read(new Framed(null)));
    }

    @Test void doubleFramedRequiresMatchingStatesInBothSlots() {
        Camo oak = new Camo(new BlockContent("oak"));
        assertEquals("oak", CoverMaterialReader.read(new DoubleFramed(oak, new Camo(new BlockContent("oak")))));
        assertNull(CoverMaterialReader.read(new DoubleFramed(oak, new Camo(new BlockContent("glass")))));
        assertNull(CoverMaterialReader.read(new DoubleFramed(oak, new Camo(null))));
        assertNull(CoverMaterialReader.read(new DoubleFramed(oak, null)));
    }

    @Test void missingOrThrowingGetterFallsBack() {
        assertNull(CoverMaterialReader.read(null));
        assertNull(CoverMaterialReader.read(new Object()));
        assertNull(CoverMaterialReader.read(new Broken()));
    }
}
