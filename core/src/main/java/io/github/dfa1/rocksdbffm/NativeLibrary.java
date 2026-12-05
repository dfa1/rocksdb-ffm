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
import java.lang.invoke.MethodType;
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

    private static final MethodHandles.Lookup LOOKUP = MethodHandles.lookup();

    /// Creates a downcall handle for the symbol `name` that guards its own call, so a call site cannot forget to.
    /// Meant for a `private static final` `MH_` field, like [#downcall(String, FunctionDescriptor, Linker.Option...)].
    ///
    /// The handle takes wrapper objects where the native function takes pointers: its first `wrappers.length`
    /// parameters, each declared `ADDRESS` in `fd`, are of the classes in `wrappers`, in order. The remaining
    /// parameters are those of `fd`. The first wrapper is the receiver, a [NativeDB]; the rest are any
    /// [NativeObject]. Called, the handle runs, in order:
    ///
    /// 1. `enter()` on the receiver's [SrcuDomain];
    /// 2. each wrapper's pointer accessor (`dbPtr()` on the receiver, `readPtr()` on [ReadOptions], `ptr()` on every
    ///    other), so each pointer is read inside the section and a closed object throws [IllegalStateException];
    /// 3. the downcall;
    /// 4. `exit()`, in a `finally`.
    ///
    /// ```
    /// /// `void rocksdb_verify_checksum_with_options(rocksdb_t* db, const rocksdb_readoptions_t* options, char** errptr);`
    /// private static final MethodHandle MH_VERIFY = NativeLibrary.guardedDowncall(
    ///     "rocksdb_verify_checksum_with_options", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), NativeDB.class, ReadOptions.class
    /// );
    /// // call site: MH_VERIFY.invokeExact(db, options, err)  with  db: NativeDB, options: ReadOptions, err: MemorySegment
    /// ```
    ///
    /// Because the call site's static argument types must match exactly, `invokeExact` takes the declared wrapper
    /// classes, not subclasses.
    ///
    /// @param name     the C symbol, as declared in `rocksdb/c.h`
    /// @param fd       the native signature of `name`
    /// @param wrappers the classes of the leading wrapper arguments: the receiver [NativeDB] first
    /// @return a handle invoking `name` inside the receiver's domain
    /// @throws UnsatisfiedLinkError    if `librocksdb` does not export `name`
    /// @throws IllegalArgumentException if `wrappers` does not match the leading `ADDRESS` parameters of `fd`
    static MethodHandle guardedDowncall(String name, FunctionDescriptor fd, Class<?>... wrappers) {
        return guard(downcall(name, fd), wrappers);
    }

    /// Wraps `downcall` in the guard described at [#guardedDowncall(String, FunctionDescriptor, Class...)]. Split
    /// out of it so a benchmark or test can guard a handle that is not a `librocksdb` symbol.
    ///
    /// @param downcall a handle whose leading `wrappers.length` parameters are [MemorySegment]
    /// @param wrappers the classes of the leading wrapper arguments: the receiver [NativeDB] first
    /// @return a handle of the same type with those parameters replaced by `wrappers`
    /// @throws IllegalArgumentException if `wrappers` is empty, or does not match the leading parameters of `downcall`
    static MethodHandle guard(MethodHandle downcall, Class<?>... wrappers) {
        MethodType type = downcall.type();
        if (wrappers.length == 0 || wrappers.length > type.parameterCount()) {
            throw new IllegalArgumentException("a guarded handle needs 1.." + type.parameterCount() + " wrapper classes, got " + wrappers.length);
        }
        if (!NativeDB.class.isAssignableFrom(wrappers[0])) {
            throw new IllegalArgumentException("the first wrapper must be the receiver, a NativeDB: " + wrappers[0].getName());
        }
        for (int i = 0; i < wrappers.length; i++) {
            if (!NativeObject.class.isAssignableFrom(wrappers[i]) || type.parameterType(i) != MemorySegment.class) {
                throw new IllegalArgumentException("parameter " + i + " must be an ADDRESS wrapped by a NativeObject, not "
                        + wrappers[i].getName() + " for " + type.parameterType(i).getName());
            }
        }
        try {
            // (W0, ..., rest) -> R, each pointer read inside the section
            MethodHandle body = downcall;
            for (int i = 0; i < wrappers.length; i++) {
                body = MethodHandles.filterArguments(body, i, accessor(wrappers[i], i == 0));
            }
            // (int token, W0, ..., rest) -> R, and the exit that runs whether it returns or throws
            body = MethodHandles.dropArguments(body, 0, int.class);
            MethodHandle exit = exitCleanup(type.returnType());
            exit = exit.asType(exit.type().changeParameterType(exit.type().parameterCount() - 1, wrappers[0]));
            body = MethodHandles.tryFinally(body, exit);
            // (W0, ..., rest) -> R: the token comes from entering the receiver's domain first
            MethodHandle enter = LOOKUP.findStatic(NativeLibrary.class, "enter", MethodType.methodType(int.class, NativeDB.class))
                    .asType(MethodType.methodType(int.class, wrappers[0]));
            return MethodHandles.foldArguments(body, enter);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static MethodHandle accessor(Class<?> wrapper, boolean receiver) throws ReflectiveOperationException {
        String method = receiver ? "dbPtr" : ReadOptions.class.isAssignableFrom(wrapper) ? "readPtr" : "ptr";
        Class<?> declaring = receiver ? NativeDB.class : ReadOptions.class.isAssignableFrom(wrapper) ? ReadOptions.class : NativeObject.class;
        return LOOKUP.findVirtual(declaring, method, MethodType.methodType(MemorySegment.class))
                .asType(MethodType.methodType(MemorySegment.class, wrapper));
    }

    /// `(Throwable, R, int, NativeDB) -> R` (without the `R` for a void call): ends the section, passes the result on.
    private static MethodHandle exitCleanup(Class<?> returnType) throws ReflectiveOperationException {
        MethodHandle exit = LOOKUP.findStatic(NativeLibrary.class, "exit", MethodType.methodType(void.class, int.class, NativeDB.class));
        if (returnType == void.class) {
            return MethodHandles.dropArguments(exit, 0, Throwable.class);
        }
        MethodHandle result = MethodHandles.dropArguments(MethodHandles.identity(returnType), 0, Throwable.class);
        return MethodHandles.foldArguments(MethodHandles.dropArguments(result, 2, int.class, NativeDB.class), 2, exit);
    }

    private static int enter(NativeDB db) {
        return db.domain().enter();
    }

    private static void exit(int token, NativeDB db) {
        db.domain().exit(token);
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
