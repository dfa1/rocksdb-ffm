package io.github.dfa1.rocksdbffm;

import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/// FFM wrapper for `rocksdb_import_column_family_options_t`.
///
/// Controls the behavior of RocksDB's `CreateColumnFamilyWithImport` operation.
///
/// ```
/// try (var opts = ImportColumnFamilyOptions.newImportColumnFamilyOptions()
///         .setMoveFiles(true)
///         .setRejectTooOldFile(true)) {
///     // pass opts to column family import
/// }
/// ```
public final class ImportColumnFamilyOptions extends NativeObject {

    /// `rocksdb_import_column_family_options_t* rocksdb_import_column_family_options_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_import_column_family_options_destroy(rocksdb_import_column_family_options_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_import_column_family_options_set_move_files(rocksdb_import_column_family_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_MOVE_FILES = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_set_move_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_import_column_family_options_get_move_files(rocksdb_import_column_family_options_t* opt);`
    private static final MethodHandle MH_GET_MOVE_FILES = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_get_move_files", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_import_column_family_options_set_reject_too_old_file(rocksdb_import_column_family_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_REJECT_TOO_OLD_FILE = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_set_reject_too_old_file", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_import_column_family_options_get_reject_too_old_file(rocksdb_import_column_family_options_t* opt);`
    private static final MethodHandle MH_GET_REJECT_TOO_OLD_FILE = NativeLibrary.downcall(
        "rocksdb_import_column_family_options_get_reject_too_old_file", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );

    private ImportColumnFamilyOptions(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates [ImportColumnFamilyOptions] with RocksDB defaults.
    ///
    /// @return a new instance; caller must close it
    public static ImportColumnFamilyOptions newImportColumnFamilyOptions() {
        try {
            return new ImportColumnFamilyOptions((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("importcolumnfamilyoptions create failed", t);
        }
    }

    /// If `true`, the imported SST files are moved instead of copied into the DB directory.
    /// Default: `false`.
    ///
    /// @param moveFiles `true` to move files instead of copying
    /// @return `this` for chaining
    public ImportColumnFamilyOptions setMoveFiles(boolean moveFiles) {
        NativeFields.setBoolean(MH_SET_MOVE_FILES, ptr(), moveFiles);
        return this;
    }

    /// Returns whether imported SST files are moved instead of copied.
    ///
    /// @return `true` if files are moved rather than copied
    public boolean isMoveFiles() {
        return NativeFields.getBoolean(MH_GET_MOVE_FILES, ptr());
    }

    /// If `true`, import fails if any file is already too old for the column family to keep
    /// without recompaction or deletion, using the `file_creation_time` from the import
    /// metadata (or from the file itself if the metadata does not record one).
    /// Default: `false`.
    ///
    /// @param rejectTooOldFile `true` to reject files that are already too old
    /// @return `this` for chaining
    public ImportColumnFamilyOptions setRejectTooOldFile(boolean rejectTooOldFile) {
        NativeFields.setBoolean(MH_SET_REJECT_TOO_OLD_FILE, ptr(), rejectTooOldFile);
        return this;
    }

    /// Returns whether column family import rejects files that are already too old.
    ///
    /// @return `true` if too-old files are rejected during import
    public boolean isRejectTooOldFile() {
        return NativeFields.getBoolean(MH_GET_REJECT_TOO_OLD_FILE, ptr());
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
