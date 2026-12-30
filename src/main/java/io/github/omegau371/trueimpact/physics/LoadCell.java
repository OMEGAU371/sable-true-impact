package io.github.omegau371.trueimpact.physics;

/** Local plate or world terrain cell, its share of work and the opposite absolute cell of greatest overlap. */
public record LoadCell(int x, int y, int z, double fraction, int otherX, int otherY, int otherZ) {}
