package io.github.omegau371.trueimpact.client;

import java.util.function.IntBinaryOperator;

/** Repeated texels preserve the colour proportions of the active resource pack. */
final class CherryPalette {
   private final int[] colors = new int[16 * 16];
   private int size;

   void read(int width, int height, IntBinaryOperator pixelABGR) {
      size = 0;
      int cols = Math.min(width, 16), rows = Math.min(height, 16);
      for (int y = 0; y < rows; y++) {
         for (int x = 0; x < cols; x++) {
            int abgr = pixelABGR.applyAsInt((2 * x + 1) * width / (2 * cols), (2 * y + 1) * height / (2 * rows));
            if ((abgr >>> 24) < 64) continue;
            colors[size++] = Integer.reverseBytes(abgr) >>> 8;
         }
      }
      if (size == 0) colors[size++] = 0xf7b9dc;
   }

   int size() { return size; }
   int color(int index) { return colors[index]; }

   static boolean green(int rgb) {
      int g = rgb >> 8 & 255;
      return g > (rgb >> 16 & 255) && g > (rgb & 255);
   }
}
