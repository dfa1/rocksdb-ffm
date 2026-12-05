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
    /// Use it for every call that passes a pointer owned by a database, a transaction or another object that a
    /// `close()` on another thread can free, which is nearly every call; plain `downcall` stays for static factories,
    /// destroyers, cold accessors on free-standing objects (options), and calls the caller guards by hand because it
    /// must keep its section open past the call (a scoped zero-copy read).
    ///
    /// The handle takes wrapper objects where the native function takes pointers: its first `wrappers.length`
    /// parameters, each declared `ADDRESS` in `fd`, are of the classes in `wrappers`, in order. The remaining
    /// parameters are those of `fd`. The receiver is the first wrapper that has a domain: a [NativeDB] (its
    /// [SrcuDomain]), or a child that receives calls (its [ChildDomain]); wrappers before it have none (a
    /// [BackupEngine] takes the database as its second argument). The rest are any [NativeObject]. Called, the handle
    /// runs, in order:
    ///
    /// 1. `enter()` on the receiver's domain;
    /// 2. each wrapper's pointer accessor, so each pointer is read inside the section and a closed object throws
    ///    [IllegalStateException]: the pointer `receiver` names for the receiver, `readPtr()` on [ReadOptions], `ptr()`
    ///    on every other;
    /// 3. the downcall;
    /// 4. `exit()`, in a `finally`.
    ///
    /// ```
    /// /// `void rocksdb_verify_checksum_with_options(rocksdb_t* db, const rocksdb_readoptions_t* options, char** errptr);`
    /// MH_VERIFY = NativeLibrary.guardedDowncall(
    ///     "rocksdb_verify_checksum_with_options", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS), Receiver.BASE_DB, NativeDB.class, ReadOptions.class
    /// );
    /// // call site: MH_VERIFY.invokeExact(db, options, err)  with  db: NativeDB, options: ReadOptions, err: MemorySegment
    /// ```
    ///
    /// Because the call site's static argument types must match exactly, `invokeExact` takes the declared wrapper
    /// classes, not subclasses.
    ///
    /// @param name     the C symbol, as declared in `rocksdb/c.h`
    /// @param fd       the native signature of `name`
    /// @param receiver which pointer of the first wrapper the symbol takes
    /// @param wrappers the classes of the leading wrapper arguments, the receiver among them
    /// @return a handle invoking `name` inside the receiver's domain
    /// @throws UnsatisfiedLinkError    if `librocksdb` does not export `name`
    /// @throws IllegalArgumentException if `receiver` and `wrappers` do not match the leading `ADDRESS` parameters of `fd`
    static MethodHandle guardedDowncall(String name, FunctionDescriptor fd, Receiver receiver, Class<?>... wrappers) {
        return guard(downcall(name, fd), receiver, wrappers);
    }

    /// Wraps `downcall` in the guard described at [#guardedDowncall(String, FunctionDescriptor, Receiver, Class...)]. Split
    /// out of it so a benchmark or test can guard a handle that is not a `librocksdb` symbol.
    ///
    /// @param downcall a handle whose leading `wrappers.length` parameters are [MemorySegment]
    /// @param receiver which pointer of the first wrapper the handle takes
    /// @param wrappers the classes of the leading wrapper arguments: the receiver first
    /// @return a handle of the same type with those parameters replaced by `wrappers`
    /// @throws IllegalArgumentException if `wrappers` is empty, does not match the leading parameters of `downcall`, or
    ///                                  names a receiver without a domain, or a pointer it does not have
    static MethodHandle guard(MethodHandle downcall, Receiver receiver, Class<?>... wrappers) {
        MethodType type = downcall.type();
        if (wrappers.length == 0 || wrappers.length > type.parameterCount()) {
            throw new IllegalArgumentException("a guarded handle needs 1.." + type.parameterCount() + " wrapper classes, got " + wrappers.length);
        }
        for (int i = 0; i < wrappers.length; i++) {
            if (!NativeObject.class.isAssignableFrom(wrappers[i]) || type.parameterType(i) != MemorySegment.class) {
                throw new IllegalArgumentException("parameter " + i + " must be an ADDRESS wrapped by a NativeObject, not "
                        + wrappers[i].getName() + " for " + type.parameterType(i).getName());
            }
        }
        int owner = ownerIndex(wrappers);
        Class<?> ownerClass = wrappers[owner];
        boolean database = NativeDB.class.isAssignableFrom(ownerClass);
        if (receiver == Receiver.BASE_DB && !database) {
            throw new IllegalArgumentException("only a NativeDB has a base rocksdb_t*: " + ownerClass.getName());
        }
        Class<? extends Domain> domainType = database ? SrcuDomain.class : ChildDomain.class;
        try {
            // (Wowner) -> the owner's concrete domain class, never the Domain interface: the hot path stays monomorphic
            MethodHandle domainOf = LOOKUP.findVirtual(database ? NativeDB.class : ownerClass, "domain", MethodType.methodType(domainType))
                    .asType(MethodType.methodType(domainType, ownerClass));
            // (W0, ..., rest) -> R, each pointer read inside the section
            MethodHandle body = downcall;
            for (int i = 0; i < wrappers.length; i++) {
                body = MethodHandles.filterArguments(body, i, accessor(wrappers[i], i == owner ? receiver : null));
            }
            // (W0, ..., int token, Wowner, ..., rest) -> R, and the exit that runs whether it returns or throws
            body = MethodHandles.dropArguments(body, owner, int.class);
            body = MethodHandles.tryFinally(body, exitCleanup(type.returnType(), domainType, domainOf, wrappers, owner));
            // (W0, ..., rest) -> R: the token comes from entering the owner's domain first, before any pointer is read
            MethodHandle enter = MethodHandles.filterArguments(
                    LOOKUP.findVirtual(domainType, "enter", MethodType.methodType(int.class)), 0, domainOf);
            return MethodHandles.foldArguments(body, owner, enter);
        } catch (ReflectiveOperationException e) {
            throw new IllegalArgumentException("a guarded receiver needs a package-private `" + domainType.getSimpleName()
                    + " domain()`: " + ownerClass.getName(), e);
        }
    }

    /// The first wrapper that has a domain, the one the call enters: a database, or a child that receives calls. Wrappers
    /// before it have none (a `BackupEngine` takes the database it backs up as its second argument).
    private static int ownerIndex(Class<?>[] wrappers) {
        for (int i = 0; i < wrappers.length; i++) {
            if (NativeDB.class.isAssignableFrom(wrappers[i])) {
                return i;
            }
            try {
                if (wrappers[i].getDeclaredMethod("domain").getReturnType() == ChildDomain.class) {
                    return i;
                }
            } catch (NoSuchMethodException _) {
                // no domain: an argument only
            }
        }
        throw new IllegalArgumentException("a guarded handle needs a wrapper with a domain, a NativeDB or a child with a package-private "
                + "`ChildDomain domain()`: " + java.util.Arrays.toString(wrappers));
    }

    /// `receiver` is `null` for every wrapper but the owner.
    private static MethodHandle accessor(Class<?> wrapper, Receiver receiver) throws ReflectiveOperationException {
        String method;
        Class<?> declaring;
        if (receiver == Receiver.BASE_DB) {
            method = "dbPtr";
            declaring = NativeDB.class;
        } else if (receiver == null && ReadOptions.class.isAssignableFrom(wrapper)) {
            method = "readPtr";
            declaring = ReadOptions.class;
        } else {
            method = "ptr";
            declaring = NativeObject.class;
        }
        return LOOKUP.findVirtual(declaring, method, MethodType.methodType(MemorySegment.class))
                .asType(MethodType.methodType(MemorySegment.class, wrapper));
    }

    /// `(Throwable, R, W0, ..., int, Wowner) -> R` (without the `R` for a void call): ends the section, passes the result
    /// on. The parameters after `R` are the leading parameters of the guarded body, as `tryFinally` requires.
    private static MethodHandle exitCleanup(Class<?> returnType, Class<? extends Domain> domainType, MethodHandle domainOf,
                                            Class<?>[] wrappers, int owner) throws ReflectiveOperationException {
        // (Wowner, int) -> void, then (int, Wowner) -> void
        MethodHandle exit = MethodHandles.filterArguments(
                LOOKUP.findVirtual(domainType, "exit", MethodType.methodType(void.class, int.class)), 0, domainOf);
        exit = MethodHandles.permuteArguments(exit, MethodType.methodType(void.class, int.class, wrappers[owner]), 1, 0);
        // (W0, ..., W(owner - 1), int, Wowner) -> void
        exit = MethodHandles.dropArguments(exit, 0, java.util.Arrays.copyOfRange(wrappers, 0, owner));
        if (returnType == void.class) {
            return MethodHandles.dropArguments(exit, 0, Throwable.class);
        }
        MethodHandle result = MethodHandles.dropArguments(MethodHandles.identity(returnType), 0, Throwable.class);
        result = MethodHandles.dropArguments(result, 2, exit.type().parameterList());
        return MethodHandles.foldArguments(result, 2, exit);
    }

    private static final System.Logger LOG = System.getLogger(NativeLibrary.class.getName());

    /// Creates a global-lifetime upcall stub for the private static method `name` of the calling class, whose Java
    /// signature is derived from `fd`. Meant for a field initializer of a callback host: a method that does not match
    /// `fd` fails class initialization.
    ///
    /// The target is wrapped in a last-resort `catch (Throwable)`: an exception that escapes an upcall terminates the
    /// JVM, so it is logged at ERROR instead and the stub returns zero (`NULL` for a pointer, nothing for `void`). A
    /// target that can fail in a way RocksDB should see differently, such as a merge that must report failure or a
    /// compaction filter that must keep the entry, still catches its own exceptions and returns its own fallback: this
    /// is only the net under them.
    ///
    /// @param name name of the static method to expose to native code
    /// @param fd   the native signature the stub presents
    /// @return the stub's native entry point, valid for the life of the JVM
    static MemorySegment upcall(String name, FunctionDescriptor fd) {
        Class<?> host = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE).getCallerClass();
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(host, MethodHandles.lookup());
            MethodHandle target = lookup.findStatic(host, name, fd.toMethodType());
            return LINKER.upcallStub(withSafetyNet(target, host.getName() + "." + name), fd, Arena.global());
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /// Wraps `target` so that any [Throwable] it throws is logged at ERROR and answered with zero.
    ///
    /// @param target the upcall target
    /// @param what   the target's name, for the log message
    /// @return a handle of the same type that never throws
    static MethodHandle withSafetyNet(MethodHandle target, String what) {
        try {
            MethodType type = target.type();
            MethodHandle log = MethodHandles.insertArguments(
                    LOOKUP.findStatic(NativeLibrary.class, "logUpcallFailure", MethodType.methodType(void.class, String.class, Throwable.class)),
                    0, what);
            // (Throwable) -> R: log, then return zero
            Class<?> returnType = type.returnType();
            MethodHandle zero;
            if (returnType == void.class) {
                zero = MethodHandles.empty(MethodType.methodType(void.class, Throwable.class));
            } else if (returnType == MemorySegment.class) {
                zero = MethodHandles.dropArguments(MethodHandles.constant(MemorySegment.class, MemorySegment.NULL), 0, Throwable.class);
            } else {
                zero = MethodHandles.dropArguments(MethodHandles.zero(returnType), 0, Throwable.class);
            }
            MethodHandle handler = MethodHandles.foldArguments(zero, log);
            // (Throwable, A...) -> R
            handler = MethodHandles.dropArguments(handler, 1, type.parameterList());
            return MethodHandles.catchException(target, Throwable.class, handler);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @SuppressWarnings("unused") // only reached through withSafetyNet's handle
    private static void logUpcallFailure(String what, Throwable thrown) {
        try {
            LOG.log(System.Logger.Level.ERROR, "an exception escaped the native callback " + what + "; returning zero to RocksDB", thrown);
        } catch (Throwable ignored) {
            // the net must not throw either: a failing logger would end the JVM the net exists to keep alive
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
