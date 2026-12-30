package io.github.dfa1.rocksdbffm;

import java.io.IOException;
import java.io.InputStream;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/// Infrastructure — library loading and symbol lookup.
///
/// The library is resolved only from the platform-specific native JAR on the
/// classpath, extracted to a temp file, and loaded once at class-init time.
///
/// There is deliberately no path override (no `-Drocksdb.lib.path`): loading a
/// caller-supplied native library is arbitrary native code execution in the JVM
/// process, so the loader trusts only the signed artifact on the classpath. To
/// run a self-built `librocksdb`, package it into the native resource jar — see
/// `docs/how-to.md`.
public class NativeLibrary {

    private static final Linker LINKER = Linker.nativeLinker();
    private static final SymbolLookup LIB = SymbolLookup.libraryLookup(resolveLibPath(), Arena.ofAuto());

    /// Creates a downcall handle for the symbol `name` of the bundled `librocksdb`, the only library this project binds
    /// (never libc: see `AGENTS.md`, "No C `malloc`"). Meant for a `private static final` `MH_` field: a missing
    /// symbol fails class initialization.
    ///
    /// @param name    the C symbol, as declared in `rocksdb/c.h`
    /// @param fd      the native signature of `name`
    /// @param options linker options, e.g. `Linker.Option.critical(...)` for a pure accessor that cannot block
    /// @return a handle invoking `name`
    /// @throws UnsatisfiedLinkError if `librocksdb` does not export `name`
    static MethodHandle downcall(String name, FunctionDescriptor fd, Linker.Option... options) {
        return LINKER.downcallHandle(
                LIB.find(name).orElseThrow(() ->
                                                   new UnsatisfiedLinkError("Symbol not found: " + name)),
                fd, options);
    }

    /// Whether the bundled `librocksdb` exports the symbol `name`. For our own `rocksdb_ffm_*` functions, which a
    /// `librocksdb` built without the `native/ffm` plugin does not have; everything in `rocksdb/c.h` is always there.
    ///
    /// @param name the C symbol to look for
    /// @return `true` if a [#downcall] for `name` would link
    static boolean exports(String name) {
        return LIB.find(name).isPresent();
    }

    /// Creates a global-lifetime upcall stub for the private static method `name` of the calling class, whose Java
    /// signature is derived from `fd`. Meant for a field initializer of a callback host: a method that does not match
    /// `fd` fails class initialization.
    ///
    /// @param name name of the static method to expose to native code
    /// @param fd   the native signature the stub presents
    /// @return the stub's native entry point, valid for the life of the JVM
    static MemorySegment upcall(String name, FunctionDescriptor fd) {
        Class<?> host = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(host, MethodHandles.lookup());
            return LINKER.upcallStub(lookup.findStatic(host, name, fd.toMethodType()), fd, Arena.global());
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static Path resolveLibPath() {
        String classifier = classifier();
        String ext;
        if (classifier.startsWith("osx")) {
            ext = "dylib";
        } else if (classifier.startsWith("windows")) {
            ext = "dll";
        } else {
            ext = "so";
        }
        String resource = "/native/" + classifier + "/librocksdb." + ext;

        try (InputStream in = RocksDB.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new UnsatisfiedLinkError("No bundled RocksDB library found for platform " + classifier);
            }
            return extract(in.readAllBytes(), ext);
        } catch (IOException e) {
            throw new UnsatisfiedLinkError("Failed to extract bundled RocksDB: " + e.getMessage());
        }
    }

    /// Extracts to a content-addressed path under the system temp directory
    /// instead of a fresh `Files.createTempFile` + `deleteOnExit()` per run: on
    /// Windows, a loaded DLL stays locked for the life of the process, so
    /// `deleteOnExit()` silently fails and every run leaks a copy. Hashing the
    /// bytes means repeated runs of the same version reuse the same file (no
    /// copy, nothing to delete), while an upgrade gets a fresh path instead of
    /// colliding with a copy a concurrently running older process still holds
    /// open.
    private static Path extract(byte[] bytes, String ext) throws IOException {
        Path target = Path.of(System.getProperty("java.io.tmpdir"), "rocksdbffm-" + sha256(bytes) + "." + ext);
        if (Files.isRegularFile(target) && Files.size(target) == bytes.length) {
            return target;
        }

        Path staging = Files.createTempFile(target.getParent(), "librocksdb-", "." + ext);
        try {
            Files.write(staging, bytes);
            try {
                Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                // Another process already extracted (and is holding open) the same
                // content-addressed path; its content is byte-for-byte identical by
                // construction, so falling back to it is safe.
                if (!Files.isRegularFile(target)) {
                    throw e;
                }
            }
        } finally {
            Files.deleteIfExists(staging);
        }
        return target;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    static String classifier() {
        String os = System.getProperty("os.name", "").toLowerCase();
        String arch = System.getProperty("os.arch", "").toLowerCase();
        String osName;
        if (os.contains("mac")) {
            osName = "osx";
        } else if (os.contains("win")) {
            osName = "windows";
        } else {
            osName = "linux";
        }
        String archName = (arch.equals("aarch64") || arch.equals("arm64")) ? "aarch64" : "x86_64";
        return osName + "-" + archName;
    }

    private NativeLibrary() {
        // no instances
    }
}
