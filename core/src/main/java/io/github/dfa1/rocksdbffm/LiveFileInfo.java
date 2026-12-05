package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/// Lazy view over a single live SST file's metadata, indexed into its owning [LiveFiles] list.
///
/// Each accessor is a single native call that reads only its own field — nothing is read from
/// native memory until the accessor is invoked, so scanning a single field (e.g. `level()`)
/// across every file in a large database does not pay for the fields never touched. Once the
/// owning [LiveFiles] is closed, each accessor's own [NativeObject#ptr()] check on it throws
/// [IllegalStateException] — but only if that check runs before a concurrent `close()` frees the
/// underlying list; per [NativeObject]'s own documented caveat, `close()` racing a live call on
/// another thread is not synchronized against, and this class's per-field design means every
/// accessor call is its own such window instead of one at construction, so code that reads
/// several fields off one instance must not let `close()` on the owning [LiveFiles] run
/// concurrently with any of them.
///
/// Obtained from [LiveFiles#get(int)] or by iterating a [LiveFiles] instance — never
/// constructed directly.
public final class LiveFileInfo {

    /// `const char* rocksdb_livefiles_column_family_name(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_CF_NAME = NativeLibrary.downcall(
        "rocksdb_livefiles_column_family_name", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `const char* rocksdb_livefiles_name(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_NAME = NativeLibrary.downcall(
        "rocksdb_livefiles_name", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `const char* rocksdb_livefiles_directory(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_DIRECTORY = NativeLibrary.downcall(
        "rocksdb_livefiles_directory", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_livefiles_level(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_LEVEL = NativeLibrary.downcall(
        "rocksdb_livefiles_level", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `size_t rocksdb_livefiles_size(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_SIZE = NativeLibrary.downcall(
        "rocksdb_livefiles_size", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `const char* rocksdb_livefiles_smallestkey(const rocksdb_livefiles_t*, int index, size_t* size);`
    private static final MethodHandle MH_SMALLESTKEY = NativeLibrary.downcall(
        "rocksdb_livefiles_smallestkey", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `const char* rocksdb_livefiles_largestkey(const rocksdb_livefiles_t*, int index, size_t* size);`
    private static final MethodHandle MH_LARGESTKEY = NativeLibrary.downcall(
        "rocksdb_livefiles_largestkey", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `uint64_t rocksdb_livefiles_smallest_seqno(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_SMALLEST_SEQNO = NativeLibrary.downcall(
        "rocksdb_livefiles_smallest_seqno", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint64_t rocksdb_livefiles_largest_seqno(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_LARGEST_SEQNO = NativeLibrary.downcall(
        "rocksdb_livefiles_largest_seqno", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint64_t rocksdb_livefiles_entries(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_ENTRIES = NativeLibrary.downcall(
        "rocksdb_livefiles_entries", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint64_t rocksdb_livefiles_deletions(const rocksdb_livefiles_t*, int index);`
    private static final MethodHandle MH_DELETIONS = NativeLibrary.downcall(
        "rocksdb_livefiles_deletions", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );

    private final LiveFiles owner;
    private final int index;

    LiveFileInfo(LiveFiles owner, int index) {
        this.owner = owner;
        this.index = index;
    }

    /// Returns the name of the column family this file belongs to.
    ///
    /// @return the column family name
    public ColumnFamilyName columnFamilyName() {
        try {
            MemorySegment p = (MemorySegment) MH_CF_NAME.invokeExact(owner.ptr(), index);
            return ColumnFamilyName.ofBytes(NativeCalls.toBorrowedBytes(p));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("columnFamilyName failed", t);
        }
    }

    /// Returns the file's path relative to [#directory()], e.g. `000012.sst`.
    ///
    /// RocksDB reports this name with a leading slash, which is stripped here so that
    /// `directory().resolve(relativeFilename())` keeps the directory.
    ///
    /// @return the relative file path
    public Path relativeFilename() {
        try {
            MemorySegment p = (MemorySegment) MH_NAME.invokeExact(owner.ptr(), index);
            String name = NativeCalls.toBorrowedJavaString(p);
            int start = 0;
            while (start < name.length() && name.charAt(start) == '/') {
                start++;
            }
            return Path.of(name.substring(start));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("relativeFilename failed", t);
        }
    }

    /// Returns the directory containing this file.
    ///
    /// @return the containing directory
    public Path directory() {
        try {
            MemorySegment p = (MemorySegment) MH_DIRECTORY.invokeExact(owner.ptr(), index);
            return Path.of(NativeCalls.toBorrowedJavaString(p));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("directory failed", t);
        }
    }

    /// Returns the path of this file: [#directory()] resolved against [#relativeFilename()].
    ///
    /// @return the path of the file
    public Path path() {
        return directory().resolve(relativeFilename());
    }

    /// Returns the LSM level this file resides at.
    ///
    /// @return the LSM level
    public int level() {
        try {
            return (int) MH_LEVEL.invokeExact(owner.ptr(), index);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("level failed", t);
        }
    }

    /// Returns the file size on disk.
    ///
    /// @return the file size
    public MemorySize size() {
        try {
            return MemorySize.ofBytes((long) MH_SIZE.invokeExact(owner.ptr(), index));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("size failed", t);
        }
    }

    /// Returns the smallest user key stored in this file.
    ///
    /// @return the smallest key
    public byte[] smallestKey() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sizeOut = arena.allocate(NativeCalls.SIZE_T);
            MemorySegment p = (MemorySegment) MH_SMALLESTKEY.invokeExact(owner.ptr(), index, sizeOut);
            return NativeCalls.toByteArray(p, sizeOut.get(NativeCalls.SIZE_T, 0));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("smallestKey failed", t);
        }
    }

    /// Returns the largest user key stored in this file.
    ///
    /// @return the largest key
    public byte[] largestKey() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sizeOut = arena.allocate(NativeCalls.SIZE_T);
            MemorySegment p = (MemorySegment) MH_LARGESTKEY.invokeExact(owner.ptr(), index, sizeOut);
            return NativeCalls.toByteArray(p, sizeOut.get(NativeCalls.SIZE_T, 0));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("largestKey failed", t);
        }
    }

    /// Returns the smallest sequence number of any key in this file.
    ///
    /// @return the smallest sequence number
    public SequenceNumber smallestSequenceNumber() {
        try {
            return SequenceNumber.of((long) MH_SMALLEST_SEQNO.invokeExact(owner.ptr(), index));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("smallestSequenceNumber failed", t);
        }
    }

    /// Returns the largest sequence number of any key in this file.
    ///
    /// @return the largest sequence number
    public SequenceNumber largestSequenceNumber() {
        try {
            return SequenceNumber.of((long) MH_LARGEST_SEQNO.invokeExact(owner.ptr(), index));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("largestSequenceNumber failed", t);
        }
    }

    /// Returns the total number of entries in this file, including deletion markers.
    ///
    /// @return the number of entries
    public long numberOfEntries() {
        try {
            return (long) MH_ENTRIES.invokeExact(owner.ptr(), index);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("numberOfEntries failed", t);
        }
    }

    /// Returns the number of entries in this file that are deletion markers.
    ///
    /// @return the number of deletion markers
    public long numberOfDeletions() {
        try {
            return (long) MH_DELETIONS.invokeExact(owner.ptr(), index);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("numberOfDeletions failed", t);
        }
    }
}
