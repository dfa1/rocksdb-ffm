package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.util.Optional;

/// The `rocksdb_ffm_*` functions of `native/ffm`: C functions `rocksdb/c.h` lacks, compiled into the bundled
/// `librocksdb` as a RocksDB plugin. Each one is optional, so a library built without the plugin still works.
final class FfmPlugin {

    private FfmPlugin() {
        // no instances
    }

    /// Returns the version of the loaded RocksDB, e.g. `11.14.0`.
    ///
    /// @return the version, or empty if the library was built without the plugin
    static Optional<String> versionString() {
        if (!NativeLibrary.exports("rocksdb_ffm_version_string")) {
            return Optional.empty();
        }
        return Optional.of(VersionString.get());
    }

    /// Initialized only once the symbol is known to exist: a missing one fails class initialization.
    private static final class VersionString {

        /// `const char* rocksdb_ffm_version_string(void);`
        private static final MethodHandle MH_VERSION_STRING = NativeLibrary.downcall(
                "rocksdb_ffm_version_string", FunctionDescriptor.of(ValueLayout.ADDRESS)
        );

        private static String get() {
            try {
                return NativeCalls.toBorrowedJavaString((MemorySegment) MH_VERSION_STRING.invokeExact());
            } catch (Throwable t) {
                throw NativeCalls.wrapInvokeFailure("versionString failed", t);
            }
        }
    }
}
