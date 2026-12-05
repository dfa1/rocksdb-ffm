package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_ingestexternalfileoptions_t`.
///
/// Controls the behavior of [RocksDBWriteOperations#ingestExternalFile(java.util.List, IngestExternalFileOptions)].
///
/// ```
/// try (var opts = IngestExternalFileOptions.newIngestExternalFileOptions().setMoveFiles(true)) {
///     db.ingestExternalFile(List.of(sstPath), opts);
/// }
/// ```
public final class IngestExternalFileOptions extends NativeObject {

    /// `rocksdb_ingestexternalfileoptions_t* rocksdb_ingestexternalfileoptions_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_ingestexternalfileoptions_destroy(rocksdb_ingestexternalfileoptions_t* opt);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_move_files(rocksdb_ingestexternalfileoptions_t* opt, unsigned char move_files);`
    private static final MethodHandle MH_SET_MOVE_FILES = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_move_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_snapshot_consistency(rocksdb_ingestexternalfileoptions_t* opt, unsigned char snapshot_consistency);`
    private static final MethodHandle MH_SET_SNAPSHOT_CONSISTENCY = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_snapshot_consistency", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_allow_global_seqno(rocksdb_ingestexternalfileoptions_t* opt, unsigned char allow_global_seqno);`
    private static final MethodHandle MH_SET_ALLOW_GLOBAL_SEQNO = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_allow_global_seqno", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_allow_blocking_flush(rocksdb_ingestexternalfileoptions_t* opt, unsigned char allow_blocking_flush);`
    private static final MethodHandle MH_SET_ALLOW_BLOCKING_FLUSH = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_allow_blocking_flush", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_ingest_behind(rocksdb_ingestexternalfileoptions_t* opt, unsigned char ingest_behind);`
    private static final MethodHandle MH_SET_INGEST_BEHIND = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_ingest_behind", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_ingestexternalfileoptions_set_fail_if_not_bottommost_level(rocksdb_ingestexternalfileoptions_t* opt, unsigned char fail_if_not_bottommost_level);`
    private static final MethodHandle MH_SET_FAIL_IF_NOT_BOTTOMMOST_LEVEL = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_fail_if_not_bottommost_level", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );

    /// Default options for [RocksDBWriteOperations#ingestExternalFile(java.util.List)]; immortal per
    /// [NativeObject#makeImmortal()]: never closed, and `close()` on it is a no-op.
    static final IngestExternalFileOptions DEFAULTS = newIngestExternalFileOptions().makeImmortal();

    private IngestExternalFileOptions(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates [IngestExternalFileOptions] with RocksDB defaults.
    ///
    /// @return a new instance; caller must close it
    public static IngestExternalFileOptions newIngestExternalFileOptions() {
        try {
            return new IngestExternalFileOptions((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("ingestexternalfileoptions create failed", t);
        }
    }

    /// If `true`, the SST files are moved rather than copied into the DB directory.
    ///
    /// @param moveFiles `true` to move files instead of copying
    /// @return `this` for chaining
    public IngestExternalFileOptions setMoveFiles(boolean moveFiles) {
        NativeFields.setBoolean(MH_SET_MOVE_FILES, ptr(), moveFiles);
        return this;
    }

    /// If `true` (default), snapshot consistency is enforced during ingest.
    ///
    /// @param snapshotConsistency `true` to enforce snapshot consistency
    /// @return `this` for chaining
    public IngestExternalFileOptions setSnapshotConsistency(boolean snapshotConsistency) {
        NativeFields.setBoolean(MH_SET_SNAPSHOT_CONSISTENCY, ptr(), snapshotConsistency);
        return this;
    }

    /// If `true` (default), allows assigning a global sequence number to ingested files.
    ///
    /// @param allowGlobalSeqno `true` to allow global sequence number assignment
    /// @return `this` for chaining
    public IngestExternalFileOptions setAllowGlobalSeqno(boolean allowGlobalSeqno) {
        NativeFields.setBoolean(MH_SET_ALLOW_GLOBAL_SEQNO, ptr(), allowGlobalSeqno);
        return this;
    }

    /// If `true` (default), allows a blocking flush before ingest if needed.
    ///
    /// @param allowBlockingFlush `true` to allow blocking flush before ingest
    /// @return `this` for chaining
    public IngestExternalFileOptions setAllowBlockingFlush(boolean allowBlockingFlush) {
        NativeFields.setBoolean(MH_SET_ALLOW_BLOCKING_FLUSH, ptr(), allowBlockingFlush);
        return this;
    }

    /// If `true`, ingest files behind existing data (at the bottommost level).
    /// Requires `allow_ingest_behind` to be set on the DB options.
    ///
    /// @param ingestBehind `true` to ingest behind existing data
    /// @return `this` for chaining
    public IngestExternalFileOptions setIngestBehind(boolean ingestBehind) {
        NativeFields.setBoolean(MH_SET_INGEST_BEHIND, ptr(), ingestBehind);
        return this;
    }

    /// If `true`, fails if the file cannot be placed at the bottommost level.
    ///
    /// @param failIfNotBottommostLevel `true` to fail when placement at bottommost level is not possible
    /// @return `this` for chaining
    public IngestExternalFileOptions setFailIfNotBottommostLevel(boolean failIfNotBottommostLevel) {
        NativeFields.setBoolean(MH_SET_FAIL_IF_NOT_BOTTOMMOST_LEVEL, ptr(), failIfNotBottommostLevel);
        return this;
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
