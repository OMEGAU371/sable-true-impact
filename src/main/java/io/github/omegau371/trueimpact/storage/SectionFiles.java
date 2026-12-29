package io.github.omegau371.trueimpact.storage;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.CREATE_NEW;
import static java.nio.file.StandardOpenOption.WRITE;

/**
 * Confined to the I/O thread. One directory rename commits a whole batch,
 * including changes to both sides of a body split. Moving the files into
 * place is idempotent and must finish before any subsequent read or write.
 */
final class SectionFiles {
    private static final System.Logger LOG = System.getLogger(SectionFiles.class.getName());
    private static final Pattern FILE = Pattern.compile("[a-f0-9]{64}\\.(tid|bak)");
    private final Path root;
    private final Path staging;
    private final Path committed;
    private boolean recovered;

    SectionFiles(Path root) {
        this.root = root;
        staging = root.resolve("writing");
        committed = root.resolve("committed");
    }

    Map<SectionKey, List<DamageCell>> load() throws IOException {
        recover();
        if (Files.notExists(root)) return Map.of();
        var names = new HashSet<String>();
        try (var stream = Files.newDirectoryStream(root)) {
            for (Path file : stream) {
                String name = file.getFileName().toString();
                if (FILE.matcher(name).matches()) names.add(name.substring(0, 64));
            }
        }
        var loaded = new HashMap<SectionKey, List<DamageCell>>();
        for (var name : names) {
            var snapshot = read(name);
            if (snapshot != null && !snapshot.cells().isEmpty()) loaded.put(snapshot.key(), snapshot.cells());
        }
        return Map.copyOf(loaded);
    }

    List<DamageCell> read(SectionKey key) throws IOException {
        recover();
        var snapshot = read(SectionCodec.name(key));
        if (snapshot == null) return List.of();
        if (!snapshot.key().equals(key)) throw new IOException("Unexpected damage section key");
        return snapshot.cells();
    }

    private SectionCodec.Snapshot read(String name) throws IOException {
        var snapshot = decode(root.resolve(name + ".tid"), name);
        return snapshot != null ? snapshot : decode(root.resolve(name + ".bak"), name);
    }

    private SectionCodec.Snapshot decode(Path file, String name) throws IOException {
        byte[] bytes;
        try (var input = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            bytes = input.readNBytes(SectionCodec.MAX_BYTES + 1);
        } catch (NoSuchFileException missing) {
            return null;
        }
        try {
            return SectionCodec.decode(bytes, name);
        } catch (IOException malformed) {
            // Only malformed bytes are quarantined. A transient I/O failure
            // must reach the caller so it cannot masquerade as a clean section.
            var bad = root.resolve(name + ".bad-" + UUID.randomUUID());
            Files.move(file, bad, ATOMIC_MOVE);
            LOG.log(System.Logger.Level.WARNING, "Isolated damage data at " + bad + " (" + malformed.getMessage() + ")");
            return null;
        }
    }

    @FunctionalInterface
    interface Writer {
        void write(Path path, byte[] data) throws IOException;
    }

    void write(Map<SectionKey, List<DamageCell>> batch) throws IOException {
        write(batch, (path, data) -> {
            var buffer = ByteBuffer.wrap(data);
            try (var file = FileChannel.open(path, CREATE_NEW, WRITE)) {
                while (buffer.hasRemaining()) file.write(buffer);
                file.force(true);
            }
        });
    }

    void write(Map<SectionKey, List<DamageCell>> batch, Writer writer) throws IOException {
        recover();
        Files.createDirectories(root);
        recovered = false;
        Files.createDirectory(staging);
        var removals = new HashSet<String>();
        for (var entry : batch.entrySet()) {
            String name = SectionCodec.name(entry.getKey());
            var cells = entry.getValue();
            if (cells.isEmpty()) removals.add(name);
            writer.write(staging.resolve(name + ".tid"), SectionCodec.encode(entry.getKey(), cells));
        }
        Files.move(staging, committed, ATOMIC_MOVE);
        install(removals);
        recovered = true;
    }

    private void recover() throws IOException {
        if (recovered) return;
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(staging) || Files.isSymbolicLink(committed))
            throw new IOException("Unexpected symbolic link under " + root);
        if (!Files.notExists(committed)) install(null);
        if (!Files.notExists(staging)) {
            for (var file : stagedFiles(staging)) Files.delete(file);
            Files.delete(staging);
        }
        recovered = true;
    }

    private static List<Path> stagedFiles(Path directory) throws IOException {
        try (var stream = Files.list(directory)) {
            return stream.filter(path -> {
                String name = path.getFileName().toString();
                return name.endsWith(".tid") && FILE.matcher(name).matches();
            }).toList();
        }
    }

    private void install(Set<String> removals) throws IOException {
        for (var file : stagedFiles(committed)) {
            var name = file.getFileName().toString().substring(0, 64);
            boolean remove;
            if (removals == null) {
                var snapshot = decode(file, name);
                if (snapshot == null) continue;
                remove = snapshot.cells().isEmpty();
            } else {
                remove = removals.contains(name);
            }
            Path primary = root.resolve(name + ".tid");
            Path backup = root.resolve(name + ".bak");
            if (remove) {
                // Keep the deletion marker until neither generation can return.
                Files.deleteIfExists(backup);
                Files.deleteIfExists(primary);
                Files.delete(file);
            } else {
                if (!Files.notExists(primary, NOFOLLOW_LINKS)) Files.move(primary, backup, ATOMIC_MOVE, REPLACE_EXISTING);
                Files.move(file, primary, ATOMIC_MOVE, REPLACE_EXISTING);
            }
        }
        Files.delete(committed);
    }
}
