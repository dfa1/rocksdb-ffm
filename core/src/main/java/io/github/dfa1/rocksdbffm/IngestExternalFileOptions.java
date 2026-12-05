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
    /// `void rocksdb_ingestexternalfileoptions_set_reject_too_old_file(rocksdb_ingestexternalfileoptions_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_REJECT_TOO_OLD_FILE = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_set_reject_too_old_file", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_ingestexternalfileoptions_get_reject_too_old_file(rocksdb_ingestexternalfileoptions_t* opt);`
    private static final MethodHandle MH_GET_REJECT_TOO_OLD_FILE = NativeLibrary.downcall(
        "rocksdb_ingestexternalfileoptions_get_reject_too_old_file", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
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

    /// If `true`, ingestion fails (and no files are ingested) if any file is already too old
    /// for the column family to keep without recompaction or deletion.
    ///
    /// For leveled or universal compaction, a file is too old if its age (from the file's
    /// recorded creation time) exceeds the effective `periodic_compaction_seconds`; for FIFO
    /// compaction, if the age of its newest data exceeds `ttl`. Nothing is rejected when the
    /// applicable threshold is `0` (disabled) or the file has no recorded creation time.
    /// Default: `false`.
    ///
    /// @param rejectTooOldFile `true` to reject files that are already too old
    /// @return `this` for chaining
    public IngestExternalFileOptions setRejectTooOldFile(boolean rejectTooOldFile) {
        NativeFields.setBoolean(MH_SET_REJECT_TOO_OLD_FILE, ptr(), rejectTooOldFile);
        return this;
    }

    /// Returns whether ingestion rejects files that are already too old for the column family.
    ///
    /// @return `true` if too-old files are rejected during ingestion
    public boolean isRejectTooOldFile() {
        return NativeFields.getBoolean(MH_GET_REJECT_TOO_OLD_FILE, ptr());
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
