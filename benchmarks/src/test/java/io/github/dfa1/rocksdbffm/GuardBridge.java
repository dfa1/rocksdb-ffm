package io.github.dfa1.rocksdbffm;

import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;

/// Exposes the package-private guarded-handle builder and a database stand-in to the benchmarks, which live in
/// another package. Test-side only: nothing in `core` is widened for it.
public final class GuardBridge {

    private GuardBridge() {
    }

    /// A database whose pointer is any live segment and whose close never reaches `rocksdb_close`.
    public static final class Db extends NativeDB {
        public Db(MemorySegment ptr) {
            super(ptr);
        }

        @Override
        protected void tryClose(MemorySegment ptr) {
        }

        /// Hand-written guard, as the call sites of `RocksDBReadOperationsBindings` write it today.
        public int begin() {
            return enter();
        }

        public void end(int token) {
            exit(token);
        }
    }

    /// Any other wrapper argument.
    public static final class Ptr extends NativeObject {
        public Ptr(MemorySegment ptr) {
            super(ptr);
        }

        @Override
        protected void tryClose(MemorySegment ptr) {
        }
    }

    public static MethodHandle guard(MethodHandle downcall, Class<?>... wrappers) {
        return NativeLibrary.guard(downcall, Receiver.BASE_DB, wrappers);
    }
}
