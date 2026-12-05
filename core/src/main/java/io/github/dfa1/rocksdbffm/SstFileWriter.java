package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteBuffer;
import java.nio.file.Path;

/// FFM wrapper for `rocksdb_sstfilewriter_t`.
///
/// Writes key-value pairs in sorted order into an SST file on disk, which can
/// then be ingested into a live database via [RocksDBWriteOperations#ingestExternalFile(java.util.List, IngestExternalFileOptions)].
///
/// Keys must be written in strictly ascending order (bytewise by default).
///
/// ```
/// Path sstPath = dir.resolve("data.sst");
/// try (var opts = Options.newOptions();
///      var writer = SstFileWriter.newSstFileWriter(opts)) {
///     writer.open(sstPath);
///     writer.put("aaa".getBytes(), "val1".getBytes());
///     writer.put("bbb".getBytes(), "val2".getBytes());
///     writer.finish();
/// }
/// db.ingestExternalFile(List.of(sstPath));
/// ```
public final class SstFileWriter extends NativeObjectChild {

    /// `rocksdb_sstfilewriter_t* rocksdb_sstfilewriter_create(const rocksdb_envoptions_t* env, const rocksdb_options_t* io_options);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_create", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_destroy(rocksdb_sstfilewriter_t* writer);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_open(rocksdb_sstfilewriter_t* writer, const char* name, char** errptr);`
    private static final MethodHandle MH_OPEN = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_open", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_put(rocksdb_sstfilewriter_t* writer, const char* key, size_t keylen, const char* val, size_t vallen, char** errptr);`
    private static final MethodHandle MH_PUT = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_put", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_delete(rocksdb_sstfilewriter_t* writer, const char* key, size_t keylen, char** errptr);`
    private static final MethodHandle MH_DELETE = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_delete", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_delete_range(rocksdb_sstfilewriter_t* writer, const char* begin_key, size_t begin_keylen, const char* end_key, size_t end_keylen, char** errptr);`
    private static final MethodHandle MH_DELETE_RANGE = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_delete_range", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_finish(rocksdb_sstfilewriter_t* writer, char** errptr);`
    private static final MethodHandle MH_FINISH = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_finish", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_sstfilewriter_file_size(rocksdb_sstfilewriter_t* writer, uint64_t* file_size);`
    private static final MethodHandle MH_FILE_SIZE = NativeLibrary.downcall(
        "rocksdb_sstfilewriter_file_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );

    private SstFileWriter(EnvOptions envOptions, MemorySegment ptr) {
        super(ptr);
        // The options this writer was created with, whose rate limiter the native writer's copy points at.
        childOf(envOptions);
    }

    /// Creates an SST file writer using the given DB options (comparator, compression, etc.)
    /// and default file-I/O behavior.
    ///
    /// @param options DB options that control comparator and compression for the SST file
    /// @return a new [SstFileWriter]; caller must close it
    public static SstFileWriter newSstFileWriter(Options options) {
        return newSstFileWriter(options, EnvOptions.DEFAULTS);
    }

    /// Creates an SST file writer using the given DB options (comparator, compression, etc.)
    /// and file-I/O behavior. RocksDB copies `envOptions` internally, but the copy still points at their rate
    /// limiter: closing `envOptions` closes this writer first, and a closed writer throws
    /// [IllegalStateException].
    ///
    /// @param options    DB options that control comparator and compression for the SST file
    /// @param envOptions low-level file-I/O behavior (mmap/direct I/O, sync cadence, ...)
    /// @return a new [SstFileWriter]; caller must close it
    public static SstFileWriter newSstFileWriter(Options options, EnvOptions envOptions) {
        try {
            return new SstFileWriter(envOptions, (MemorySegment) MH_CREATE.invokeExact(envOptions.ptr(), options.ptr()));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter create failed", t);
        }
    }

    /// Opens a new SST file at the given path for writing.
    /// Call [#finish()] to finalize the file before ingesting.
    ///
    /// @param path destination path for the SST file
    public void open(Path path) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment pathSeg = arena.allocateFrom(path.toString());
            MH_OPEN.invokeExact(ptr(), pathSeg, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter open failed", t);
        }
    }

    /// Appends a put entry. Keys must be added in strictly ascending order.
    ///
    /// @param key   key bytes
    /// @param value value bytes
    public void put(byte[] key, byte[] value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment keyNative = NativeCalls.toNative(arena, key);
            MemorySegment valNative = NativeCalls.toNative(arena, value);
            MH_PUT.invokeExact(ptr(),
                    keyNative, (long) key.length,
                    valNative, (long) value.length,
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter put failed", t);
        }
    }

