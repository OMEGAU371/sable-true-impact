package io.github.omegau371.trueimpact.storage;

import java.util.UUID;

/** Signed 16-block section coordinates in the terrain (null body) or the body's local grid. */
public record SectionKey(String dimension, UUID body, int x, int y, int z) {
}
