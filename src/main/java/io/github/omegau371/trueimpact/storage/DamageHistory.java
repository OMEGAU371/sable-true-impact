package io.github.omegau371.trueimpact.storage;

/** Only irreversible impact energy crosses a save boundary. */
final class DamageHistory {
    private DamageHistory() {}

    static double at(DamageCell cell, long now, int halfLife) {
        if (halfLife <= 0 || now <= cell.tick()) return cell.energy();
        return cell.energy() * Math.pow(0.5, ((double) now - cell.tick()) / halfLife);
    }

    // A hit arrived while a chunk was still reading. Each queued notification
    // contributes only its last hit, even if the accumulator has seen several.
    static DamageCell append(DamageCell older, DamageCell newer, int halfLife) {
        if (older == null || !older.blockId().equals(newer.blockId())
                || !older.materialId().equals(newer.materialId())
                || !older.materialClass().equals(newer.materialClass())) return newer;
        double sum = at(older, newer.tick(), halfLife) + newer.effective();
        if (!Double.isFinite(sum)) return newer;
        return new DamageCell(newer.offset(), newer.blockId(), newer.materialId(), newer.materialClass(),
                sum, older.threshold(), newer.tick(), Math.min(Integer.MAX_VALUE - 1, older.hits()) + 1,
                newer.raw(), newer.effective());
    }

    static DamageCell relocated(DamageCell cell, short offset) {
        return new DamageCell(offset, cell.blockId(), cell.materialId(), cell.materialClass(),
                cell.energy(), cell.threshold(), cell.tick(), cell.hits(), cell.raw(), cell.effective());
    }
}