    /// Zero-copy [MemorySegment] overload of [#put(byte\[\], byte\[\])].
    ///
    /// @param key   native segment containing the key
    /// @param value native segment containing the value
    public void put(MemorySegment key, MemorySegment value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(ptr(),
                    key, key.byteSize(),
                    value, value.byteSize(),
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter put failed", t);
        }
    }

    /// Zero-copy [ByteBuffer] overload of [#put(byte\[\], byte\[\])].
    ///
    /// @param key   direct [ByteBuffer] containing the key
    /// @param value direct [ByteBuffer] containing the value
    public void put(ByteBuffer key, ByteBuffer value) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_PUT.invokeExact(ptr(),
                    MemorySegment.ofBuffer(key), (long) key.remaining(),
                    MemorySegment.ofBuffer(value), (long) value.remaining(),
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter put failed", t);
        }
    }

    /// Appends a delete tombstone entry. Keys must be added in strictly ascending order.
    ///
    /// @param key key bytes to delete
    public void delete(byte[] key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment keyNative = NativeCalls.toNative(arena, key);
            MH_DELETE.invokeExact(ptr(), keyNative, (long) key.length, err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter delete failed", t);
        }
    }

    /// Zero-copy [MemorySegment] overload of [#delete(byte\[\])].
    ///
    /// @param key native segment containing the key to delete
    public void delete(MemorySegment key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(ptr(), key, key.byteSize(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter delete failed", t);
        }
    }

    /// Zero-copy [ByteBuffer] overload of [#delete(byte\[\])].
    ///
    /// @param key direct [ByteBuffer] containing the key to delete
    public void delete(ByteBuffer key) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE.invokeExact(ptr(), MemorySegment.ofBuffer(key), (long) key.remaining(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter delete failed", t);
        }
    }

    /// Appends a delete-range tombstone covering `[beginKey, endKey)`.
    /// Keys must be added in strictly ascending order.
    ///
    /// @param beginKey inclusive start of the deleted range
    /// @param endKey   exclusive end of the deleted range
    public void deleteRange(byte[] beginKey, byte[] endKey) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MemorySegment beginNative = NativeCalls.toNative(arena, beginKey);
            MemorySegment endNative = NativeCalls.toNative(arena, endKey);
            MH_DELETE_RANGE.invokeExact(ptr(),
                    beginNative, (long) beginKey.length,
                    endNative, (long) endKey.length,
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter deleteRange failed", t);
        }
    }

    /// Zero-copy [ByteBuffer] overload of [#deleteRange(byte\[\], byte\[\])].
    ///
    /// @param beginKey direct [ByteBuffer] with the inclusive start of the deleted range
    /// @param endKey   direct [ByteBuffer] with the exclusive end of the deleted range
    public void deleteRange(ByteBuffer beginKey, ByteBuffer endKey) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_RANGE.invokeExact(ptr(),
                    MemorySegment.ofBuffer(beginKey), (long) beginKey.remaining(),
                    MemorySegment.ofBuffer(endKey), (long) endKey.remaining(),
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter deleteRange failed", t);
        }
    }

    /// Zero-copy [MemorySegment] overload of [#deleteRange(byte\[\], byte\[\])].
    ///
    /// @param beginKey native segment with the inclusive start of the deleted range
    /// @param endKey   native segment with the exclusive end of the deleted range
    public void deleteRange(MemorySegment beginKey, MemorySegment endKey) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_DELETE_RANGE.invokeExact(ptr(),
                    beginKey, beginKey.byteSize(),
                    endKey, endKey.byteSize(),
                    err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter deleteRange failed", t);
        }
    }

    /// Finalizes the SST file. Must be called after all entries have been written.
    /// The file is now ready for ingestion via [RocksDBWriteOperations#ingestExternalFile(java.util.List, IngestExternalFileOptions)].
    public void finish() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_FINISH.invokeExact(ptr(), err);
            NativeCalls.checkError(err);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter finish failed", t);
        }
    }

    /// Returns the size of the current (or most recently finished) SST file.
    ///
    /// @return SST file size
    public MemorySize fileSize() {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment sizeSeg = arena.allocate(ValueLayout.JAVA_LONG);
            MH_FILE_SIZE.invokeExact(ptr(), sizeSeg);
            return MemorySize.ofBytes(sizeSeg.get(ValueLayout.JAVA_LONG, 0));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("sstfilewriter fileSize failed", t);
        }
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
