package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// Read-only view of a memtable that just became immutable, passed to
/// [EventNotifier#onMemTableSealed(MemTableInfo)].
///
/// Wraps a `const rocksdb_memtableinfo_t*` owned by RocksDB for the duration of the callback
/// only: every accessor reads through that pointer on demand, so an instance must never be
/// retained or used after the callback method returns.
public final class MemTableInfo {

    /// `const char* rocksdb_memtableinfo_cf_name(const rocksdb_memtableinfo_t*, size_t* size);`
    private static final MethodHandle MH_CF_NAME = NativeLibrary.downcall(
        "rocksdb_memtableinfo_cf_name", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );

    /// `uint64_t rocksdb_memtableinfo_first_seqno(const rocksdb_memtableinfo_t*);`
    private static final MethodHandle MH_FIRST_SEQNO = NativeLibrary.downcall(
        "rocksdb_memtableinfo_first_seqno", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );

    /// `uint64_t rocksdb_memtableinfo_earliest_seqno(const rocksdb_memtableinfo_t*);`
    private static final MethodHandle MH_EARLIEST_SEQNO = NativeLibrary.downcall(
        "rocksdb_memtableinfo_earliest_seqno", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );

    /// `uint64_t rocksdb_memtableinfo_num_entries(const rocksdb_memtableinfo_t*);`
    private static final MethodHandle MH_NUM_ENTRIES = NativeLibrary.downcall(
        "rocksdb_memtableinfo_num_entries", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );

    /// `uint64_t rocksdb_memtableinfo_num_deletes(const rocksdb_memtableinfo_t*);`
    private static final MethodHandle MH_NUM_DELETES = NativeLibrary.downcall(
        "rocksdb_memtableinfo_num_deletes", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );

    /// `const char* rocksdb_memtableinfo_newest_udt(const rocksdb_memtableinfo_t*, size_t* size);`
    private static final MethodHandle MH_NEWEST_UDT = NativeLibrary.downcall(
        "rocksdb_memtableinfo_newest_udt", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );

    private final MemorySegment ptr;

    MemTableInfo(MemorySegment ptr) {
        this.ptr = ptr;
    }

    /// Returns the name of the column family the sealed memtable belonged to.
    ///
    /// @return the column family name
    public ColumnFamilyName columnFamilyName() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sizeHolder = arena.allocate(NativeCalls.SIZE_T);
            MemorySegment namePtr = (MemorySegment) MH_CF_NAME.invokeExact(ptr, sizeHolder);
            return ColumnFamilyName.ofBytes(NativeCalls.toByteArray(namePtr, sizeHolder.get(NativeCalls.SIZE_T, 0)));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("MemTableInfo.columnFamilyName failed", t);
        }
    }

    /// Returns the sequence number of the first entry written to this memtable.
    ///
    /// @return the first sequence number
    public SequenceNumber firstSequenceNumber() {
        return SequenceNumber.of(NativeFields.getLong(MH_FIRST_SEQNO, ptr));
    }

    /// Returns the earliest sequence number still readable through this memtable, accounting for
    /// any snapshots that keep older entries alive.
    ///
    /// @return the earliest sequence number
    public SequenceNumber earliestSequenceNumber() {
        return SequenceNumber.of(NativeFields.getLong(MH_EARLIEST_SEQNO, ptr));
    }

    /// Returns the total number of entries (puts, merges, and deletes) in this memtable.
    ///
    /// @return the number of entries
    public long numEntries() {
        return NativeFields.getLong(MH_NUM_ENTRIES, ptr);
    }

    /// Returns the number of delete entries in this memtable.
    ///
    /// @return the number of deletes
    public long numDeletes() {
        return NativeFields.getLong(MH_NUM_DELETES, ptr);
    }

    /// Returns the newest user-defined timestamp stored in this memtable, if user-defined
    /// timestamps are enabled for this column family.
    ///
    /// @return the newest user-defined timestamp, as raw bytes; empty if none
    public byte[] newestUserDefinedTimestamp() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sizeHolder = arena.allocate(NativeCalls.SIZE_T);
            MemorySegment udtPtr = (MemorySegment) MH_NEWEST_UDT.invokeExact(ptr, sizeHolder);
            return NativeCalls.toByteArray(udtPtr, sizeHolder.get(NativeCalls.SIZE_T, 0));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("MemTableInfo.newestUserDefinedTimestamp failed", t);
        }
    }
}
