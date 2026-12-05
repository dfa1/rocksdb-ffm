package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;

/// FFM wrapper for `rocksdb_backup_engine_options_t`.
///
/// Configure and pass to [BackupEngine#open(BackupEngineOptions, Env)].
///
/// ```
/// try (Env env = Env.defaultEnv();
///      BackupEngineOptions opts = BackupEngineOptions.create(backupDir)
///          .setShareTableFiles(true)
///          .setBackupRateLimit(MemorySize.ofMB(100));
///      BackupEngine engine = BackupEngine.open(opts, env)) {
///     engine.createNewBackup(db);
/// }
/// ```
///
/// ## Env lifecycle
///
/// A [BackupEngine] keeps a raw pointer to the [Env] given to [#setEnv(Env)] for as long as it is open. That is safe
/// because an [Env] is either the default environment, which `close()` never frees, or [Env#memEnv()], which is
/// immortal.
public final class BackupEngineOptions extends NativeObject {

    /// `rocksdb_backup_engine_options_t* rocksdb_backup_engine_options_create(const char* backup_dir);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_destroy(rocksdb_backup_engine_options_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_backup_dir(rocksdb_backup_engine_options_t* options, const char* backup_dir);`
    private static final MethodHandle MH_SET_BACKUP_DIR = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_backup_dir", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_env(rocksdb_backup_engine_options_t* options, rocksdb_env_t* env);`
    private static final MethodHandle MH_SET_ENV = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_env", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_share_table_files(rocksdb_backup_engine_options_t* options, unsigned char val);`
    private static final MethodHandle MH_SET_SHARE_TABLE_FILES = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_share_table_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_backup_engine_options_get_share_table_files(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_SHARE_TABLE_FILES = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_share_table_files", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_sync(rocksdb_backup_engine_options_t* options, unsigned char val);`
    private static final MethodHandle MH_SET_SYNC = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_sync", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_backup_engine_options_get_sync(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_SYNC = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_sync", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_destroy_old_data(rocksdb_backup_engine_options_t* options, unsigned char val);`
    private static final MethodHandle MH_SET_DESTROY_OLD_DATA = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_destroy_old_data", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_backup_engine_options_get_destroy_old_data(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_DESTROY_OLD_DATA = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_destroy_old_data", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_backup_log_files(rocksdb_backup_engine_options_t* options, unsigned char val);`
    private static final MethodHandle MH_SET_BACKUP_LOG_FILES = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_backup_log_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_backup_engine_options_get_backup_log_files(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_BACKUP_LOG_FILES = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_backup_log_files", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_backup_rate_limit(rocksdb_backup_engine_options_t* options, uint64_t limit);`
    private static final MethodHandle MH_SET_BACKUP_RATE_LIMIT = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_backup_rate_limit", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_backup_engine_options_get_backup_rate_limit(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_BACKUP_RATE_LIMIT = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_backup_rate_limit", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_restore_rate_limit(rocksdb_backup_engine_options_t* options, uint64_t limit);`
    private static final MethodHandle MH_SET_RESTORE_RATE_LIMIT = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_restore_rate_limit", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_backup_engine_options_get_restore_rate_limit(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_RESTORE_RATE_LIMIT = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_restore_rate_limit", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_max_background_operations(rocksdb_backup_engine_options_t* options, int val);`
    private static final MethodHandle MH_SET_MAX_BACKGROUND_OPERATIONS = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_max_background_operations", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_backup_engine_options_get_max_background_operations(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_MAX_BACKGROUND_OPERATIONS = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_max_background_operations", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_callback_trigger_interval_size(rocksdb_backup_engine_options_t* options, uint64_t size);`
    private static final MethodHandle MH_SET_CALLBACK_TRIGGER_INTERVAL_SIZE = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_callback_trigger_interval_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_backup_engine_options_get_callback_trigger_interval_size(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_CALLBACK_TRIGGER_INTERVAL_SIZE = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_callback_trigger_interval_size", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_max_valid_backups_to_open(rocksdb_backup_engine_options_t* options, int val);`
    private static final MethodHandle MH_SET_MAX_VALID_BACKUPS_TO_OPEN = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_max_valid_backups_to_open", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_backup_engine_options_get_max_valid_backups_to_open(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_MAX_VALID_BACKUPS_TO_OPEN = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_max_valid_backups_to_open", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_backup_engine_options_set_share_files_with_checksum_naming(rocksdb_backup_engine_options_t* options, int val);`
    private static final MethodHandle MH_SET_SHARE_FILES_WITH_CHECKSUM_NAMING = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_set_share_files_with_checksum_naming", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_backup_engine_options_get_share_files_with_checksum_naming(rocksdb_backup_engine_options_t* options);`
    private static final MethodHandle MH_GET_SHARE_FILES_WITH_CHECKSUM_NAMING = NativeLibrary.downcall(
        "rocksdb_backup_engine_options_get_share_files_with_checksum_naming", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );

    private BackupEngineOptions(MemorySegment ptr) {
        super(ptr);
    }

    /// Creates backup engine options targeting `backupDir`.
    ///
    /// @param backupDir directory where backups will be stored
    /// @return a new [BackupEngineOptions] instance
    public static BackupEngineOptions create(Path backupDir) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment dirSeg = arena.allocateFrom(backupDir.toString());
            return new BackupEngineOptions((MemorySegment) MH_CREATE.invokeExact(dirSeg));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("BackupEngineOptions.create failed", t);
        }
    }

