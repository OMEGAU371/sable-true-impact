package io.github.omegau371.trueimpact.damage;

public interface BlockView {
   boolean hasChunkAt(int var1, int var2, int var3);

   String getBlockId(int var1, int var2, int var3);

   boolean setBlock(int var1, int var2, int var3, String var4);
}
