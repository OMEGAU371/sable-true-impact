package io.github.omegau371.trueimpact.damage;

public enum ApplyOutcome {
   APPLIED,
   APPLIED_NO_OP,
   SKIP_EFFECTS_DISABLED,
   SKIP_INVALID_ENERGY,
   SKIP_BELOW_THRESHOLD,
   SKIP_MATERIAL_CLASS,
   SKIP_CHUNK_UNLOADED,
   SKIP_BLOCK_MISMATCH,
   SKIP_SET_FAILED;

   public boolean wasApplied() {
      return this == APPLIED || this == APPLIED_NO_OP;
   }
}