    /// Changes the backup directory. The directory is not created automatically.
    ///
    /// @param backupDir new backup directory path
    /// @return `this` for chaining
    public BackupEngineOptions setBackupDir(Path backupDir) {
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment dirSeg = arena.allocateFrom(backupDir.toString());
            MH_SET_BACKUP_DIR.invokeExact(ptr(), dirSeg);
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setBackupDir failed", t);
        }
    }

    /// Sets the environment used for backup I/O.
    ///
    /// The [Env] is the default environment or an immortal [Env#memEnv()], so it stays valid for the lifetime of any
    /// [BackupEngine] opened with these options.
    ///
    /// @param env the environment to use for backup I/O
    /// @return `this` for chaining
    public BackupEngineOptions setEnv(Env env) {
        try {
            MH_SET_ENV.invokeExact(ptr(), env.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setEnv failed", t);
        }
    }

    /// If `true`, SST files are shared between backups (hard-linked or de-duplicated).
    /// Default: `true`.
    ///
    /// @param val `true` to enable SST sharing
    /// @return `this` for chaining
    public BackupEngineOptions setShareTableFiles(boolean val) {
        NativeFields.setBoolean(MH_SET_SHARE_TABLE_FILES, ptr(), val);
        return this;
    }

    /// Returns whether SST files are shared between backups.
    ///
    /// @return `true` if SST sharing is enabled
    public boolean isShareTableFiles() {
        return NativeFields.getBoolean(MH_GET_SHARE_TABLE_FILES, ptr());
    }

    /// If `true`, each file is synced after writing. Safer but slower. Default: `true`.
    ///
    /// @param val `true` to enable sync after each file write
    /// @return `this` for chaining
    public BackupEngineOptions setSync(boolean val) {
        NativeFields.setBoolean(MH_SET_SYNC, ptr(), val);
        return this;
    }

    /// Returns whether files are synced after writing.
    ///
    /// @return `true` if sync-after-write is enabled
    public boolean isSync() {
        return NativeFields.getBoolean(MH_GET_SYNC, ptr());
    }

    /// If `true`, existing backup data in the backup directory is deleted when the
    /// engine is opened. Default: `false`.
    ///
    /// @param val `true` to destroy existing backup data on open
    /// @return `this` for chaining
    public BackupEngineOptions setDestroyOldData(boolean val) {
        NativeFields.setBoolean(MH_SET_DESTROY_OLD_DATA, ptr(), val);
        return this;
    }

    /// Returns whether existing backup data is destroyed on engine open.
    ///
    /// @return `true` if destroy-old-data is enabled
    public boolean isDestroyOldData() {
        return NativeFields.getBoolean(MH_GET_DESTROY_OLD_DATA, ptr());
    }

    /// If `true`, WAL/log files are included in backups. Default: `true`.
    ///
    /// @param val `true` to include WAL/log files in each backup
    /// @return `this` for chaining
    public BackupEngineOptions setBackupLogFiles(boolean val) {
        NativeFields.setBoolean(MH_SET_BACKUP_LOG_FILES, ptr(), val);
        return this;
    }

    /// Returns whether WAL/log files are included in backups.
    ///
    /// @return `true` if log file backup is enabled
    public boolean isBackupLogFiles() {
        return NativeFields.getBoolean(MH_GET_BACKUP_LOG_FILES, ptr());
    }

    /// Maximum rate at which the backup engine copies files to the backup directory.
    /// `0` means unlimited. Default: `0`.
    ///
    /// @param limit maximum backup copy rate; `MemorySize.ofBytes(0)` means unlimited
    /// @return `this` for chaining
    public BackupEngineOptions setBackupRateLimit(MemorySize limit) {
        NativeFields.setMemorySize(MH_SET_BACKUP_RATE_LIMIT, ptr(), limit);
        return this;
    }

    /// Returns the maximum backup copy rate.
    ///
    /// @return the rate limit; `MemorySize.ofBytes(0)` means unlimited
    public MemorySize getBackupRateLimit() {
        return NativeFields.getMemorySize(MH_GET_BACKUP_RATE_LIMIT, ptr());
    }

    /// Maximum rate at which the backup engine copies files during a restore.
    /// `0` means unlimited. Default: `0`.
    ///
    /// @param limit maximum restore copy rate; `MemorySize.ofBytes(0)` means unlimited
    /// @return `this` for chaining
    public BackupEngineOptions setRestoreRateLimit(MemorySize limit) {
        NativeFields.setMemorySize(MH_SET_RESTORE_RATE_LIMIT, ptr(), limit);
        return this;
    }

    /// Returns the maximum restore copy rate.
    ///
    /// @return the rate limit; `MemorySize.ofBytes(0)` means unlimited
    public MemorySize getRestoreRateLimit() {
        return NativeFields.getMemorySize(MH_GET_RESTORE_RATE_LIMIT, ptr());
    }

    /// Number of background threads used for backup/restore. Default: `1`.
    ///
    /// @param val number of background threads
    /// @return `this` for chaining
    public BackupEngineOptions setMaxBackgroundOperations(int val) {
        NativeFields.setInt(MH_SET_MAX_BACKGROUND_OPERATIONS, ptr(), val);
        return this;
    }

    /// Returns the number of background threads used for backup/restore.
    ///
    /// @return number of background threads
    public int getMaxBackgroundOperations() {
        return NativeFields.getInt(MH_GET_MAX_BACKGROUND_OPERATIONS, ptr());
    }

    /// How many bytes to copy before invoking the progress callback. Default: `4 MB`.
    ///
    /// @param size bytes between progress callback invocations
    /// @return `this` for chaining
    public BackupEngineOptions setCallbackTriggerIntervalSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_CALLBACK_TRIGGER_INTERVAL_SIZE, ptr(), size);
        return this;
    }

    /// Returns the byte interval between progress callback invocations.
    ///
    /// @return the callback trigger interval size
    public MemorySize getCallbackTriggerIntervalSize() {
        return NativeFields.getMemorySize(MH_GET_CALLBACK_TRIGGER_INTERVAL_SIZE, ptr());
    }

    /// Number of the most recent backups to open on engine startup.
    /// `-1` means open all. Default: `-1`.
    ///
    /// @param val number of recent backups to open; `-1` means all
    /// @return `this` for chaining
    public BackupEngineOptions setMaxValidBackupsToOpen(int val) {
        NativeFields.setInt(MH_SET_MAX_VALID_BACKUPS_TO_OPEN, ptr(), val);
        return this;
    }

    /// Returns the maximum number of recent backups opened on engine startup.
    ///
    /// @return the limit; `-1` means all backups are opened
    public int getMaxValidBackupsToOpen() {
        return NativeFields.getInt(MH_GET_MAX_VALID_BACKUPS_TO_OPEN, ptr());
    }

    /// Naming scheme for shared SST files. See RocksDB docs for valid values.
    /// Default: `1` (kOptionalChecksumWithDbSessionId).
    ///
    /// @param val the naming scheme integer value
    /// @return `this` for chaining
    public BackupEngineOptions setShareFilesWithChecksumNaming(int val) {
        NativeFields.setInt(MH_SET_SHARE_FILES_WITH_CHECKSUM_NAMING, ptr(), val);
        return this;
    }

    /// Returns the naming scheme used for shared SST files.
    ///
    /// @return the naming scheme integer value
    public int getShareFilesWithChecksumNaming() {
        return NativeFields.getInt(MH_GET_SHARE_FILES_WITH_CHECKSUM_NAMING, ptr());
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }
}
