package io.github.dfa1.rocksdbffm;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

/// FFM wrapper for `rocksdb_options_t`.
///
/// Usage:
///
/// ```
/// try (Options opts = Options.newOptions().setCreateIfMissing(true)) {
///     RocksDB db = RocksDB.openReadWrite(path, opts);
/// }
/// ```
///
/// Note: the Options object must remain open until after RocksDB.openReadWrite() returns;
/// it can be closed immediately after that call.
public final class Options extends NativeObject {

    private static final System.Logger LOG = System.getLogger(Options.class.getName());

    /// `rocksdb_options_t* rocksdb_options_create(void);`
    private static final MethodHandle MH_CREATE = NativeLibrary.downcall(
        "rocksdb_options_create", FunctionDescriptor.of(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_destroy(rocksdb_options_t*);`
    private static final MethodHandle MH_DESTROY = NativeLibrary.downcall(
        "rocksdb_options_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `rocksdb_options_t* rocksdb_options_create_copy(rocksdb_options_t*);`
    private static final MethodHandle MH_CREATE_COPY = NativeLibrary.downcall(
        "rocksdb_options_create_copy", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_get_options_from_string(const rocksdb_options_t* base_options, const char* opts_str, rocksdb_options_t* new_options, char** errptr);`
    private static final MethodHandle MH_GET_OPTIONS_FROM_STRING = NativeLibrary.downcall(
        "rocksdb_get_options_from_string", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_create_if_missing(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_CREATE_IF_MISSING = NativeLibrary.downcall(
        "rocksdb_options_set_create_if_missing", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_create_if_missing(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_CREATE_IF_MISSING = NativeLibrary.downcall(
        "rocksdb_options_get_create_if_missing", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_ttl(rocksdb_options_t*, uint64_t);`
    private static final MethodHandle MH_SET_TTL = NativeLibrary.downcall(
        "rocksdb_options_set_ttl", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_ttl(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_TTL = NativeLibrary.downcall(
        "rocksdb_options_get_ttl", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_periodic_compaction_seconds(rocksdb_options_t*, uint64_t);`
    private static final MethodHandle MH_SET_PERIODIC_COMPACTION_SECONDS = NativeLibrary.downcall(
        "rocksdb_options_set_periodic_compaction_seconds", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_periodic_compaction_seconds(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_PERIODIC_COMPACTION_SECONDS = NativeLibrary.downcall(
        "rocksdb_options_get_periodic_compaction_seconds", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_successive_merges(rocksdb_options_t*, size_t);`
    private static final MethodHandle MH_SET_MAX_SUCCESSIVE_MERGES = NativeLibrary.downcall(
        "rocksdb_options_set_max_successive_merges", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `size_t rocksdb_options_get_max_successive_merges(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_SUCCESSIVE_MERGES = NativeLibrary.downcall(
        "rocksdb_options_get_max_successive_merges", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_strict_max_successive_merges(rocksdb_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_STRICT_MAX_SUCCESSIVE_MERGES = NativeLibrary.downcall(
        "rocksdb_options_set_strict_max_successive_merges", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_strict_max_successive_merges(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_STRICT_MAX_SUCCESSIVE_MERGES = NativeLibrary.downcall(
        "rocksdb_options_get_strict_max_successive_merges", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_block_based_table_factory(rocksdb_options_t* opt, rocksdb_block_based_table_options_t* table_options);`
    private static final MethodHandle MH_SET_BLOCK_BASED_TABLE_FACTORY = NativeLibrary.downcall(
        "rocksdb_options_set_block_based_table_factory", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_cuckoo_table_factory(rocksdb_options_t* opt, rocksdb_cuckoo_table_options_t* table_options);`
    private static final MethodHandle MH_SET_CUCKOO_TABLE_FACTORY = NativeLibrary.downcall(
        "rocksdb_options_set_cuckoo_table_factory", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_plain_table_factory(rocksdb_options_t*, uint32_t, int, double, size_t, size_t, char, unsigned char, unsigned char);`
    private static final MethodHandle MH_SET_PLAIN_TABLE_FACTORY = NativeLibrary.downcall(
        "rocksdb_options_set_plain_table_factory", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT, ValueLayout.JAVA_DOUBLE, NativeCalls.SIZE_T, NativeCalls.SIZE_T, ValueLayout.JAVA_BYTE, ValueLayout.JAVA_BYTE, ValueLayout.JAVA_BYTE)
    );
    /// `void rocksdb_options_enable_statistics(rocksdb_options_t*);`
    private static final MethodHandle MH_ENABLE_STATISTICS = NativeLibrary.downcall(
        "rocksdb_options_enable_statistics", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_statistics_level(rocksdb_options_t*, int level);`
    private static final MethodHandle MH_SET_STATISTICS_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_set_statistics_level", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_statistics_level(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_STATISTICS_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_get_statistics_level", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `char* rocksdb_options_statistics_get_string(rocksdb_options_t* opt);`
    private static final MethodHandle MH_STATISTICS_GET_STRING = NativeLibrary.downcall(
        "rocksdb_options_statistics_get_string", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `uint64_t rocksdb_options_statistics_get_ticker_count(rocksdb_options_t* opt, uint32_t ticker_type);`
    private static final MethodHandle MH_STATISTICS_GET_TICKER_COUNT = NativeLibrary.downcall(
        "rocksdb_options_statistics_get_ticker_count", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `void rocksdb_options_statistics_get_histogram_data(rocksdb_options_t* opt, uint32_t histogram_type, rocksdb_statistics_histogram_data_t* const data);`
    private static final MethodHandle MH_STATISTICS_GET_HISTOGRAM_DATA = NativeLibrary.downcall(
        "rocksdb_options_statistics_get_histogram_data", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_compression(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_COMPRESSION = NativeLibrary.downcall(
        "rocksdb_options_set_compression", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_compression(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_COMPRESSION = NativeLibrary.downcall(
        "rocksdb_options_get_compression", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_compaction_style(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_COMPACTION_STYLE = NativeLibrary.downcall(
        "rocksdb_options_set_compaction_style", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_compaction_style(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_COMPACTION_STYLE = NativeLibrary.downcall(
        "rocksdb_options_get_compaction_style", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_fifo_compaction_options(rocksdb_options_t* opt, rocksdb_fifo_compaction_options_t* fifo);`
    private static final MethodHandle MH_SET_FIFO_COMPACTION_OPTIONS = NativeLibrary.downcall(
        "rocksdb_options_set_fifo_compaction_options", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_universal_compaction_options(rocksdb_options_t*, rocksdb_universal_compaction_options_t*);`
    private static final MethodHandle MH_SET_UNIVERSAL_COMPACTION_OPTIONS = NativeLibrary.downcall(
        "rocksdb_options_set_universal_compaction_options", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_enable_blob_files(rocksdb_options_t* opt, unsigned char val);`
    private static final MethodHandle MH_SET_ENABLE_BLOB_FILES = NativeLibrary.downcall(
        "rocksdb_options_set_enable_blob_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_enable_blob_files(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_ENABLE_BLOB_FILES = NativeLibrary.downcall(
        "rocksdb_options_get_enable_blob_files", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_min_blob_size(rocksdb_options_t* opt, uint64_t val);`
    private static final MethodHandle MH_SET_MIN_BLOB_SIZE = NativeLibrary.downcall(
        "rocksdb_options_set_min_blob_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_min_blob_size(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_MIN_BLOB_SIZE = NativeLibrary.downcall(
        "rocksdb_options_get_min_blob_size", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_file_size(rocksdb_options_t* opt, uint64_t val);`
    private static final MethodHandle MH_SET_BLOB_FILE_SIZE = NativeLibrary.downcall(
        "rocksdb_options_set_blob_file_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_blob_file_size(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_FILE_SIZE = NativeLibrary.downcall(
        "rocksdb_options_get_blob_file_size", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_compression_type(rocksdb_options_t* opt, int val);`
    private static final MethodHandle MH_SET_BLOB_COMPRESSION_TYPE = NativeLibrary.downcall(
        "rocksdb_options_set_blob_compression_type", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_blob_compression_type(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_COMPRESSION_TYPE = NativeLibrary.downcall(
        "rocksdb_options_get_blob_compression_type", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_enable_blob_gc(rocksdb_options_t* opt, unsigned char val);`
    private static final MethodHandle MH_SET_ENABLE_BLOB_GC = NativeLibrary.downcall(
        "rocksdb_options_set_enable_blob_gc", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_enable_blob_gc(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_ENABLE_BLOB_GC = NativeLibrary.downcall(
        "rocksdb_options_get_enable_blob_gc", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_gc_age_cutoff(rocksdb_options_t* opt, double val);`
    private static final MethodHandle MH_SET_BLOB_GC_AGE_CUTOFF = NativeLibrary.downcall(
        "rocksdb_options_set_blob_gc_age_cutoff", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_DOUBLE)
    );
    /// `double rocksdb_options_get_blob_gc_age_cutoff(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_GC_AGE_CUTOFF = NativeLibrary.downcall(
        "rocksdb_options_get_blob_gc_age_cutoff", FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_gc_force_threshold(rocksdb_options_t* opt, double val);`
    private static final MethodHandle MH_SET_BLOB_GC_FORCE_THRESHOLD = NativeLibrary.downcall(
        "rocksdb_options_set_blob_gc_force_threshold", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_DOUBLE)
    );
    /// `double rocksdb_options_get_blob_gc_force_threshold(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_GC_FORCE_THRESHOLD = NativeLibrary.downcall(
        "rocksdb_options_get_blob_gc_force_threshold", FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_compaction_readahead_size(rocksdb_options_t* opt, uint64_t val);`
    private static final MethodHandle MH_SET_BLOB_COMPACTION_READAHEAD_SIZE = NativeLibrary.downcall(
        "rocksdb_options_set_blob_compaction_readahead_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_blob_compaction_readahead_size(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_COMPACTION_READAHEAD_SIZE = NativeLibrary.downcall(
        "rocksdb_options_get_blob_compaction_readahead_size", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_file_starting_level(rocksdb_options_t* opt, int val);`
    private static final MethodHandle MH_SET_BLOB_FILE_STARTING_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_set_blob_file_starting_level", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_blob_file_starting_level(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_BLOB_FILE_STARTING_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_get_blob_file_starting_level", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_blob_cache(rocksdb_options_t* opt, rocksdb_cache_t* blob_cache);`
    private static final MethodHandle MH_SET_BLOB_CACHE = NativeLibrary.downcall(
        "rocksdb_options_set_blob_cache", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_prepopulate_blob_cache(rocksdb_options_t* opt, int val);`
    private static final MethodHandle MH_SET_PREPOPULATE_BLOB_CACHE = NativeLibrary.downcall(
        "rocksdb_options_set_prepopulate_blob_cache", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_prepopulate_blob_cache(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_PREPOPULATE_BLOB_CACHE = NativeLibrary.downcall(
        "rocksdb_options_get_prepopulate_blob_cache", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_info_log(rocksdb_options_t*, rocksdb_logger_t*);`
    private static final MethodHandle MH_SET_INFO_LOG = NativeLibrary.downcall(
        "rocksdb_options_set_info_log", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_info_log_level(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_INFO_LOG_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_set_info_log_level", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_info_log_level(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_INFO_LOG_LEVEL = NativeLibrary.downcall(
        "rocksdb_options_get_info_log_level", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_ratelimiter(rocksdb_options_t* opt, rocksdb_ratelimiter_t* limiter);`
    private static final MethodHandle MH_SET_RATELIMITER = NativeLibrary.downcall(
        "rocksdb_options_set_ratelimiter", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_write_buffer_manager(rocksdb_options_t* opt, rocksdb_write_buffer_manager_t* wbm);`
    private static final MethodHandle MH_SET_WRITE_BUFFER_MANAGER = NativeLibrary.downcall(
        "rocksdb_options_set_write_buffer_manager", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_env(rocksdb_options_t*, rocksdb_env_t*);`
    private static final MethodHandle MH_SET_ENV = NativeLibrary.downcall(
        "rocksdb_options_set_env", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_sst_file_manager(rocksdb_options_t* opt, rocksdb_sst_file_manager_t* sfm);`
    private static final MethodHandle MH_SET_SST_FILE_MANAGER = NativeLibrary.downcall(
        "rocksdb_options_set_sst_file_manager", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_sst_partitioner_factory(rocksdb_options_t*, rocksdb_sst_partitioner_factory_t*);`
    private static final MethodHandle MH_SET_SST_PARTITIONER_FACTORY = NativeLibrary.downcall(
        "rocksdb_options_set_sst_partitioner_factory", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_prefix_extractor(rocksdb_options_t*, rocksdb_slicetransform_t*);`
    private static final MethodHandle MH_SET_FILE_CHECKSUM_GEN_FACTORY = NativeLibrary.downcall(
        "rocksdb_options_set_file_checksum_gen_factory", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_file_checksum_gen_factory(rocksdb_options_t*, rocksdb_file_checksum_gen_factory_t*);`
    private static final MethodHandle MH_SET_PREFIX_EXTRACTOR = NativeLibrary.downcall(
        "rocksdb_options_set_prefix_extractor", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS)
    );
    /// `rocksdb_dbpath_t* rocksdb_dbpath_create(const char* path, uint64_t target_size);`
    private static final MethodHandle MH_DBPATH_CREATE = NativeLibrary.downcall(
        "rocksdb_dbpath_create", FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `void rocksdb_dbpath_destroy(rocksdb_dbpath_t*);`
    private static final MethodHandle MH_DBPATH_DESTROY = NativeLibrary.downcall(
        "rocksdb_dbpath_destroy", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_db_paths(rocksdb_options_t*, const rocksdb_dbpath_t** path_values, size_t num_paths);`
    private static final MethodHandle MH_SET_DB_PATHS = NativeLibrary.downcall(
        "rocksdb_options_set_db_paths", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_options_set_cf_paths(rocksdb_options_t*, const rocksdb_dbpath_t** path_values, size_t num_paths);`
    private static final MethodHandle MH_SET_CF_PATHS = NativeLibrary.downcall(
        "rocksdb_options_set_cf_paths", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_options_set_metadata_write_temperature(rocksdb_options_t* opt, int v);`
    private static final MethodHandle MH_SET_METADATA_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_set_metadata_write_temperature", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_metadata_write_temperature(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_METADATA_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_get_metadata_write_temperature", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_wal_write_temperature(rocksdb_options_t* opt, int v);`
    private static final MethodHandle MH_SET_WAL_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_set_wal_write_temperature", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_wal_write_temperature(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_WAL_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_get_wal_write_temperature", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_last_level_temperature(rocksdb_options_t* opt, int v);`
    private static final MethodHandle MH_SET_LAST_LEVEL_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_set_last_level_temperature", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_last_level_temperature(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_LAST_LEVEL_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_get_last_level_temperature", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_default_write_temperature(rocksdb_options_t* opt, int v);`
    private static final MethodHandle MH_SET_DEFAULT_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_set_default_write_temperature", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_default_write_temperature(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_DEFAULT_WRITE_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_get_default_write_temperature", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_default_temperature(rocksdb_options_t* opt, int v);`
    private static final MethodHandle MH_SET_DEFAULT_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_set_default_temperature", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_default_temperature(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_DEFAULT_TEMPERATURE = NativeLibrary.downcall(
        "rocksdb_options_get_default_temperature", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_write_buffer_size(rocksdb_options_t*, size_t);`
    private static final MethodHandle MH_SET_WRITE_BUFFER_SIZE = NativeLibrary.downcall(
        "rocksdb_options_set_write_buffer_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `size_t rocksdb_options_get_write_buffer_size(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_WRITE_BUFFER_SIZE = NativeLibrary.downcall(
        "rocksdb_options_get_write_buffer_size", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_enforce_write_buffer_manager_during_recovery(rocksdb_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_ENFORCE_WRITE_BUFFER_MANAGER_DURING_RECOVERY = NativeLibrary.downcall(
        "rocksdb_options_set_enforce_write_buffer_manager_during_recovery", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_enforce_write_buffer_manager_during_recovery(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_ENFORCE_WRITE_BUFFER_MANAGER_DURING_RECOVERY = NativeLibrary.downcall(
        "rocksdb_options_get_enforce_write_buffer_manager_during_recovery", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_track_options_file_number_in_manifest(rocksdb_options_t* opt, unsigned char v);`
    private static final MethodHandle MH_SET_TRACK_OPTIONS_FILE_NUMBER_IN_MANIFEST = NativeLibrary.downcall(
        "rocksdb_options_set_track_options_file_number_in_manifest", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_track_options_file_number_in_manifest(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_TRACK_OPTIONS_FILE_NUMBER_IN_MANIFEST = NativeLibrary.downcall(
        "rocksdb_options_get_track_options_file_number_in_manifest", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_num_levels(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_NUM_LEVELS = NativeLibrary.downcall(
        "rocksdb_options_set_num_levels", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_num_levels(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_NUM_LEVELS = NativeLibrary.downcall(
        "rocksdb_options_get_num_levels", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_write_buffer_number(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_MAX_WRITE_BUFFER_NUMBER = NativeLibrary.downcall(
        "rocksdb_options_set_max_write_buffer_number", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_max_write_buffer_number(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_WRITE_BUFFER_NUMBER = NativeLibrary.downcall(
        "rocksdb_options_get_max_write_buffer_number", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_hash_skip_list_rep(rocksdb_options_t*, size_t, int32_t, int32_t);`
    private static final MethodHandle MH_SET_HASH_SKIP_LIST_REP = NativeLibrary.downcall(
        "rocksdb_options_set_hash_skip_list_rep", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)
    );
    /// `void rocksdb_options_set_hash_link_list_rep(rocksdb_options_t*, size_t);`
    private static final MethodHandle MH_SET_HASH_LINK_LIST_REP = NativeLibrary.downcall(
        "rocksdb_options_set_hash_link_list_rep", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `void rocksdb_options_set_memtable_vector_rep(rocksdb_options_t*);`
    private static final MethodHandle MH_SET_MEMTABLE_VECTOR_REP = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_vector_rep", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_level0_file_num_compaction_trigger(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_LEVEL0_FILE_NUM_COMPACTION_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_set_level0_file_num_compaction_trigger", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_level0_file_num_compaction_trigger(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_LEVEL0_FILE_NUM_COMPACTION_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_get_level0_file_num_compaction_trigger", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_level0_slowdown_writes_trigger(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_LEVEL0_SLOWDOWN_WRITES_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_set_level0_slowdown_writes_trigger", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_level0_slowdown_writes_trigger(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_LEVEL0_SLOWDOWN_WRITES_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_get_level0_slowdown_writes_trigger", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_level0_stop_writes_trigger(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_LEVEL0_STOP_WRITES_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_set_level0_stop_writes_trigger", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_level0_stop_writes_trigger(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_LEVEL0_STOP_WRITES_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_get_level0_stop_writes_trigger", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_disable_auto_compactions(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_DISABLE_AUTO_COMPACTIONS = NativeLibrary.downcall(
        "rocksdb_options_set_disable_auto_compactions", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `unsigned char rocksdb_options_get_disable_auto_compactions(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_DISABLE_AUTO_COMPACTIONS = NativeLibrary.downcall(
        "rocksdb_options_get_disable_auto_compactions", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_target_file_size_base(rocksdb_options_t*, uint64_t);`
    private static final MethodHandle MH_SET_TARGET_FILE_SIZE_BASE = NativeLibrary.downcall(
        "rocksdb_options_set_target_file_size_base", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_target_file_size_base(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_TARGET_FILE_SIZE_BASE = NativeLibrary.downcall(
        "rocksdb_options_get_target_file_size_base", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_bytes_for_level_base(rocksdb_options_t*, uint64_t);`
    private static final MethodHandle MH_SET_MAX_BYTES_FOR_LEVEL_BASE = NativeLibrary.downcall(
        "rocksdb_options_set_max_bytes_for_level_base", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_max_bytes_for_level_base(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_BYTES_FOR_LEVEL_BASE = NativeLibrary.downcall(
        "rocksdb_options_get_max_bytes_for_level_base", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_background_jobs(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_MAX_BACKGROUND_JOBS = NativeLibrary.downcall(
        "rocksdb_options_set_max_background_jobs", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_max_background_jobs(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_BACKGROUND_JOBS = NativeLibrary.downcall(
        "rocksdb_options_get_max_background_jobs", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_open_files(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_MAX_OPEN_FILES = NativeLibrary.downcall(
        "rocksdb_options_set_max_open_files", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_max_open_files(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_OPEN_FILES = NativeLibrary.downcall(
        "rocksdb_options_get_max_open_files", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_max_file_opening_threads(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_MAX_FILE_OPENING_THREADS = NativeLibrary.downcall(
        "rocksdb_options_set_max_file_opening_threads", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_max_file_opening_threads(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MAX_FILE_OPENING_THREADS = NativeLibrary.downcall(
        "rocksdb_options_get_max_file_opening_threads", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_advise_random_on_open(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_ADVISE_RANDOM_ON_OPEN = NativeLibrary.downcall(
        "rocksdb_options_set_advise_random_on_open", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_advise_random_on_open(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_ADVISE_RANDOM_ON_OPEN = NativeLibrary.downcall(
        "rocksdb_options_get_advise_random_on_open", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_skip_stats_update_on_db_open(rocksdb_options_t* opt, unsigned char val);`
    private static final MethodHandle MH_SET_SKIP_STATS_UPDATE_ON_DB_OPEN = NativeLibrary.downcall(
        "rocksdb_options_set_skip_stats_update_on_db_open", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_skip_stats_update_on_db_open(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_SKIP_STATS_UPDATE_ON_DB_OPEN = NativeLibrary.downcall(
        "rocksdb_options_get_skip_stats_update_on_db_open", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_increase_parallelism(rocksdb_options_t* opt, int total_threads);`
    private static final MethodHandle MH_INCREASE_PARALLELISM = NativeLibrary.downcall(
        "rocksdb_options_increase_parallelism", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `void rocksdb_options_set_unordered_write(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_UNORDERED_WRITE = NativeLibrary.downcall(
        "rocksdb_options_set_unordered_write", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_unordered_write(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_UNORDERED_WRITE = NativeLibrary.downcall(
        "rocksdb_options_get_unordered_write", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_bytes_per_sync(rocksdb_options_t*, uint64_t);`
    private static final MethodHandle MH_SET_BYTES_PER_SYNC = NativeLibrary.downcall(
        "rocksdb_options_set_bytes_per_sync", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_LONG)
    );
    /// `uint64_t rocksdb_options_get_bytes_per_sync(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_BYTES_PER_SYNC = NativeLibrary.downcall(
        "rocksdb_options_get_bytes_per_sync", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_allow_mmap_reads(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_ALLOW_MMAP_READS = NativeLibrary.downcall(
        "rocksdb_options_set_allow_mmap_reads",
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_allow_mmap_reads(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_ALLOW_MMAP_READS = NativeLibrary.downcall(
        "rocksdb_options_get_allow_mmap_reads",
        FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_allow_mmap_writes(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_ALLOW_MMAP_WRITES = NativeLibrary.downcall(
        "rocksdb_options_set_allow_mmap_writes",
        FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_allow_mmap_writes(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_ALLOW_MMAP_WRITES = NativeLibrary.downcall(
        "rocksdb_options_get_allow_mmap_writes",
        FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_use_direct_reads(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_USE_DIRECT_READS = NativeLibrary.downcall(
        "rocksdb_options_set_use_direct_reads", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_use_direct_reads(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_USE_DIRECT_READS = NativeLibrary.downcall(
        "rocksdb_options_get_use_direct_reads", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_use_direct_io_for_flush_and_compaction(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_USE_DIRECT_IO_FOR_FLUSH_AND_COMPACTION = NativeLibrary.downcall(
        "rocksdb_options_set_use_direct_io_for_flush_and_compaction", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_use_direct_io_for_flush_and_compaction(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_USE_DIRECT_IO_FOR_FLUSH_AND_COMPACTION = NativeLibrary.downcall(
        "rocksdb_options_get_use_direct_io_for_flush_and_compaction", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_compaction_pri(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_COMPACTION_PRI = NativeLibrary.downcall(
        "rocksdb_options_set_compaction_pri", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_compaction_pri(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_COMPACTION_PRI = NativeLibrary.downcall(
        "rocksdb_options_get_compaction_pri", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_bottommost_compression(rocksdb_options_t*, int);`
    private static final MethodHandle MH_SET_BOTTOMMOST_COMPRESSION = NativeLibrary.downcall(
        "rocksdb_options_set_bottommost_compression", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `int rocksdb_options_get_bottommost_compression(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_BOTTOMMOST_COMPRESSION = NativeLibrary.downcall(
        "rocksdb_options_get_bottommost_compression", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_memtable_prefix_bloom_size_ratio(rocksdb_options_t*, double);`
    private static final MethodHandle MH_SET_MEMTABLE_PREFIX_BLOOM_SIZE_RATIO = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_prefix_bloom_size_ratio", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_DOUBLE)
    );
    /// `double rocksdb_options_get_memtable_prefix_bloom_size_ratio(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MEMTABLE_PREFIX_BLOOM_SIZE_RATIO = NativeLibrary.downcall(
        "rocksdb_options_get_memtable_prefix_bloom_size_ratio", FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_memtable_whole_key_filtering(rocksdb_options_t*, unsigned char);`
    private static final MethodHandle MH_SET_MEMTABLE_WHOLE_KEY_FILTERING = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_whole_key_filtering", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_BYTE)
    );
    /// `unsigned char rocksdb_options_get_memtable_whole_key_filtering(rocksdb_options_t* opt);`
    private static final MethodHandle MH_GET_MEMTABLE_WHOLE_KEY_FILTERING = NativeLibrary.downcall(
        "rocksdb_options_get_memtable_whole_key_filtering", FunctionDescriptor.of(ValueLayout.JAVA_BYTE, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_memtable_huge_page_size(rocksdb_options_t*, size_t);`
    private static final MethodHandle MH_SET_MEMTABLE_HUGE_PAGE_SIZE = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_huge_page_size", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, NativeCalls.SIZE_T)
    );
    /// `size_t rocksdb_options_get_memtable_huge_page_size(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MEMTABLE_HUGE_PAGE_SIZE = NativeLibrary.downcall(
        "rocksdb_options_get_memtable_huge_page_size", FunctionDescriptor.of(NativeCalls.SIZE_T, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_bloom_locality(rocksdb_options_t*, uint32_t);`
    private static final MethodHandle MH_SET_BLOOM_LOCALITY = NativeLibrary.downcall(
        "rocksdb_options_set_bloom_locality", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint32_t rocksdb_options_get_bloom_locality(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_BLOOM_LOCALITY = NativeLibrary.downcall(
        "rocksdb_options_get_bloom_locality", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_memtable_op_scan_flush_trigger(rocksdb_options_t*, uint32_t);`
    private static final MethodHandle MH_SET_MEMTABLE_OP_SCAN_FLUSH_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_op_scan_flush_trigger", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint32_t rocksdb_options_get_memtable_op_scan_flush_trigger(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MEMTABLE_OP_SCAN_FLUSH_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_get_memtable_op_scan_flush_trigger", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );
    /// `void rocksdb_options_set_memtable_avg_op_scan_flush_trigger(rocksdb_options_t*, uint32_t);`
    private static final MethodHandle MH_SET_MEMTABLE_AVG_OP_SCAN_FLUSH_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_set_memtable_avg_op_scan_flush_trigger", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, ValueLayout.JAVA_INT)
    );
    /// `uint32_t rocksdb_options_get_memtable_avg_op_scan_flush_trigger(rocksdb_options_t*);`
    private static final MethodHandle MH_GET_MEMTABLE_AVG_OP_SCAN_FLUSH_TRIGGER = NativeLibrary.downcall(
        "rocksdb_options_get_memtable_avg_op_scan_flush_trigger", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS)
    );

    /// RocksDB-default options for a [ColumnFamilyDescriptor] created without any; immortal per
    /// [NativeObject#makeImmortal()]: never closed, and `close()` on it is a no-op.
    static final Options DEFAULTS = newOptions().makeImmortal();

    /// The low 64 bits of `UINT64_MAX - 1`, RocksDB's "pick the default" sentinel for both
    /// compaction-age options. The C type is unsigned, but the downcall carries those bits in a long.
    private static final long ROCKSDB_DEFAULT_COMPACTION_AGE_SECONDS = -2L;

    private Options(MemorySegment ptr) {
        super(ptr);
    }

    private static long toCompactionAgeSeconds(Duration duration) {
        if (duration == null) {
            return ROCKSDB_DEFAULT_COMPACTION_AGE_SECONDS;
        }
        if (duration.isNegative()) {
            throw new IllegalArgumentException("compaction age must not be negative: " + duration);
        }
        if (duration.getNano() != 0) {
            throw new IllegalArgumentException("compaction age must be a whole number of seconds: " + duration);
        }
        return duration.getSeconds();
    }

    private static Duration fromCompactionAgeSeconds(long seconds) {
        if (seconds == ROCKSDB_DEFAULT_COMPACTION_AGE_SECONDS) {
            return null;
        }
        if (seconds < 0) {
            throw new IllegalStateException(
                "native compaction age is outside Duration's non-negative range: " + Long.toUnsignedString(seconds));
        }
        return Duration.ofSeconds(seconds);
    }

    /// Creates [Options] with RocksDB defaults.
    ///
    /// @return a new instance; caller must close it
    public static Options newOptions() {
        try {
            return new Options((MemorySegment) MH_CREATE.invokeExact());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("options create failed", t);
        }
    }

    /// Copies a native `rocksdb_options_t*` this class does not own into a new, independently
    /// owned [Options].
    ///
    /// @param nativeOptions the options to copy; left untouched
    /// @return a new instance; caller must close it
    static Options copyOf(MemorySegment nativeOptions) {
        try {
            return new Options((MemorySegment) MH_CREATE_COPY.invokeExact(nativeOptions));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("options copy failed", t);
        }
    }

    /// Returns an independent copy of these options.
    ///
    /// Settings held by shared native objects (caches, filter policies, ...) stay shared with
    /// the original, so closing either [Options] does not affect the other. The exception is an
    /// [Env] set with [#setEnv(Env)]: it is shared by raw pointer, not reference-counted, so it
    /// must stay open for as long as the original or any copy is in use.
    ///
    /// @return a new instance; caller must close it
    public Options copy() {
        return copyOf(ptr());
    }

    /// Returns a new [Options] equal to these with the settings in `optionsString` applied on top.
    ///
    /// The string uses RocksDB's `key=value;key=value` syntax, e.g.
    /// `"write_buffer_size=64M;max_background_jobs=4"`; nested options use braces. Only settings
    /// RocksDB can serialize to a string are available: comparators, merge operators, compaction
    /// filters, listeners and loggers cannot be set this way. These options are left unchanged.
    ///
    /// @param optionsString the overrides, in RocksDB's option-string syntax
    /// @return a new instance; caller must close it
    /// @throws RocksDBException if the string is malformed or names an unknown option
    public Options withOverrides(String optionsString) {
        Options result = Options.newOptions();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment err = NativeCalls.errHolder(arena);
            MH_GET_OPTIONS_FROM_STRING.invokeExact(ptr(), arena.allocateFrom(optionsString), result.ptr(), err);
            NativeCalls.checkError(err);
            return result;
        } catch (Throwable t) {
            result.close();
            throw NativeCalls.wrapInvokeFailure("withOverrides failed", t);
        }
    }

    /// If true, the database will be created if it does not already exist.
    /// Default: false (same as RocksDB C++ default).
    ///
    /// @param value `true` to create the DB if absent
    /// @return `this` for chaining
    public Options setCreateIfMissing(boolean value) {
        NativeFields.setBoolean(MH_SET_CREATE_IF_MISSING, ptr(), value);
        return this;
    }

    /// Returns whether the DB is created if it does not already exist.
    ///
    /// @return `true` if the DB is created on open when absent
    public boolean getCreateIfMissing() {
        return NativeFields.getBoolean(MH_GET_CREATE_IF_MISSING, ptr());
    }

    /// Sets the time-to-live used by compaction-driven expiry.
    ///
    /// In leveled compaction, files whose keys are all older than this duration are compacted;
    /// in FIFO compaction, eligible files are deleted. [Duration#ZERO] disables expiry. `null`
    /// restores RocksDB's special `UINT64_MAX - 1` value, which lets RocksDB pick its default.
    /// The C API has one-second granularity, so sub-second and fractional-second durations are
    /// rejected rather than silently rounded.
    ///
    /// @param ttl the compaction TTL, `Duration.ZERO` to disable it, or `null` for RocksDB's default
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `ttl` is negative or is not a whole number of seconds
    public Options setTtl(Duration ttl) {
        NativeFields.setLong(MH_SET_TTL, ptr(), toCompactionAgeSeconds(ttl));
        return this;
    }

    /// Returns the compaction-driven TTL.
    ///
    /// @return the configured TTL, [Duration#ZERO] when disabled, or `null` when RocksDB's
    ///         `UINT64_MAX - 1` default-selection sentinel is set
    /// @throws IllegalStateException if the native value is `UINT64_MAX`, which has no exact
    ///         [Duration] representation
    public Duration getTtl() {
        return fromCompactionAgeSeconds(NativeFields.getLong(MH_GET_TTL, ptr()));
    }

    /// Sets the age threshold at which files become eligible for periodic compaction.
    ///
    /// [Duration#ZERO] disables periodic compaction. `null` restores RocksDB's special
    /// `UINT64_MAX - 1` value, which lets RocksDB pick its default. The C API has one-second
    /// granularity, so sub-second and fractional-second durations are rejected rather than
    /// silently rounded.
    ///
    /// @param periodicCompaction the file-age threshold, `Duration.ZERO` to disable it,
    ///        or `null` for RocksDB's default
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if the duration is negative or is not a whole number of seconds
    public Options setPeriodicCompaction(Duration periodicCompaction) {
        NativeFields.setLong(
            MH_SET_PERIODIC_COMPACTION_SECONDS, ptr(), toCompactionAgeSeconds(periodicCompaction));
        return this;
    }

    /// Returns the age threshold for periodic compaction.
    ///
    /// @return the configured threshold, [Duration#ZERO] when disabled, or `null` when RocksDB's
    ///         `UINT64_MAX - 1` default-selection sentinel is set
    /// @throws IllegalStateException if the native value is `UINT64_MAX`, which has no exact
    ///         [Duration] representation
    public Duration getPeriodicCompaction() {
        return fromCompactionAgeSeconds(NativeFields.getLong(MH_GET_PERIODIC_COMPACTION_SECONDS, ptr()));
    }

    /// Maximum number of successive merge operands on a key in the memtable.
    ///
    /// When a merge is added to the memtable and this limit is reached, RocksDB tries to
    /// read the key's value; on success it inserts that value into the memtable in place of
    /// the merge operand. The limit may be exceeded when staying under it would need a
    /// filesystem read, unless [#setStrictMaxSuccessiveMerges] is enabled.
    ///
    /// Independent of which merge operator is configured. Default: 0 (disabled).
    ///
    /// @param count the maximum number of successive merge operands; must not be negative
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `count` is negative
    public Options setMaxSuccessiveMerges(long count) {
        if (count < 0) {
            throw new IllegalArgumentException("count must not be negative: " + count);
        }
        NativeFields.setLong(MH_SET_MAX_SUCCESSIVE_MERGES, ptr(), count);
        return this;
    }

    /// Returns the maximum number of successive merge operands on a key in the memtable.
    ///
    /// @return the configured limit; `0` means disabled
    public long getMaxSuccessiveMerges() {
        return NativeFields.getLong(MH_GET_MAX_SUCCESSIVE_MERGES, ptr());
    }

    /// Whether filesystem reads are allowed to keep a key under the limit set by
    /// [#setMaxSuccessiveMerges].
    ///
    /// When `true`, merge writes can block the write path while waiting on filesystem reads.
    /// RocksDB keeps this option as a temporary escape hatch in case disallowing filesystem
    /// reads during merge writes causes problems. Default: `false`.
    ///
    /// @param value `true` to allow filesystem reads to enforce the limit
    /// @return `this` for chaining
    public Options setStrictMaxSuccessiveMerges(boolean value) {
        NativeFields.setBoolean(MH_SET_STRICT_MAX_SUCCESSIVE_MERGES, ptr(), value);
        return this;
    }

    /// Returns whether filesystem reads are allowed to enforce the limit set by
    /// [#setMaxSuccessiveMerges].
    ///
    /// @return `true` if filesystem reads may be used to stay under the limit
    public boolean isStrictMaxSuccessiveMerges() {
        return NativeFields.getBoolean(MH_GET_STRICT_MAX_SUCCESSIVE_MERGES, ptr());
    }

    /// Enables statistics gathering for this DB.
    ///
    /// @return `this` for chaining
    public Options enableStatistics() {
        try {
            MH_ENABLE_STATISTICS.invokeExact(ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("enableStatistics failed", t);
        }
        return this;
    }

    /// Sets the statistics collection level. Only effective after [#enableStatistics] is called.
    ///
    /// @param level the desired statistics collection level
    /// @return `this` for chaining
    public Options setStatisticsLevel(StatsLevel level) {
        NativeFields.setInt(MH_SET_STATISTICS_LEVEL, ptr(), level.getValue());
        return this;
    }

    /// Returns the current statistics collection level.
    ///
    /// @return the active [StatsLevel]
    public StatsLevel getStatisticsLevel() {
        return StatsLevel.fromValue(NativeFields.getInt(MH_GET_STATISTICS_LEVEL, ptr()));
    }

    /// Returns a human-readable statistics summary, or `null` if statistics are not enabled.
    ///
    /// @return formatted statistics string, or `null` if not available
    public String getStatisticsString() {
        try {
            MemorySegment strPtr = (MemorySegment) MH_STATISTICS_GET_STRING.invokeExact(ptr());
            if (MemorySegment.NULL.equals(strPtr)) {
                return null;
            }
            return NativeCalls.toJavaString(strPtr);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getStatisticsString failed", t);
        }
    }

    /// Returns the accumulated count for a ticker statistic.
    ///
    /// @param ticker the ticker to read
    /// @return accumulated count since the DB was opened
    public long getTickerCount(TickerType ticker) {
        try {
            return (long) MH_STATISTICS_GET_TICKER_COUNT.invokeExact(ptr(), ticker.getValue());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getTickerCount failed", t);
        }
    }

    /// Populates `data` with histogram statistics for `histogram`.
    ///
    /// @param histogram the histogram to read
    /// @param data      output object to populate with the histogram values
    public void getHistogramData(HistogramType histogram, StatisticsHistogramData data) {
        try {
            MH_STATISTICS_GET_HISTOGRAM_DATA.invokeExact(ptr(), histogram.getValue(), data.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("getHistogramData failed", t);
        }
    }

    /// Sets the compression algorithm for all levels.
    ///
    /// @param type the compression algorithm to use
    /// @return `this` for chaining
    /// @throws UnsupportedOperationException if `type` isn't supported by the bundled native library on this platform
    public Options setCompression(CompressionType type) {
        if (!type.isSupported()) {
            throw new UnsupportedOperationException(type + " compression is not supported by the bundled native library on this platform");
        }
        NativeFields.setInt(MH_SET_COMPRESSION, ptr(), type.getValue());
        return this;
    }

    /// Returns the compression algorithm configured for this Options.
    ///
    /// @return the active compression type
    public CompressionType getCompression() {
        return CompressionType.fromValue(NativeFields.getInt(MH_GET_COMPRESSION, ptr()));
    }

    /// Which strategy RocksDB uses to pick which SST files to compact and when, per `c.h`'s
    /// anonymous `rocksdb_*_compaction` enum (backed by C++'s `CompactionStyle`).
    public enum CompactionStyle {
        /// The default: organizes SSTs into levels of exponentially increasing size: good
        /// general-purpose read/write/space balance.
        LEVEL(0),
        /// Merges files of similar size, minimizing write amplification at the cost of higher
        /// read/space amplification and periodic large compactions. Configure further via
        /// [#setUniversalCompactionOptions].
        UNIVERSAL(1),
        /// First-in-first-out: never compacts, just drops (or, with
        /// [FifoCompactionOptions#setAllowCompaction], compacts) the oldest SST once a size
        /// bound is exceeded. For TTL-like or ring-buffer workloads. Configure further via
        /// [#setFifoCompactionOptions].
        FIFO(2);

        final int value;

        CompactionStyle(int value) {
            this.value = value;
        }

        static CompactionStyle fromValue(int value) {
            return switch (value) {
                case 0 -> LEVEL;
                case 1 -> UNIVERSAL;
                case 2 -> FIFO;
                default -> throw new IllegalArgumentException("Unknown CompactionStyle value: " + value);
            };
        }
    }

    /// Sets the compaction style. Default: [CompactionStyle#LEVEL].
    ///
    /// @param style the compaction style to use
    /// @return `this` for chaining
    public Options setCompactionStyle(CompactionStyle style) {
        NativeFields.setInt(MH_SET_COMPACTION_STYLE, ptr(), style.value);
        return this;
    }

    /// Returns the configured compaction style.
    ///
    /// @return current compaction style
    public CompactionStyle getCompactionStyle() {
        return CompactionStyle.fromValue(NativeFields.getInt(MH_GET_COMPACTION_STYLE, ptr()));
    }

    /// Configures FIFO compaction. Only takes effect when [#setCompactionStyle] is
    /// [CompactionStyle#FIFO]. RocksDB copies the config internally; `fifoOptions` may be
    /// closed after this call.
    ///
    /// @param fifoOptions the FIFO compaction options to apply
    /// @return `this` for chaining
    public Options setFifoCompactionOptions(FifoCompactionOptions fifoOptions) {
        try {
            MH_SET_FIFO_COMPACTION_OPTIONS.invokeExact(ptr(), fifoOptions.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setFifoCompactionOptions failed", t);
        }
        return this;
    }

    /// Configures universal compaction. Only takes effect when [#setCompactionStyle] is
    /// [CompactionStyle#UNIVERSAL]. RocksDB copies the config internally; `universalOptions`
    /// may be closed after this call.
    ///
    /// @param universalOptions the universal compaction options to apply
    /// @return `this` for chaining
    public Options setUniversalCompactionOptions(UniversalCompactionOptions universalOptions) {
        try {
            MH_SET_UNIVERSAL_COMPACTION_OPTIONS.invokeExact(ptr(), universalOptions.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setUniversalCompactionOptions failed", t);
        }
        return this;
    }

    /// Configures block-based table format for this DB.
    /// RocksDB copies the config internally; `tableConfig` may be closed after this call.
    ///
    /// @param tableConfig the block-based table options to apply
    /// @return `this` for chaining
    public Options setTableFormatConfig(BlockBasedTableOptions tableConfig) {
        try {
            MH_SET_BLOCK_BASED_TABLE_FACTORY.invokeExact(ptr(), tableConfig.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setTableFormatConfig failed", t);
        }
        return this;
    }

    /// Configures Cuckoo Table format for this DB -- a hash-based SST format optimized for
    /// fixed-size keys and point lookups (no range scans).
    /// RocksDB copies the config internally; `tableConfig` may be closed after this call.
    ///
    /// @param tableConfig the Cuckoo table options to apply
    /// @return `this` for chaining
    public Options setTableFormatConfig(CuckooTableOptions tableConfig) {
        try {
            MH_SET_CUCKOO_TABLE_FACTORY.invokeExact(ptr(), tableConfig.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setTableFormatConfig failed", t);
        }
        return this;
    }

    /// Configures PlainTable format for this DB -- an in-memory hash-indexed SST format
    /// optimized for fixed-size keys and read-heavy point-lookup workloads. Unlike the other
    /// `setTableFormatConfig` overloads, `tableConfig` is a plain value holder with no native
    /// counterpart to transfer ownership of or close -- see [PlainTableOptions]'s class doc.
    /// Pair with [#setPrefixExtractor] to build PlainTable's hash buckets.
    ///
    /// @param tableConfig the PlainTable options to apply
    /// @return `this` for chaining
    public Options setTableFormatConfig(PlainTableOptions tableConfig) {
        try {
            MH_SET_PLAIN_TABLE_FACTORY.invokeExact(ptr(),
                    tableConfig.getUserKeyLength(),
                    tableConfig.getBloomBitsPerKey(),
                    tableConfig.getHashTableRatio(),
                    tableConfig.getIndexSparseness(),
                    tableConfig.getHugePageTlbSize(),
                    (byte) tableConfig.getEncodingType().getValue(),
                    NativeCalls.toByte(tableConfig.isFullScanMode()),
                    NativeCalls.toByte(tableConfig.isStoreIndexInFile()));
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setTableFormatConfig failed", t);
        }
        return this;
    }

    // -----------------------------------------------------------------------
    // LSM shape and compaction triggers
    // -----------------------------------------------------------------------

    /// Amount of data to accumulate in a memtable before it is flushed to an SST file.
    /// Larger values reduce write amplification and the number of files produced, at the cost
    /// of more memory per column family and a larger recovery replay window. Default: 64 MiB.
    ///
    /// @param size memtable size threshold that triggers a flush
    /// @return `this` for chaining
    public Options setWriteBufferSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_WRITE_BUFFER_SIZE, ptr(), size);
        return this;
    }

    /// Returns the configured memtable flush threshold.
    ///
    /// @return current memtable size threshold that triggers a flush
    public MemorySize getWriteBufferSize() {
        return NativeFields.getMemorySize(MH_GET_WRITE_BUFFER_SIZE, ptr());
    }

    /// Sets whether an attached [WriteBufferManager]'s budget is enforced during WAL recovery.
    ///
    /// When enabled, RocksDB checks the write buffer manager during WAL replay on open and
    /// schedules flushes when it is over budget, which prevents running out of memory when
    /// several DBs share one manager and one of them is recovering. Such a flush may produce
    /// smaller L0 files and overrides RocksDB's `avoid_flush_during_recovery`. Default: `true`.
    ///
    /// @param enforce whether to enforce write buffer manager limits during recovery
    /// @return `this` for chaining
    public Options setEnforceWriteBufferManagerDuringRecovery(boolean enforce) {
        NativeFields.setBoolean(MH_SET_ENFORCE_WRITE_BUFFER_MANAGER_DURING_RECOVERY, ptr(), enforce);
        return this;
    }

    /// Returns whether write buffer manager limits are enforced during recovery.
    ///
    /// @return `true` if limits are enforced during recovery, `false` otherwise
    public boolean getEnforceWriteBufferManagerDuringRecovery() {
        return NativeFields.getBoolean(MH_GET_ENFORCE_WRITE_BUFFER_MANAGER_DURING_RECOVERY, ptr());
    }

    /// Sets whether the OPTIONS file number is durably recorded in the MANIFEST.
    ///
    /// **Experimental.** When enabled, RocksDB commits the number of the latest `OPTIONS-*` file to
    /// the MANIFEST (and persists it in each OPTIONS file), so a crash cannot leave a newer,
    /// uncommitted OPTIONS file looking like the latest one. This mostly matters for
    /// [RocksDB#loadLatestOptions(java.nio.file.Path, boolean)], which otherwise picks the
    /// highest-numbered OPTIONS file on disk. Default: `false`.
    ///
    /// @param track whether to record the OPTIONS file number in the MANIFEST
    /// @return `this` for chaining
    public Options setTrackOptionsFileNumberInManifest(boolean track) {
        NativeFields.setBoolean(MH_SET_TRACK_OPTIONS_FILE_NUMBER_IN_MANIFEST, ptr(), track);
        return this;
    }

    /// Returns whether the OPTIONS file number is recorded in the MANIFEST.
    ///
    /// @return `true` if the OPTIONS file number is tracked in the MANIFEST, `false` otherwise
    public boolean getTrackOptionsFileNumberInManifest() {
        return NativeFields.getBoolean(MH_GET_TRACK_OPTIONS_FILE_NUMBER_IN_MANIFEST, ptr());
    }

    /// Number of levels in the LSM tree for this column family. Default: 7.
    ///
    /// @param numLevels number of levels, at least 1
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `numLevels` is less than 1
    public Options setNumLevels(int numLevels) {
        if (numLevels < 1) {
            throw new IllegalArgumentException("numLevels must be at least 1: " + numLevels);
        }
        NativeFields.setInt(MH_SET_NUM_LEVELS, ptr(), numLevels);
        return this;
    }

    /// Returns the configured number of LSM tree levels.
    ///
    /// @return current number of levels
    public int getNumLevels() {
        return NativeFields.getInt(MH_GET_NUM_LEVELS, ptr());
    }

    /// Maximum number of memtables, both active and immutable-pending-flush, held in memory
    /// at once. Values above 1 let writes continue into a fresh memtable while an older one is
    /// still being flushed, at the cost of more memory. Default: 2.
    ///
    /// @param number maximum number of memtables held in memory at once
    /// @return `this` for chaining
    public Options setMaxWriteBufferNumber(int number) {
        NativeFields.setInt(MH_SET_MAX_WRITE_BUFFER_NUMBER, ptr(), number);
        return this;
    }

    /// Returns the configured maximum number of memtables held in memory at once.
    ///
    /// @return current maximum number of memtables held in memory at once
    public int getMaxWriteBufferNumber() {
        return NativeFields.getInt(MH_GET_MAX_WRITE_BUFFER_NUMBER, ptr());
    }

    /// Once the number of level-0 SST files reaches this count, RocksDB triggers a compaction
    /// of level 0 into level 1. Lower values trigger compaction sooner (useful for tests that
    /// need to observe real automatic compactions without writing a large volume of data);
    /// higher values tolerate more read amplification from level 0 before compacting.
    /// Default: 4.
    ///
    /// @param numFiles number of level-0 files that triggers compaction
    /// @return `this` for chaining
    public Options setLevel0FileNumCompactionTrigger(int numFiles) {
        NativeFields.setInt(MH_SET_LEVEL0_FILE_NUM_COMPACTION_TRIGGER, ptr(), numFiles);
        return this;
    }

    /// Returns the configured level-0 file count that triggers compaction.
    ///
    /// @return current level-0 file count that triggers compaction
    public int getLevel0FileNumCompactionTrigger() {
        return NativeFields.getInt(MH_GET_LEVEL0_FILE_NUM_COMPACTION_TRIGGER, ptr());
    }

    /// Once the number of level-0 SST files reaches this count, RocksDB slows writes down (an
    /// artificial per-write delay) until compaction brings the count back down -- the
    /// write-stall "delayed" condition reported via [EventNotifier#onStallConditionsChanged].
    /// Must be less than or equal to [#setLevel0StopWritesTrigger]; RocksDB silently raises this
    /// to match the stop trigger otherwise. Default: 20.
    ///
    /// @param numFiles number of level-0 files that triggers write slowdown
    /// @return `this` for chaining
    public Options setLevel0SlowdownWritesTrigger(int numFiles) {
        NativeFields.setInt(MH_SET_LEVEL0_SLOWDOWN_WRITES_TRIGGER, ptr(), numFiles);
        return this;
    }

    /// Returns the configured level-0 file count that triggers write slowdown.
    ///
    /// @return current level-0 file count that triggers write slowdown
    public int getLevel0SlowdownWritesTrigger() {
        return NativeFields.getInt(MH_GET_LEVEL0_SLOWDOWN_WRITES_TRIGGER, ptr());
    }

    /// Once the number of level-0 SST files reaches this count, RocksDB stops accepting writes
    /// entirely until compaction brings the count back down -- the write-stall "stop" condition
    /// reported via [EventNotifier#onStallConditionsChanged]. Default: 36.
    ///
    /// @param numFiles number of level-0 files that stops writes, at least 1
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `numFiles` is less than 1
    public Options setLevel0StopWritesTrigger(int numFiles) {
        if (numFiles < 1) {
            // unlike the compaction and slowdown triggers, a stop trigger below 1 has no documented
            // meaning: paired with negative ones, RocksDB keeps it and stops every write forever
            throw new IllegalArgumentException("level0StopWritesTrigger must be at least 1: " + numFiles);
        }
        NativeFields.setInt(MH_SET_LEVEL0_STOP_WRITES_TRIGGER, ptr(), numFiles);
        return this;
    }

    /// Returns the configured level-0 file count that stops writes.
    ///
    /// @return current level-0 file count that stops writes
    public int getLevel0StopWritesTrigger() {
        return NativeFields.getInt(MH_GET_LEVEL0_STOP_WRITES_TRIGGER, ptr());
    }

    /// If `true`, disables automatic compaction entirely -- only a manually triggered
    /// `compactRange()` will run. Default: `false`.
    ///
    /// @param value `true` to disable automatic compaction
    /// @return `this` for chaining
    public Options setDisableAutoCompactions(boolean value) {
        NativeFields.setInt(MH_SET_DISABLE_AUTO_COMPACTIONS, ptr(), NativeCalls.toByte(value));
        return this;
    }

    /// Returns whether automatic compaction is disabled.
    ///
    /// @return `true` if automatic compaction is disabled
    public boolean getDisableAutoCompactions() {
        return NativeFields.getBoolean(MH_GET_DISABLE_AUTO_COMPACTIONS, ptr());
    }

    /// Target size for SST files at level 1; higher levels scale up from this by
    /// `target_file_size_multiplier` (not currently exposed by this library). Default: 64 MiB.
    ///
    /// @param size target SST file size at level 1
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `size` is zero
    public Options setTargetFileSizeBase(MemorySize size) {
        requirePositive("targetFileSizeBase", size);
        NativeFields.setMemorySize(MH_SET_TARGET_FILE_SIZE_BASE, ptr(), size);
        return this;
    }

    /// Returns the configured target SST file size at level 1.
    ///
    /// @return current target SST file size at level 1
    public MemorySize getTargetFileSizeBase() {
        return NativeFields.getMemorySize(MH_GET_TARGET_FILE_SIZE_BASE, ptr());
    }

    /// Target total size for level 1; higher levels scale up from this by
    /// `max_bytes_for_level_multiplier` (not currently exposed by this library). Default: 256 MiB.
    ///
    /// @param size target total size for level 1
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `size` is zero
    public Options setMaxBytesForLevelBase(MemorySize size) {
        requirePositive("maxBytesForLevelBase", size);
        NativeFields.setMemorySize(MH_SET_MAX_BYTES_FOR_LEVEL_BASE, ptr(), size);
        return this;
    }

    /// Returns the configured target total size for level 1.
    ///
    /// @return current target total size for level 1
    public MemorySize getMaxBytesForLevelBase() {
        return NativeFields.getMemorySize(MH_GET_MAX_BYTES_FOR_LEVEL_BASE, ptr());
    }

    // -----------------------------------------------------------------------
    // Blob file options
    // -----------------------------------------------------------------------

    /// Enables storing large values in separate blob files instead of inline in SSTs.
    /// When enabled, values ≥ [#setMinBlobSize] are written to blob files.
    /// Default: `false`.
    ///
    /// @param value `true` to enable blob file storage
    /// @return `this` for chaining
    public Options setEnableBlobFiles(boolean value) {
        NativeFields.setBoolean(MH_SET_ENABLE_BLOB_FILES, ptr(), value);
        return this;
    }

    /// Returns whether blob file storage is enabled.
    ///
    /// @return `true` if large values are stored in separate blob files
    public boolean getEnableBlobFiles() {
        return NativeFields.getBoolean(MH_GET_ENABLE_BLOB_FILES, ptr());
    }

    /// Values strictly smaller than this size are stored inline; larger values go to blob files.
    /// Only effective when [#setEnableBlobFiles] is `true`. Default: 0 (all values externalized).
    ///
    /// @param size minimum value size to externalize into a blob file
    /// @return `this` for chaining
    public Options setMinBlobSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_MIN_BLOB_SIZE, ptr(), size);
        return this;
    }

    /// Returns the minimum value size that is stored in a blob file.
    ///
    /// @return minimum blob size threshold
    public MemorySize getMinBlobSize() {
        return NativeFields.getMemorySize(MH_GET_MIN_BLOB_SIZE, ptr());
    }

    /// Target size for individual blob files. RocksDB rolls to a new file when this is exceeded.
    /// Default: 256 MiB.
    ///
    /// @param size target size per blob file
    /// @return `this` for chaining
    public Options setBlobFileSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_BLOB_FILE_SIZE, ptr(), size);
        return this;
    }

    /// Returns the target size for individual blob files.
    ///
    /// @return target blob file size
    public MemorySize getBlobFileSize() {
        return NativeFields.getMemorySize(MH_GET_BLOB_FILE_SIZE, ptr());
    }

    /// Compression algorithm applied to blob file values. Independent of SST compression.
    /// Default: [CompressionType#NO_COMPRESSION].
    ///
    /// @param type the compression algorithm for blob values
    /// @return `this` for chaining
    /// @throws UnsupportedOperationException if `type` isn't supported by the bundled native library on this platform
    public Options setBlobCompressionType(CompressionType type) {
        if (!type.isSupported()) {
            throw new UnsupportedOperationException(type + " compression is not supported by the bundled native library on this platform");
        }
        NativeFields.setInt(MH_SET_BLOB_COMPRESSION_TYPE, ptr(), type.getValue());
        return this;
    }

    /// Returns the compression algorithm applied to blob file values.
    ///
    /// @return compression type for blob values
    public CompressionType getBlobCompressionType() {
        return CompressionType.fromValue(NativeFields.getInt(MH_GET_BLOB_COMPRESSION_TYPE, ptr()));
    }

    /// Enables garbage collection of obsolete blob files during compaction.
    /// Default: `false`.
    ///
    /// @param value `true` to enable blob GC during compaction
    /// @return `this` for chaining
    public Options setEnableBlobGc(boolean value) {
        NativeFields.setBoolean(MH_SET_ENABLE_BLOB_GC, ptr(), value);
        return this;
    }

    /// Returns whether blob garbage collection during compaction is enabled.
    ///
    /// @return `true` if blob GC is enabled
    public boolean getEnableBlobGc() {
        return NativeFields.getBoolean(MH_GET_ENABLE_BLOB_GC, ptr());
    }

    /// Blob files whose age is older than this fraction of the oldest snapshot are
    /// unconditionally GC'd, regardless of garbage ratio.
    /// Default: 0.5.
    ///
    /// @param value age cutoff fraction
    /// @return `this` for chaining
    public Options setBlobGcAgeCutoff(Ratio value) {
        NativeFields.setDouble(MH_SET_BLOB_GC_AGE_CUTOFF, ptr(), value.toDouble());
        return this;
    }

    /// Returns the blob GC age cutoff fraction.
    ///
    /// @return age cutoff fraction
    public Ratio getBlobGcAgeCutoff() {
        return Ratio.of(NativeFields.getDouble(MH_GET_BLOB_GC_AGE_CUTOFF, ptr()));
    }

    /// Blob files whose garbage ratio exceeds this threshold are force-compacted.
    /// Default: 1.0 (disabled).
    ///
    /// @param value force-GC garbage ratio threshold
    /// @return `this` for chaining
    public Options setBlobGcForceThreshold(Ratio value) {
        NativeFields.setDouble(MH_SET_BLOB_GC_FORCE_THRESHOLD, ptr(), value.toDouble());
        return this;
    }

    /// Returns the blob GC force-compaction garbage ratio threshold.
    ///
    /// @return force-GC threshold
    public Ratio getBlobGcForceThreshold() {
        return Ratio.of(NativeFields.getDouble(MH_GET_BLOB_GC_FORCE_THRESHOLD, ptr()));
    }

    /// Read-ahead size when reading blob files during compaction.
    /// `0` disables read-ahead. Default: 0.
    ///
    /// @param size read-ahead buffer size; `MemorySize.ofBytes(0)` disables it
    /// @return `this` for chaining
    public Options setBlobCompactionReadaheadSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_BLOB_COMPACTION_READAHEAD_SIZE, ptr(), size);
        return this;
    }

    /// Returns the read-ahead size used when reading blob files during compaction.
    ///
    /// @return read-ahead size; [MemorySize#ZERO] means disabled
    public MemorySize getBlobCompactionReadaheadSize() {
        return NativeFields.getMemorySize(MH_GET_BLOB_COMPACTION_READAHEAD_SIZE, ptr());
    }

    /// LSM level at which blob file separation begins. Keys in levels below this
    /// threshold are stored inline. Default: 0 (all levels externalize blobs).
    ///
    /// @param level first LSM level where blobs are externalized (0 = all levels)
    /// @return `this` for chaining
    public Options setBlobFileStartingLevel(int level) {
        NativeFields.setInt(MH_SET_BLOB_FILE_STARTING_LEVEL, ptr(), level);
        return this;
    }

    /// Returns the LSM level at which blob file separation begins.
    ///
    /// @return first level where blobs are externalized (0 = all levels)
    public int getBlobFileStartingLevel() {
        return NativeFields.getInt(MH_GET_BLOB_FILE_STARTING_LEVEL, ptr());
    }

    /// Attaches a dedicated cache for blob values.
    /// Ownership of the cache is shared; the cache must outlive this Options object.
    ///
    /// @param cache the blob cache to attach
    /// @return `this` for chaining
    public Options setBlobCache(Cache cache) {
        try {
            MH_SET_BLOB_CACHE.invokeExact(ptr(), cache.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setBlobCache failed", t);
        }
    }

    /// Controls whether blob values are pre-populated into the blob cache on write.
    /// Default: [PrepopulateBlobCache#DISABLE].
    ///
    /// @param mode the pre-population strategy
    /// @return `this` for chaining
    public Options setPrepopulateBlobCache(PrepopulateBlobCache mode) {
        NativeFields.setInt(MH_SET_PREPOPULATE_BLOB_CACHE, ptr(), mode.value);
        return this;
    }

    /// Returns the blob cache pre-population strategy.
    ///
    /// @return the current [PrepopulateBlobCache] mode
    public PrepopulateBlobCache getPrepopulateBlobCache() {
        return PrepopulateBlobCache.fromValue(NativeFields.getInt(MH_GET_PREPOPULATE_BLOB_CACHE, ptr()));
    }

    // -----------------------------------------------------------------------
    // Logging options
    // -----------------------------------------------------------------------

    /// Sets the logger for this DB. RocksDB holds a shared reference; it is safe
    /// to close [Logger] after this call.
    ///
    /// @param logger the logger instance to attach
    /// @return `this` for chaining
    public Options setInfoLog(Logger logger) {
        try {
            MH_SET_INFO_LOG.invokeExact(ptr(), logger.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setInfoLog failed", t);
        }
    }

    /// Sets the minimum log level. Messages below this level are suppressed.
    ///
    /// @param level the minimum log level to emit
    /// @return `this` for chaining
    public Options setInfoLogLevel(LogLevel level) {
        NativeFields.setInt(MH_SET_INFO_LOG_LEVEL, ptr(), level.value);
        return this;
    }

    /// Returns the minimum log level currently configured.
    ///
    /// @return the active minimum [LogLevel]
    public LogLevel getInfoLogLevel() {
        return LogLevel.fromValue(NativeFields.getInt(MH_GET_INFO_LOG_LEVEL, ptr()));
    }

    /// Sets the [Env] used for all file-system and threading operations.
    ///
    /// The database keeps a raw pointer to `env` until it closes, after these options may already be closed. That
    /// is safe because an [Env] is either the default environment, which `close()` never frees, or
    /// [Env#memEnv()], which is immortal.
    ///
    /// @param env the environment to use
    /// @return `this` for chaining
    public Options setEnv(Env env) {
        try {
            MH_SET_ENV.invokeExact(ptr(), env.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setEnv failed", t);
        }
    }

    /// Attaches an [SstFileManager] to track SST files and enforce disk-space limits.
    ///
    /// No ownership transfer: both objects may be closed independently.
    ///
    /// @param sfm the SST file manager to attach
    /// @return `this` for chaining
    public Options setSstFileManager(SstFileManager sfm) {
        try {
            MH_SET_SST_FILE_MANAGER.invokeExact(ptr(), sfm.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setSstFileManager failed", t);
        }
    }

    /// Attaches an [SstPartitionerFactory] so compaction splits output SST files at partition
    /// boundaries instead of only by size.
    ///
    /// No ownership transfer: both objects may be closed independently.
    ///
    /// @param factory the SST partitioner factory to attach
    /// @return `this` for chaining
    public Options setSstPartitionerFactory(SstPartitionerFactory factory) {
        try {
            MH_SET_SST_PARTITIONER_FACTORY.invokeExact(ptr(), factory.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setSstPartitionerFactory failed", t);
        }
    }

    /// Attaches a [FileChecksumGenFactory] to generate checksums for newly written SST files.
    ///
    /// The factory uses shared ownership: both objects may be closed independently.
    ///
    /// @param factory the file checksum generator factory to attach
    /// @return `this` for chaining
    public Options setFileChecksumGenFactory(FileChecksumGenFactory factory) {
        try {
            MH_SET_FILE_CHECKSUM_GEN_FACTORY.invokeExact(ptr(), factory.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setFileChecksumGenFactory failed", t);
        }
    }

    /// Sets the directories SST files are spread over, for tiered storage across several mount points.
    ///
    /// SST files go into the first path until its target size is reached, then spill to the next one.
    /// The WAL and the MANIFEST stay in the main database directory. Column families that set
    /// [#setCfPaths(List)] use those paths instead. An empty list restores the default (everything in
    /// the database directory). RocksDB offers no getter for this setting.
    ///
    /// @param dbPaths the paths, in the order they are filled
    /// @return `this` for chaining
    public Options setDbPaths(List<DbPath> dbPaths) {
        Objects.requireNonNull(dbPaths, "dbPaths");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment[] natives = new MemorySegment[dbPaths.size()];
            try {
                MemorySegment array = createDbPaths(arena, dbPaths, natives);
                MH_SET_DB_PATHS.invokeExact(ptr(), array, (long) natives.length);
                return this;
            } finally {
                destroyDbPaths(natives);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setDbPaths failed", t);
        }
    }

    /// Sets the per-column-family equivalent of [#setDbPaths(List)]; when set, it takes precedence
    /// over [#setDbPaths(List)] for this column family. An empty list restores the default. RocksDB
    /// offers no getter for this setting.
    ///
    /// @param cfPaths the paths, in the order they are filled
    /// @return `this` for chaining
    public Options setCfPaths(List<DbPath> cfPaths) {
        Objects.requireNonNull(cfPaths, "cfPaths");
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment[] natives = new MemorySegment[cfPaths.size()];
            try {
                MemorySegment array = createDbPaths(arena, cfPaths, natives);
                MH_SET_CF_PATHS.invokeExact(ptr(), array, (long) natives.length);
                return this;
            } finally {
                destroyDbPaths(natives);
            }
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setCfPaths failed", t);
        }
    }

    /// Creates one native `rocksdb_dbpath_t` per path, recording each in `natives` so the caller can
    /// destroy them; RocksDB copies the paths by value inside the setter, so they only need to live
    /// until it returns.
    private static MemorySegment createDbPaths(Arena arena, List<DbPath> paths, MemorySegment[] natives) throws Throwable {
        MemorySegment array = arena.allocate(ValueLayout.ADDRESS, Math.max(1, paths.size()));
        for (int i = 0; i < natives.length; i++) {
            DbPath dbPath = Objects.requireNonNull(paths.get(i), "dbPaths element");
            natives[i] = (MemorySegment) MH_DBPATH_CREATE.invokeExact(
                    arena.allocateFrom(dbPath.path().toString()), dbPath.targetSize().toBytes());
            array.setAtIndex(ValueLayout.ADDRESS, i, natives[i]);
        }
        return array;
    }

    /// Runs from a `finally`, so it never throws — that would mask the exception being propagated —
    /// and keeps destroying the remaining paths after a failure, logging it instead.
    private static void destroyDbPaths(MemorySegment[] natives) {
        for (MemorySegment nativePath : natives) {
            if (nativePath == null) {
                continue;
            }
            try {
                MH_DBPATH_DESTROY.invokeExact(nativePath);
            } catch (Throwable t) {
                LOG.log(System.Logger.Level.ERROR, "rocksdb_dbpath_destroy failed", t);
            }
        }
    }

    /// Attaches a [SliceTransform] as the prefix extractor, enabling prefix-based Bloom filters
    /// (attach one via [BlockBasedTableOptions#setFilterPolicy(FilterPolicy)]) and prefix
    /// iteration.
    ///
    /// Changes the default seek behavior: with a prefix extractor set, iterators/seeks using a
    /// default [ReadOptions] may only return keys sharing the seek key's prefix instead of doing
    /// a full-order scan. Use [ReadOptions#setTotalOrderSeek(boolean)] to opt back into full
    /// ordering, or [ReadOptions#setPrefixSameAsStart(boolean)] to explicitly bound iteration to
    /// the seek key's prefix.
    ///
    /// Transfers ownership of `transform` to this Options; do not close it afterwards.
    ///
    /// @param transform the prefix extractor to attach; ownership is transferred
    /// @return `this` for chaining
    public Options setPrefixExtractor(SliceTransform transform) {
        try {
            MH_SET_PREFIX_EXTRACTOR.invokeExact(ptr(), transform.ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setPrefixExtractor failed", t);
        }
        transform.transferOwnership();
        return this;
    }

    /// Attaches a [RateLimiter] to throttle compaction and flush I/O.
    ///
    /// The rate limiter uses shared ownership: this call does not transfer
    /// ownership — both objects may be closed independently.
    ///
    /// @param rateLimiter the rate limiter to attach
    /// @return `this` for chaining
    public Options setRateLimiter(RateLimiter rateLimiter) {
        try {
            MH_SET_RATELIMITER.invokeExact(ptr(), rateLimiter.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setRateLimiter failed", t);
        }
    }

    /// Attaches a [WriteBufferManager] to control write buffer memory across column families.
    ///
    /// The write buffer manager uses shared ownership: this call does not transfer
    /// ownership — both objects may be closed independently.
    ///
    /// @param wbm the write buffer manager to attach
    /// @return `this` for chaining
    public Options setWriteBufferManager(WriteBufferManager wbm) {
        try {
            MH_SET_WRITE_BUFFER_MANAGER.invokeExact(ptr(), wbm.ptr());
            return this;
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setWriteBufferManager failed", t);
        }
    }

    /// Attaches a [MergeOperator] so `merge()` calls have a defined semantics for this column
    /// family. Without one configured, every `merge()` call fails with [RocksDBException].
    ///
    /// A [MergeOperator.Custom] transfers ownership: its `close()` becomes a no-op afterward.
    /// [MergeOperator#uint64Add()] holds no native handle and needs no ownership transfer.
    ///
    /// @param mergeOperator the merge operator to attach
    /// @return `this` for chaining
    public Options setMergeOperator(MergeOperator mergeOperator) {
        switch (mergeOperator) {
            case MergeOperator.Uint64Add u -> u.applyTo(ptr());
            case MergeOperator.Custom c -> c.applyTo(ptr());
        }
        return this;
    }

    /// Attaches a [CompactionFilter] that decides, per key-value pair, whether compaction keeps,
    /// drops, or rewrites it.
    ///
    /// Makes `compactionFilter` immortal: RocksDB keeps a raw pointer to it that nothing frees, and it has to
    /// outlive every database using these options, so it is never released and its `close()` does nothing. It
    /// can be attached to any number of options. Create it once and reuse it, see [CompactionFilter].
    ///
    /// @param compactionFilter the compaction filter to attach; it stays valid for the life of the JVM
    /// @return `this` for chaining
    public Options setCompactionFilter(CompactionFilter compactionFilter) {
        compactionFilter.applyTo(ptr());
        return this;
    }

    /// Attaches a [CompactionFilterFactory] that creates a fresh [CompactionFilter] for each
    /// compaction, instead of sharing one filter across every concurrent compaction.
    ///
    /// Transfers ownership: `factory`'s `close()` becomes a no-op afterward.
    ///
    /// @param factory the compaction filter factory to attach; ownership is transferred
    /// @return `this` for chaining
    public Options setCompactionFilterFactory(CompactionFilterFactory factory) {
        factory.applyTo(ptr());
        return this;
    }

    /// Attaches an [EventNotifier] that receives RocksDB's internal lifecycle events (flushes,
    /// compactions, external file ingestion, background errors, write stalls, memtable seals).
    ///
    /// May be called more than once; every attached notifier is dispatched to independently.
    ///
    /// @param notifier the callback to attach
    /// @return `this` for chaining
    public Options addEventListener(EventNotifier notifier) {
        EventNotifierBridge.attach(ptr(), notifier);
        return this;
    }

    // -----------------------------------------------------------------------
    // Temperature options
    // -----------------------------------------------------------------------

    /// Sets the temperature hint for metadata block-based tables (index, filter, etc.).
    /// EXPERIMENTAL. Default: [Temperature#UNKNOWN].
    ///
    /// @param temperature the temperature hint to use for metadata files
    /// @return `this` for chaining
    public Options setMetadataWriteTemperature(Temperature temperature) {
        NativeFields.setInt(MH_SET_METADATA_WRITE_TEMPERATURE, ptr(), temperature.getValue());
        return this;
    }

    /// Returns the temperature hint configured for metadata block-based tables.
    ///
    /// @return the active [Temperature] hint for metadata files
    public Temperature getMetadataWriteTemperature() {
        return Temperature.fromValue(NativeFields.getInt(MH_GET_METADATA_WRITE_TEMPERATURE, ptr()));
    }

    /// Sets the temperature hint for WAL files.
    /// EXPERIMENTAL. Default: [Temperature#UNKNOWN].
    ///
    /// @param temperature the temperature hint to use for WAL files
    /// @return `this` for chaining
    public Options setWalWriteTemperature(Temperature temperature) {
        NativeFields.setInt(MH_SET_WAL_WRITE_TEMPERATURE, ptr(), temperature.getValue());
        return this;
    }

    /// Returns the temperature hint configured for WAL files.
    ///
    /// @return the active [Temperature] hint for WAL files
    public Temperature getWalWriteTemperature() {
        return Temperature.fromValue(NativeFields.getInt(MH_GET_WAL_WRITE_TEMPERATURE, ptr()));
    }

    /// Sets the temperature hint for SST files placed on the last level.
    /// EXPERIMENTAL. Default: [Temperature#UNKNOWN].
    ///
    /// @param temperature the temperature hint to use for last-level files
    /// @return `this` for chaining
    public Options setLastLevelTemperature(Temperature temperature) {
        NativeFields.setInt(MH_SET_LAST_LEVEL_TEMPERATURE, ptr(), temperature.getValue());
        return this;
    }

    /// Returns the temperature hint configured for SST files on the last level.
    ///
    /// @return the active [Temperature] hint for last-level files
    public Temperature getLastLevelTemperature() {
        return Temperature.fromValue(NativeFields.getInt(MH_GET_LAST_LEVEL_TEMPERATURE, ptr()));
    }

    /// Sets the temperature hint used when a new SST file is written, for levels
    /// that don't otherwise have an explicit temperature configured.
    /// EXPERIMENTAL. Default: [Temperature#UNKNOWN].
    ///
    /// @param temperature the temperature hint to use for newly written files
    /// @return `this` for chaining
    public Options setDefaultWriteTemperature(Temperature temperature) {
        NativeFields.setInt(MH_SET_DEFAULT_WRITE_TEMPERATURE, ptr(), temperature.getValue());
        return this;
    }

    /// Returns the temperature hint configured for newly written SST files.
    ///
    /// @return the active default write [Temperature] hint
    public Temperature getDefaultWriteTemperature() {
        return Temperature.fromValue(NativeFields.getInt(MH_GET_DEFAULT_WRITE_TEMPERATURE, ptr()));
    }

    /// Sets the temperature hint assumed for existing SST files that have no
    /// temperature recorded in their metadata (e.g. files created before this
    /// option existed).
    /// EXPERIMENTAL. Default: [Temperature#UNKNOWN].
    ///
    /// @param temperature the fallback temperature hint for files without a recorded temperature
    /// @return `this` for chaining
    public Options setDefaultTemperature(Temperature temperature) {
        NativeFields.setInt(MH_SET_DEFAULT_TEMPERATURE, ptr(), temperature.getValue());
        return this;
    }

    /// Returns the fallback temperature hint for files without a recorded temperature.
    ///
    /// @return the active default [Temperature] hint
    public Temperature getDefaultTemperature() {
        return Temperature.fromValue(NativeFields.getInt(MH_GET_DEFAULT_TEMPERATURE, ptr()));
    }

    // -----------------------------------------------------------------------
    // Background jobs and file handles
    // -----------------------------------------------------------------------

    /// Maximum number of concurrent background flush and compaction jobs. Default: 2.
    ///
    /// @param jobs maximum number of concurrent background jobs
    /// @return `this` for chaining
    public Options setMaxBackgroundJobs(int jobs) {
        NativeFields.setInt(MH_SET_MAX_BACKGROUND_JOBS, ptr(), jobs);
        return this;
    }

    /// Returns the configured maximum number of concurrent background jobs.
    ///
    /// @return current maximum number of concurrent background jobs
    public int getMaxBackgroundJobs() {
        return NativeFields.getInt(MH_GET_MAX_BACKGROUND_JOBS, ptr());
    }

    /// Maximum number of open file handles RocksDB may keep cached across all SST files;
    /// `-1` means always keep every file open. Lowering this bounds file-descriptor usage at
    /// the cost of extra open/close syscalls under a large working set. Default: `-1`.
    ///
    /// @param files maximum number of open files, or `-1` for unlimited
    /// @return `this` for chaining
    public Options setMaxOpenFiles(int files) {
        NativeFields.setInt(MH_SET_MAX_OPEN_FILES, ptr(), files);
        return this;
    }

    /// Returns the configured maximum number of open file handles.
    ///
    /// @return current maximum number of open files, or `-1` if unlimited
    public int getMaxOpenFiles() {
        return NativeFields.getInt(MH_GET_MAX_OPEN_FILES, ptr());
    }

    /// Maximum number of threads used to open SST files in parallel when opening the DB.
    /// Higher values speed up startup with a large number of files at the cost of more
    /// concurrent I/O. Default: 16.
    ///
    /// @param threads maximum number of file-opening threads
    /// @return `this` for chaining
    public Options setMaxFileOpeningThreads(int threads) {
        NativeFields.setInt(MH_SET_MAX_FILE_OPENING_THREADS, ptr(), threads);
        return this;
    }

    /// Returns the configured maximum number of file-opening threads.
    ///
    /// @return current maximum number of file-opening threads
    public int getMaxFileOpeningThreads() {
        return NativeFields.getInt(MH_GET_MAX_FILE_OPENING_THREADS, ptr());
    }

    /// If `true`, hints the OS that file reads are random access (`POSIX_FADV_RANDOM`),
    /// disabling readahead for table files. Default: `true`.
    ///
    /// @param value `true` to advise the OS that reads are random access
    /// @return `this` for chaining
    public Options setAdviseRandomOnOpen(boolean value) {
        NativeFields.setBoolean(MH_SET_ADVISE_RANDOM_ON_OPEN, ptr(), value);
        return this;
    }

    /// Returns whether the OS is advised that reads are random access.
    ///
    /// @return `true` if the OS is advised that reads are random access
    public boolean getAdviseRandomOnOpen() {
        return NativeFields.getBoolean(MH_GET_ADVISE_RANDOM_ON_OPEN, ptr());
    }

    /// If `true`, skips updating per-column-family stats (e.g. number of files, levels) when
    /// opening the DB, shaving time off startup at the cost of stale stats until the first
    /// flush or compaction refreshes them. Default: `false`.
    ///
    /// @param value `true` to skip the stats update on open
    /// @return `this` for chaining
    public Options setSkipStatsUpdateOnDbOpen(boolean value) {
        NativeFields.setBoolean(MH_SET_SKIP_STATS_UPDATE_ON_DB_OPEN, ptr(), value);
        return this;
    }

    /// Returns whether the stats update on open is skipped.
    ///
    /// @return `true` if the stats update on open is skipped
    public boolean getSkipStatsUpdateOnDbOpen() {
        return NativeFields.getBoolean(MH_GET_SKIP_STATS_UPDATE_ON_DB_OPEN, ptr());
    }

    // -----------------------------------------------------------------------
    // Write-path tuning
    // -----------------------------------------------------------------------

    /// Which strategy RocksDB uses to prioritize which SST files to compact first within a
    /// level, per `c.h`'s anonymous `rocksdb_k_*_compaction_pri` enum (backed by C++'s
    /// `CompactionPri`).
    public enum CompactionPriority {
        /// The default: slightly prioritizes larger files, weighted down by their number of
        /// pending deletes.
        BY_COMPENSATED_SIZE(0),
        /// Compacts the file whose data was written longest ago first. Reduces write
        /// amplification.
        OLDEST_LARGEST_SEQ_FIRST(1),
        /// Compacts the file whose key range has gone longest without being pushed to the
        /// next level first. Reduces read amplification.
        OLDEST_SMALLEST_SEQ_FIRST(2),
        /// Compacts the file with the smallest ratio of overlapping-next-level-size to
        /// own-size first. Minimizes write amplification; a good default for most workloads.
        MIN_OVERLAPPING_RATIO(3),
        /// Keeps a per-level cursor and always compacts the file next to it, cycling through
        /// files in order rather than by a size/overlap heuristic.
        ROUND_ROBIN(4);

        final int value;

        CompactionPriority(int value) {
            this.value = value;
        }

        static CompactionPriority fromValue(int value) {
            return switch (value) {
                case 0 -> BY_COMPENSATED_SIZE;
                case 1 -> OLDEST_LARGEST_SEQ_FIRST;
                case 2 -> OLDEST_SMALLEST_SEQ_FIRST;
                case 3 -> MIN_OVERLAPPING_RATIO;
                case 4 -> ROUND_ROBIN;
                default -> throw new IllegalArgumentException("Unknown CompactionPriority value: " + value);
            };
        }
    }

    /// Applies a one-shot heuristic that derives several parallelism-related settings (e.g.
    /// background jobs, subcompactions, write-buffer count) from `totalThreads`, matching the
    /// number of cores available for RocksDB's own background work. Unlike the rest of this
    /// section, this has no matching getter: it's a write-only helper that fans out into other
    /// options rather than a single stored value.
    ///
    /// @param totalThreads number of threads to size background parallelism for
    /// @return `this` for chaining
    public Options increaseParallelism(int totalThreads) {
        try {
            MH_INCREASE_PARALLELISM.invokeExact(ptr(), totalThreads);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("increaseParallelism failed", t);
        }
        return this;
    }

    /// If `true`, allows out-of-order writes when there's no dependency on the sequence number
    /// order (e.g. no user-defined timestamps, no merge operator sensitive to write order).
    /// Improves write throughput on multi-core machines at the cost of that ordering guarantee.
    /// Default: `false`.
    ///
    /// @param value `true` to allow unordered writes
    /// @return `this` for chaining
    public Options setUnorderedWrite(boolean value) {
        NativeFields.setBoolean(MH_SET_UNORDERED_WRITE, ptr(), value);
        return this;
    }

    /// Returns whether unordered writes are allowed.
    ///
    /// @return `true` if unordered writes are allowed
    public boolean getUnorderedWrite() {
        return NativeFields.getBoolean(MH_GET_UNORDERED_WRITE, ptr());
    }

    /// Threshold of bytes written before RocksDB forces an `fsync` on the currently active SST
    /// file, smoothing out I/O instead of a single large sync at file close. `0` disables this
    /// smoothing. Default: 0.
    ///
    /// @param size byte threshold that triggers an intermediate `fsync`, or a zero-byte
    ///             [MemorySize] to disable
    /// @return `this` for chaining
    public Options setBytesPerSync(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_BYTES_PER_SYNC, ptr(), size);
        return this;
    }

    /// Returns the configured `fsync` byte threshold.
    ///
    /// @return current byte threshold that triggers an intermediate `fsync`
    public MemorySize getBytesPerSync() {
        return NativeFields.getMemorySize(MH_GET_BYTES_PER_SYNC, ptr());
    }

    /// If `true`, uses `O_DIRECT` for user reads, bypassing the OS page cache. Default: `false`.
    ///
    /// @param value `true` to use direct I/O for reads
    /// @return `this` for chaining
    public Options setUseDirectReads(boolean value) {
        NativeFields.setBoolean(MH_SET_USE_DIRECT_READS, ptr(), value);
        return this;
    }

    /// Returns whether direct I/O is used for reads.
    ///
    /// @return `true` if direct I/O is used for reads
    public boolean getUseDirectReads() {
        return NativeFields.getBoolean(MH_GET_USE_DIRECT_READS, ptr());
    }

    /// Enables or disables memory-mapped reads.
    ///
    /// @param value `true` to allow memory-mapped reads
    /// @return `this` for chaining
    public Options setAllowMmapReads(boolean value) {
        NativeFields.setBoolean(MH_SET_ALLOW_MMAP_READS, ptr(), value);
        return this;
    }

    /// Returns whether memory-mapped reads are allowed.
    ///
    /// @return `true` if memory-mapped reads are allowed
    public boolean getAllowMmapReads() {
        return NativeFields.getBoolean(MH_GET_ALLOW_MMAP_READS, ptr());
    }

    /// Enables or disables memory-mapped writes.
    ///
    /// @param value `true` to allow memory-mapped writes
    /// @return `this` for chaining
    public Options setAllowMmapWrites(boolean value) {
        NativeFields.setBoolean(MH_SET_ALLOW_MMAP_WRITES, ptr(), value);
        return this;
    }

    /// Returns whether memory-mapped writes are allowed.
    ///
    /// @return `true` if memory-mapped writes are allowed
    public boolean getAllowMmapWrites() {
        return NativeFields.getBoolean(MH_GET_ALLOW_MMAP_WRITES, ptr());
    }

    /// If `true`, uses `O_DIRECT` for flush and compaction output, bypassing the OS page cache.
    /// Default: `false`.
    ///
    /// @param value `true` to use direct I/O for flush and compaction
    /// @return `this` for chaining
    public Options setUseDirectIoForFlushAndCompaction(boolean value) {
        NativeFields.setBoolean(MH_SET_USE_DIRECT_IO_FOR_FLUSH_AND_COMPACTION, ptr(), value);
        return this;
    }

    /// Returns whether direct I/O is used for flush and compaction output.
    ///
    /// @return `true` if direct I/O is used for flush and compaction output
    public boolean getUseDirectIoForFlushAndCompaction() {
        return NativeFields.getBoolean(MH_GET_USE_DIRECT_IO_FOR_FLUSH_AND_COMPACTION, ptr());
    }

    /// Sets which strategy RocksDB uses to prioritize files for compaction within a level.
    /// Default: [CompactionPriority#BY_COMPENSATED_SIZE].
    ///
    /// @param priority the compaction priority strategy to use
    /// @return `this` for chaining
    public Options setCompactionPriority(CompactionPriority priority) {
        NativeFields.setInt(MH_SET_COMPACTION_PRI, ptr(), priority.value);
        return this;
    }

    /// Returns the configured compaction priority strategy.
    ///
    /// @return current compaction priority strategy
    public CompactionPriority getCompactionPriority() {
        return CompactionPriority.fromValue(NativeFields.getInt(MH_GET_COMPACTION_PRI, ptr()));
    }

    /// Sets the compression algorithm for the bottommost level only, overriding
    /// [#setCompression] there -- typically a stronger/slower algorithm (e.g.
    /// [CompressionType#ZSTD]) since the bottommost level holds the most data and is
    /// compacted least often.
    ///
    /// @param type the compression algorithm to use for the bottommost level
    /// @return `this` for chaining
    /// @throws UnsupportedOperationException if `type` isn't supported by the bundled native library on this platform
    public Options setBottommostCompressionType(CompressionType type) {
        if (!type.isSupported()) {
            throw new UnsupportedOperationException(type + " compression is not supported by the bundled native library on this platform");
        }
        NativeFields.setInt(MH_SET_BOTTOMMOST_COMPRESSION, ptr(), type.getValue());
        return this;
    }

    /// Returns the compression algorithm configured for the bottommost level.
    ///
    /// @return the active bottommost-level compression type
    public CompressionType getBottommostCompressionType() {
        return CompressionType.fromValue(NativeFields.getInt(MH_GET_BOTTOMMOST_COMPRESSION, ptr()));
    }

    // -----------------------------------------------------------------------
    // Memtable tuning
    // -----------------------------------------------------------------------
    //
    // Applies to the memtable's own bloom filter and arena allocation, independent of which
    // memtable factory is selected below (default SkipList, hash-skiplist, or hash-linklist).

    /// Builds a bloom filter inside the memtable itself, sized as this fraction of the write
    /// buffer, keyed by [#setPrefixExtractor]'s prefix -- speeds up prefix `Seek()` against the
    /// still-unflushed memtable, the memtable-side counterpart to what
    /// [#setHashSkipListMemTableFactory]/[#setHashLinkListMemTableFactory] do for the memtable's
    /// own lookup structure. `0` disables it. Requires a prefix extractor to be set. Default: 0.
    ///
    /// @param ratio memtable bloom filter size as a fraction of the write buffer, or `0` to disable
    /// @return `this` for chaining
    public Options setMemtablePrefixBloomSizeRatio(double ratio) {
        NativeFields.setDouble(MH_SET_MEMTABLE_PREFIX_BLOOM_SIZE_RATIO, ptr(), ratio);
        return this;
    }

    /// Returns the configured memtable bloom filter size ratio.
    ///
    /// @return current memtable bloom filter size ratio, or `0` if disabled
    public double getMemtablePrefixBloomSizeRatio() {
        return NativeFields.getDouble(MH_GET_MEMTABLE_PREFIX_BLOOM_SIZE_RATIO, ptr());
    }

    /// If `true`, [#setMemtablePrefixBloomSizeRatio]'s memtable bloom filter also indexes whole
    /// keys, not just prefixes -- speeds up exact `Get()`s against the memtable in addition to
    /// prefix `Seek()`s. Has no effect unless a memtable prefix bloom filter is configured.
    /// Default: `false`.
    ///
    /// @param value `true` to also index whole keys in the memtable bloom filter
    /// @return `this` for chaining
    public Options setMemtableWholeKeyFiltering(boolean value) {
        NativeFields.setBoolean(MH_SET_MEMTABLE_WHOLE_KEY_FILTERING, ptr(), value);
        return this;
    }

    /// Returns whether the memtable bloom filter also indexes whole keys.
    ///
    /// @return `true` if the memtable bloom filter also indexes whole keys
    public boolean getMemtableWholeKeyFiltering() {
        return NativeFields.getBoolean(MH_GET_MEMTABLE_WHOLE_KEY_FILTERING, ptr());
    }

    /// Size of the huge-page TLB to allocate the memtable's arena from, independent of which
    /// memtable factory is selected. `0` allocates from regular `malloc` instead. Requires the
    /// OS to have huge pages reserved (e.g. `sysctl -w vm.nr_hugepages=20` on Linux).
    /// Default: 0 (disabled).
    ///
    /// @param size huge-page TLB byte size, or a zero-byte [MemorySize] to disable
    /// @return `this` for chaining
    public Options setMemtableHugePageSize(MemorySize size) {
        NativeFields.setMemorySize(MH_SET_MEMTABLE_HUGE_PAGE_SIZE, ptr(), size);
        return this;
    }

    /// Returns the configured memtable huge-page TLB size.
    ///
    /// @return current memtable huge-page TLB byte size, or zero if disabled
    public MemorySize getMemtableHugePageSize() {
        return NativeFields.getMemorySize(MH_GET_MEMTABLE_HUGE_PAGE_SIZE, ptr());
    }

    /// Controls memory locality of the memtable's bloom filter bits: `0` disables locality
    /// grouping; higher values group more of a key's bloom bits into the same cache line, at
    /// the cost of a slightly higher false-positive rate. Default: 0.
    ///
    /// @param locality bloom filter memory locality level, or `0` to disable
    /// @return `this` for chaining
    public Options setBloomLocality(int locality) {
        NativeFields.setInt(MH_SET_BLOOM_LOCALITY, ptr(), locality);
        return this;
    }

    /// Returns the configured bloom filter memory locality level.
    ///
    /// @return current bloom filter memory locality level, or `0` if disabled
    public int getBloomLocality() {
        return NativeFields.getInt(MH_GET_BLOOM_LOCALITY, ptr());
    }

    /// Forces a memtable flush once a single iterator operation (`SeekToFirst()`, `Seek()` or
    /// `Next()`) scans this many invisible entries (tombstones or hidden puts) from the active
    /// memtable. Reduces the cost of scanning through a large number of dead entries in range-scan-heavy
    /// workloads. Only forward scans are covered, and tailing iterators are not affected yet.
    /// Consider enabling deletion-triggered compaction alongside this option, to compact away
    /// tombstones once the memtable is flushed. `0` disables the trigger. Default: 0.
    ///
    /// @param trigger number of invisible entries per operation that triggers a flush, or `0` to disable
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `trigger` is negative
    public Options setMemtableOpScanFlushTrigger(int trigger) {
            if (trigger < 0) {
                    throw new IllegalArgumentException("memtableOpScanFlushTrigger must not be negative: " + trigger);
            }
            NativeFields.setInt(MH_SET_MEMTABLE_OP_SCAN_FLUSH_TRIGGER, ptr(), trigger);
            return this;
    }

    /// Returns the configured per-operation scan flush trigger.
    ///
    /// @return invisible entries per operation that trigger a flush, or `0` if disabled
    public int getMemtableOpScanFlushTrigger() {
            return NativeFields.getInt(MH_GET_MEMTABLE_OP_SCAN_FLUSH_TRIGGER, ptr());
    }

    /// Like [#setMemtableOpScanFlushTrigger], but applied to the average number of invisible
    /// entries scanned from the active memtable per `Next()` call between `Seek()`s (or until
    /// the iterator is destroyed). Only takes effect once at least
    /// [#setMemtableOpScanFlushTrigger] invisible entries have been scanned within the window,
    /// so it is only effective when that option is also set. Should be set lower than
    /// [#setMemtableOpScanFlushTrigger]. `0` disables the trigger. Default: 0.
    ///
    /// @param trigger average invisible entries per operation that triggers a flush, or `0` to disable
    /// @return `this` for chaining
    /// @throws IllegalArgumentException if `trigger` is negative
    public Options setMemtableAvgOpScanFlushTrigger(int trigger) {
            if (trigger < 0) {
                    throw new IllegalArgumentException("memtableAvgOpScanFlushTrigger must not be negative: " + trigger);
            }
            NativeFields.setInt(MH_SET_MEMTABLE_AVG_OP_SCAN_FLUSH_TRIGGER, ptr(), trigger);
            return this;
    }

    /// Returns the configured average-per-operation scan flush trigger.
    ///
    /// @return average invisible entries per operation that trigger a flush, or `0` if disabled
    public int getMemtableAvgOpScanFlushTrigger() {
            return NativeFields.getInt(MH_GET_MEMTABLE_AVG_OP_SCAN_FLUSH_TRIGGER, ptr());
    }

    // -----------------------------------------------------------------------
    // Memtable factory
    // -----------------------------------------------------------------------
    //
    // Selects the in-memory representation backing the active memtable, replacing the default
    // SkipList. Each factory is a one-shot selection with no matching getter -- like
    // setTableFormatConfig, c.h exposes no way to read back which memtable factory is
    // currently configured.

    /// Selects a hash-table-of-skiplists memtable, indexed by [#setPrefixExtractor]'s prefix.
    /// Speeds up prefix `Seek()` at the cost of full-key iteration order across different
    /// prefixes. Requires a prefix extractor to be set; behaves like the default SkipList
    /// memtable otherwise.
    ///
    /// @param bucketCount       number of hash buckets
    /// @param height            skiplist height for each bucket
    /// @param branchingFactor   skiplist branching factor for each bucket
    /// @return `this` for chaining
    public Options setHashSkipListMemTableFactory(long bucketCount, int height, int branchingFactor) {
        try {
            MH_SET_HASH_SKIP_LIST_REP.invokeExact(ptr(), bucketCount, height, branchingFactor);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setHashSkipListMemTableFactory failed", t);
        }
        return this;
    }

    /// Selects a hash-table-of-sorted-linked-lists memtable, indexed by [#setPrefixExtractor]'s
    /// prefix. Lighter-weight than [#setHashSkipListMemTableFactory] per bucket, at the cost of
    /// O(n) insertion within a bucket instead of O(log n). Requires a prefix extractor to be
    /// set; behaves like the default SkipList memtable otherwise.
    ///
    /// @param bucketCount number of hash buckets
    /// @return `this` for chaining
    public Options setHashLinkListMemTableFactory(long bucketCount) {
        try {
            MH_SET_HASH_LINK_LIST_REP.invokeExact(ptr(), bucketCount);
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setHashLinkListMemTableFactory failed", t);
        }
        return this;
    }

    /// Selects a plain vector memtable: appends writes to an unsorted vector and only sorts on
    /// flush. Useful for bulk-loading workloads with few reads against the active memtable, since
    /// it avoids the SkipList's per-insert ordering cost; degrades to a linear scan for any read
    /// or iteration issued before the next flush.
    ///
    /// @return `this` for chaining
    public Options setVectorMemTableFactory() {
        try {
            MH_SET_MEMTABLE_VECTOR_REP.invokeExact(ptr());
        } catch (Throwable t) {
            throw NativeCalls.wrapInvokeFailure("setVectorMemTableFactory failed", t);
        }
        return this;
    }

    @Override
    protected void tryClose(MemorySegment ptr) throws Throwable {
        MH_DESTROY.invokeExact(ptr);
    }

    private static void requirePositive(String field, MemorySize size) {
        if (size.equals(MemorySize.ZERO)) {
            // zero makes RocksDB's level sizing loop forever on the first flush
            throw new IllegalArgumentException(field + " must be positive: " + size);
        }
    }
}
