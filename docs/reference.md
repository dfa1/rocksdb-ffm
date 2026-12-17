# Reference

What exists and what it accepts. Look here for artifacts, classes, options, enums, and feature
status.

For task-oriented usage see [how-to.md](how-to.md); for design rationale see
[explanation.md](explanation.md). Method-level detail (parameters, exceptions, units) lives in the
Javadoc of each class; this page is the map.

- [Artifacts](#artifacts)
- [Entry points](#entry-points)
- [DB types](#db-types)
- [Key/value operations](#keyvalue-operations)
- [Options](#options)
- [Table options, caches, filters](#table-options-caches-filters)
- [WriteBatch](#writebatch)
- [Iterators](#iterators)
- [Snapshots](#snapshots)
- [Transactions](#transactions)
- [Column families](#column-families)
- [Backup, checkpoint, ingest](#backup-checkpoint-ingest)
- [WAL](#wal)
- [Compaction and background jobs](#compaction-and-background-jobs)
- [Observability](#observability)
- [Domain types](#domain-types)
- [Enums](#enums)
- [Feature status](#feature-status)
- [C API gaps](c-api-gaps.md)

---

## Artifacts

Group id `io.github.dfa1`. Import the BOM once and omit versions everywhere else.

| Artifact                             | Contents                                     |
|:-------------------------------------|:---------------------------------------------|
| `rocksdbffm-bom`                     | Version management (`<type>pom</type>`, `<scope>import</scope>`) |
| `rocksdbffm-core`                    | Pure Java — the entire API                   |
| `rocksdbffm-tool-ldb`                | `LdbTool` (offline DB inspection/admin) + `java -jar` CLI passthrough to bundled `ldb` |
| `rocksdbffm-tool-sstdump`            | `SstDumpTool` (single SST file inspection) + `java -jar` CLI passthrough to bundled `sst_dump` |
| `rocksdbffm-micrometer`              | `RocksDBMetrics`, a Micrometer `MeterBinder` for statistics and properties (beta) |
| `rocksdbffm-native-osx-aarch64`      | `librocksdb.dylib` for macOS on Apple silicon, plus `ldb`/`sst_dump` binaries and their `librocksdb_tools.dylib` |
| `rocksdbffm-native-linux-x86_64`     | `librocksdb.so` for Linux x86-64, plus `ldb`/`sst_dump` binaries and their `librocksdb_tools.so` |
| `rocksdbffm-native-linux-aarch64`    | `librocksdb.so` for Linux aarch64, plus `ldb`/`sst_dump` binaries and their `librocksdb_tools.so` |
| `rocksdbffm-native-windows-x86_64`   | `librocksdb.dll` for Windows x86-64, plus statically-linked `ldb.exe`/`sst_dump.exe` |
| `rocksdbffm-native-windows-aarch64`  | `librocksdb.dll` for Windows aarch64, plus statically-linked `ldb.exe`/`sst_dump.exe` |

Depend on `rocksdbffm-core` plus one native artifact per platform you ship to; declaring several is
normal and the loader picks the matching one at startup. Gradle:

```kotlin
implementation(platform("io.github.dfa1:rocksdbffm-bom:0.20"))
implementation("io.github.dfa1:rocksdbffm-core")
runtimeOnly("io.github.dfa1:rocksdbffm-native-linux-x86_64")
```

**Requirements:** JDK 25+. Launch with `--enable-native-access=ALL-UNNAMED` to silence the JDK's
restricted-method warning.

**SBOM:** a CycloneDX SBOM is published with every release. PURL:
`pkg:maven/io.github.dfa1/rocksdbffm-core@0.20`, which SCA tools (Syft, Grype, Trivy, osv.dev,
GitHub Advisory DB) use to identify the artifact.

## Entry points

Every database is opened through a static factory on `RocksDB`. There is no public constructor
anywhere in the library.

Column families are not a separate method name — every factory that supports them takes
`List<ColumnFamilyDescriptor>` as an overload of the plain form (`openTtl` reads each family's TTL from its descriptor).
The returned database owns the column family handles: `getColumnFamily(ColumnFamilyName)` and
`getColumnFamilies()` look them up.

| Factory                                                                       | Column families? | Returns                   |
|:------------------------------------------------------------------------------|:-----------------|:--------------------------|
| `openReadWrite(Path)` / `(Path, Options)`                                      | yes               | `ReadWriteDB`             |
| `openReadOnly(Path)` / `(Path, Options)` / `(Path, Options, boolean errorIfWalFileExists)` | yes  | `ReadOnlyDB`  |
| `openTtl(Path, Duration)` / `(Path, Options, Duration)`                        | yes               | `TtlDB`                   |
| `openSecondary(Path primary, Path secondary, Options)`                         | yes               | `SecondaryDB`             |
| `openTransaction(Path, Options, TransactionDBOptions)`                         | yes               | `TransactionDB`           |
| `openOptimistic(Path, Options)`                                                | yes               | `OptimisticTransactionDB` |
| `listColumnFamilies(Path, Options)`                                            | —                 | `List<ColumnFamilyName>`  |

The `Path`-only forms use default options, so they fail if the database does not exist. To create it, pass
`Options` with `setCreateIfMissing(true)`.
| `loadLatestOptions(Path, boolean ignoreUnknownOptions)` / `(…, Env, Cache)`    | —                 | `LoadedOptions`           |

## DB types

Each type exposes only the operations that are valid for it — see
[explanation.md#only-valid-operations](explanation.md#only-valid-operations).

| Type                      | Write | Read | Iterate | Snapshot | Flush | Compact | Ingest | CF  |
|:--------------------------|:-----:|:----:|:-------:|:--------:|:-----:|:-------:|:------:|:---:|
| `ReadWriteDB`             |  ✅   |  ✅  |   ✅    |    ✅    |  ✅   |   ✅    |   ✅   | ✅  |
| `ReadOnlyDB`              |  —    |  ✅  |   ✅    |    ✅    |  —    |   —     |   —    | ✅  |
| `TtlDB`                   |  ✅   |  ✅  |   ✅    |    ✅    |  ✅   |   ✅    |   ✅   | ✅  |
| `SecondaryDB`             |  —    |  ✅  |   ✅    |    ✅    |  —    |   —     |   —    | ✅  |
| `TransactionDB`           |  ✅   |  ✅  |   ✅    |    ✅    |  ✅   |   ✅    |   —    | ✅  |
| `OptimisticTransactionDB` |  ✅   |  ✅  |   ✅    |    ✅    |  ✅   |   ✅    |   ✅   | ✅  |

`SecondaryDB` adds `tryCatchUpWithPrimary()`. `TtlDB` adds `getTtl()` (the TTL passed to the single-TTL open; empty for the per-column-family open). `TransactionDB` and
`OptimisticTransactionDB` add `beginTransaction(...)`.

## Key/value operations

Three tiers everywhere, differing only in how bytes cross the boundary:

| Tier            | Write                                     | Read                                        | Cost                                    |
|:----------------|:------------------------------------------|:--------------------------------------------|:----------------------------------------|
| `byte[]`        | `put(byte[], byte[])`                     | `byte[] get(byte[])` — `null` if absent     | Allocates + copies both ways            |
| `ByteBuffer`    | `put(ByteBuffer, ByteBuffer)`             | `CopyResult get(ByteBuffer, ByteBuffer dst)`| One copy into your buffer; use direct buffers |
| `MemorySegment` | `put(MemorySegment, MemorySegment)`       | `CopyResult get(MemorySegment, MemorySegment dst)` | One copy; you own the arena      |

Other read/write methods on the read-write types:

| Method                                              | Notes                                                       |
|:----------------------------------------------------|:------------------------------------------------------------|
| `delete(key)`                                       | All three tiers                                              |
| `deleteRange(startKey, endKey)`                     | All three tiers; end key exclusive; one tombstone            |
| `keyMayExist(key)` / `keyMayExist(ReadOptions, key)`| Bloom-filter probe; `false` is definitive, `true` is a maybe |
| `get(ReadOptions, byte[])`                          | Read through a snapshot                                      |
| `write(WriteBatch)` / `write(Arena, WriteBatch)`    | Atomic apply                                                 |
| `put(Arena, ...)`                                   | Reuse a caller-supplied arena instead of an internal one     |

### Ignored return values

Read methods whose result must not be dropped are annotated with
`javax.annotation.CheckReturnValue` (JSR-305, `com.google.code.findbugs:jsr305`): the
`CopyResult`-returning `get` and `getForUpdate` overloads, `keyMayExist`, and
`RocksIterator.key(ByteBuffer)` / `value(ByteBuffer)`. Fluent option setters are not
annotated, since ignoring their return value is correct.

```java
db.get(key, valueBuffer);   // CopyResult discarded: a miss looks like a successful copy
```

The dependency has `provided` scope, so it is not added to the consumer's classpath and
`rocksdbffm-core` still has no compile-scope dependencies. The annotation is kept in the
class files, where tools that recognise it (for example Sonar rule `java:S2201`, or an IDE
inspection) can read it. The library only marks the methods; whether a dropped result
fails the build is up to the consumer's own tooling.
## Options

`Options.newOptions()`; all setters return `this`. Only read during `open` — close it afterwards.

| Method                                     | Type                    |
|:-------------------------------------------|:------------------------|
| `setCreateIfMissing` / `getCreateIfMissing` | `boolean`               |
| `setCompression` / `getCompression`         | `CompressionType`       |
| `setTableFormatConfig`                      | `BlockBasedTableOptions` (ownership transferred) |
| `enableStatistics`, `setStatisticsLevel` / `getStatisticsLevel` | `StatsLevel` |
| `getStatisticsString`, `getTickerCount(TickerType)`, `getHistogramData(HistogramType, StatisticsHistogramData)` | — |
| `setInfoLog`, `setInfoLogLevel` / `getInfoLogLevel` | `Logger`, `LogLevel` |
| `setEnv`                                    | `Env`                   |
| `setRateLimiter`                            | `RateLimiter`           |
| `setWriteBufferManager`                     | `WriteBufferManager`    |
| `setDbPaths(List<DbPath>)` / `setCfPaths(List<DbPath>)` | `DbPath` (no getters in the C API) |
| `withOverrides(String)` / `copy()`          | `Options` (new instance; string uses `key=value;key=value` syntax) |
| `setEnforceWriteBufferManagerDuringRecovery` / `getEnforceWriteBufferManagerDuringRecovery` | `boolean` (default `true`) |
| `setSstFileManager`                         | `SstFileManager`        |
| `setMetadataWriteTemperature` / `getMetadataWriteTemperature` | `Temperature` |
| `setWalWriteTemperature` / `getWalWriteTemperature` | `Temperature`   |
| `setLastLevelTemperature` / `getLastLevelTemperature` | `Temperature` |
| `setDefaultWriteTemperature` / `getDefaultWriteTemperature` | `Temperature` |
| `setDefaultTemperature` / `getDefaultTemperature` | `Temperature`      |

LSM shape and compaction triggers (each with a matching getter; defaults match upstream RocksDB —
64 MiB write buffer, 7 levels, compact level 0 at 4 files, slow writes at 20 files, stop writes at
36 files, 64 MiB target file size, 256 MiB base level size, auto-compaction enabled). RocksDB
requires `stop >= slowdown >= compaction trigger` and silently raises whichever value is too low
to satisfy it:

| Method                                | Type          |
|:---------------------------------------|:--------------|
| `setWriteBufferSize`                   | `MemorySize`  |
| `setNumLevels`                         | `int`         |
| `setLevel0FileNumCompactionTrigger`    | `int`         |
| `setLevel0SlowdownWritesTrigger`       | `int`         |
| `setLevel0StopWritesTrigger`           | `int`         |
| `setTargetFileSizeBase`                | `MemorySize`  |
| `setMaxBytesForLevelBase`              | `MemorySize`  |
| `setMaxWriteBufferNumber`              | `int`         |
| `setDisableAutoCompactions`            | `boolean`     |

Background jobs and file handles (each with a matching getter):

| Method                              | Type          |
|:-------------------------------------|:--------------|
| `setMaxBackgroundJobs`               | `int`         |
| `setMaxOpenFiles`                    | `int`         |
| `setMaxFileOpeningThreads`           | `int`         |
| `setAdviseRandomOnOpen`              | `boolean`     |
| `setSkipStatsUpdateOnDbOpen`         | `boolean`     |
| `setTrackOptionsFileNumberInManifest` | `boolean` (experimental, default `false`) |

Write-path tuning (each with a matching getter, except `increaseParallelism`, a one-shot helper
with no stored value to read back):

| Method                                          | Type                        |
|:-------------------------------------------------|:----------------------------|
| `increaseParallelism`                            | `int` (no getter)           |
| `setUnorderedWrite`                              | `boolean`                   |
| `setBytesPerSync`                                | `MemorySize`                |
| `setUseDirectReads`                              | `boolean`                   |
| `setAllowMmapReads` / `getAllowMmapReads`        | `boolean`                   |
| `setAllowMmapWrites` / `getAllowMmapWrites`      | `boolean`                   |
| `setUseDirectIoForFlushAndCompaction`            | `boolean`                   |
| `setCompactionPriority` / `getCompactionPriority`| `Options.CompactionPriority`|
| `setBottommostCompressionType`                   | `CompressionType`           |

`setAllowMmapReads` enables memory-mapped reads and is required when reading
Cuckoo-table SST files. `setAllowMmapWrites` controls memory-mapped writes.

Memtable tuning (each with a matching getter; applies regardless of which memtable factory below
is selected):

| Method                                | Type          |
|:---------------------------------------|:--------------|
| `setMemtablePrefixBloomSizeRatio`      | `double`      |
| `setMemtableWholeKeyFiltering`         | `boolean`     |
| `setMemtableHugePageSize`              | `MemorySize`  |
| `setBloomLocality`                     | `int`         |

Memtable factory (no getter — `c.h` exposes no way to read back which factory is configured,
same as `setTableFormatConfig`):

| Method                              | Type                    |
|:-------------------------------------|:------------------------|
| `setHashSkipListMemTableFactory`     | `long, int, int`        |
| `setHashLinkListMemTableFactory`     | `long`                  |
| `setVectorMemTableFactory`           | — (no parameters)       |

Blob options (apply to any open variant, per column family via `ColumnFamilyDescriptor` options; each with a matching getter):

| Method                         | Type                    |
|:-------------------------------|:------------------------|
| `setEnableBlobFiles`           | `boolean`               |
| `setMinBlobSize`               | `MemorySize`            |
| `setBlobFileSize`              | `MemorySize`            |
| `setBlobCompressionType`       | `CompressionType`       |
| `setEnableBlobGc`              | `boolean`               |
| `setBlobGcAgeCutoff`           | `Ratio`                 |
| `setBlobGcForceThreshold`      | `Ratio`                 |
| `setBlobCompactionReadaheadSize` | `MemorySize`          |
| `setBlobFileStartingLevel`     | `int`                   |
| `setBlobCache`                 | `Cache`                 |
| `setPrepopulateBlobCache`      | `PrepopulateBlobCache`  |

Per-call options:

| Class                            | Factory                                 | Setters                                                     |
|:---------------------------------|:----------------------------------------|:------------------------------------------------------------|
| `ReadOptions`                    | `newReadOptions()`                      | `setSnapshot(Snapshot)`, `setVerifyChecksums`, `setFillCache`, `setPinData`, `setTailing`, `setTotalOrderSeek`, `setAutoPrefixMode`, `setPrefixSameAsStart`, `setReadaheadSize(MemorySize)`, `setIterateLowerBound`/`setIterateUpperBound` (byte[]/ByteBuffer/MemorySegment), `setRequestId(String)` |
| `WriteOptions`                   | `newWriteOptions()`                     | `setSync`, `setDisableWal`, `setIgnoreMissingColumnFamilies`, `setNoSlowdown`, `setLowPri`, `setMemtableInsertHintPerBatch`, `setRateLimiterPriority(IOPriority)`, `setIoActivity(IOActivity)` |
| `FlushOptions`                   | `newFlushOptions()`                     | `setWait(boolean)` / `isWait()`                             |
| `CompactOptions`                 | `newCompactOptions()`                   | `setExclusiveManualCompaction`, `setBottommostLevelCompaction`, `setChangeLevel`, `setTargetLevel` |
| `WaitForCompactOptions`          | `create()`                              | `setAbortOnPause`, `setFlush`, `setCloseDb`, `setTimeout(Duration)` |
| `IngestExternalFileOptions`      | `newIngestExternalFileOptions()`        | `setMoveFiles`, `setSnapshotConsistency`, `setAllowGlobalSeqno`, `setAllowBlockingFlush`, `setIngestBehind`, `setFailIfNotBottommostLevel` |
| `TransactionDBOptions`           | `newTransactionDBOptions()`             | `setMaxNumLocks(long)`, `setMaxNumDeadlocks(int)`, `setNumStripes(long)`, `setTransactionLockTimeout(Duration)`, `setDefaultLockTimeout(Duration)`, `setWritePolicy(WritePolicy)`, `setRollbackMergeOperands`, `setUsePerKeyPointLockMgr`, `setSkipConcurrencyControl`, `setDefaultWriteBatchFlushThreshold(MemorySize)`, `setEnableUdtValidation`, `setTxnCommitBypassMemtableThreshold(int)` |
| `TransactionOptions`             | `newTransactionOptions()`               | `setSetSnapshot`, `setDeadlockDetect`, `setLockTimeout(Duration)` |
| `OptimisticTransactionOptions`   | `newOptimisticTransactionOptions()`     | `setSetSnapshot`                                            |
| `RestoreOptions`                 | `create()`                              | `setKeepLogFiles(boolean)`                                  |

## Table options, caches, filters

`BlockBasedTableOptions.newBlockBasedConfig()`:

| Method                        | Type                                 |
|:------------------------------|:-------------------------------------|
| `setBlockSize`                | `MemorySize`                         |
| `setBlockCache`               | `Cache` (ownership transferred)      |
| `setNoBlockCache`             | `boolean`                            |
| `setFilterPolicy`             | `FilterPolicy` (ownership transferred) |
| `setCacheIndexAndFilterBlocks`| `boolean`                            |
| `setIndexType`                | `BlockBasedTableOptions.IndexType`   |
| `setFormatVersion`            | `BlockBasedTableOptions.FormatVersion` |
| `setWholeKeyFiltering`        | `boolean`                            |
| `setPartitionFilters`         | `boolean`                            |
| `setOptimizeFiltersForMemory` | `boolean`                            |
| `setDecouplePartitionedFilters` | `boolean`                           |
| `setDataBlockHashTableUtilRatio` | `double`                          |
| `setIndexShortening`          | `BlockBasedTableOptions.IndexShorteningMode` |
| `setIndexBlockSearchType`     | `BlockBasedTableOptions.IndexSearchType` |
| `setDataBlockIndexType`       | `BlockBasedTableOptions.DataBlockIndexType` |
| `setOptimizeKeyCommonPrefix`  | `BlockBasedTableOptions.OptimizeKeyCommonPrefix` |
| `setEnableIndexCompression`   | `boolean`                            |
| `setUniformCvThreshold`       | `double`                             |
| `setChecksumType`             | `BlockBasedTableOptions.ChecksumType` |
| `setVerifyCompression`        | `boolean`                            |
| `setDetectFilterConstructCorruption` | `boolean`                      |
| `setReadAmpBytesPerBit`       | `int`                                |
| `setBlockAlign`               | `boolean`                            |
| `setSuperBlockAlignmentSize`  | `MemorySize`                         |
| `setSuperBlockAlignmentSpaceOverheadRatio` | `long` (divisor, not a `Ratio` — see below) |
| `setPrepopulateBlockCache`    | `BlockBasedTableOptions.PrepopulateBlockCache` |
| `setUserDefinedIndexFactoryFromString`/`clearUserDefinedIndexFactory`/`getUserDefinedIndexFactoryName` | `String` |

`setSuperBlockAlignmentSpaceOverheadRatio` looks like a `[0.0, 1.0]` ratio from its name, but
RocksDB's own field is a divisor with a default of `128` (max padding = alignment size / ratio),
so it's mapped to a plain `long` rather than this project's `Ratio` type, which would reject the
documented default outright. The UDI (`UserDefinedIndexFactory`) trio activates a factory already
registered and self-linked into the loaded native library, by name — not a way to supply a custom
Java-implemented index; the C API has no hook for that (see [c-api-gaps.md](c-api-gaps.md)).

`CuckooTableOptions.newCuckooTableOptions()` — hash-based SST format for fixed-size keys and
point lookups (no range scans), attached via `Options.setTableFormatConfig(CuckooTableOptions)`:

| Method                     | Type      | Default |
|:---------------------------|:----------|:--------|
| `setHashTableRatio`        | `Ratio`   | `0.9`   |
| `setMaxSearchDepth`        | `int`     | `100`   |
| `setCuckooBlockSize`       | `int`     | `5`     |
| `setIdentityAsFirstHash`   | `boolean` | `false` |
| `setUseModuleHash`         | `boolean` | `true`  |

`PlainTableOptions.newPlainTableOptions()` — in-memory hash-indexed SST format for fixed-size
keys and read-heavy point lookups (no efficient range scans, no block compression), attached via
`Options.setTableFormatConfig(PlainTableOptions)`. Unlike `BlockBasedTableOptions`/
`CuckooTableOptions`, this is a plain value holder with no native counterpart to close —
`rocksdb_options_set_plain_table_factory` takes its configuration as scalars directly:

| Method                   | Type           | Default                  |
|:--------------------------|:---------------|:--------------------------|
| `setUserKeyLength`        | `int`          | `VARIABLE_LENGTH` (`0`)  |
| `setBloomBitsPerKey`      | `int`          | `10`                     |
| `setHashTableRatio`       | `double`       | `0.75`                   |
| `setIndexSparseness`      | `long`         | `16`                     |
| `setHugePageTlbSize`      | `long`         | `0`                      |
| `setEncodingType`         | `EncodingType` | `PLAIN`                  |
| `setFullScanMode`         | `boolean`      | `false`                  |
| `setStoreIndexInFile`     | `boolean`      | `false`                  |

| Class              | Factory                                                                | Notes                                    |
|:-------------------|:-----------------------------------------------------------------------|:-----------------------------------------|
| `Cache` (abstract) | —                                                                      | `setCapacity`, `getCapacity`, `getUsage`, `getPinnedUsage`, `getTableAddressCount`, `getOccupancyCount`, `disownData` |
| `LRUCache`         | `newLRUCache(MemorySize)`, `newLRUCache(MemorySize, boolean strictCapacityLimit)`, `newLRUCache(MemorySize, int numShardBits)` | Sharded LRU; the strict-capacity-limit and explicit-shard-count constructors are independent (the C API has no combined form) |
| `HyperClockCache`  | `newHyperClockCache(MemorySize, MemorySize charge[, int numShardBits])`| `MemorySize.ZERO` charge = auto-estimate; `-1` shard bits = auto |
| `FilterPolicy`     | `newBloom(double bitsPerKey)`, `newRibbon(double)`, `newRibbonHybrid(double, int bloomBeforeLevel)` | Bloom `10` ≈ 1% false positives; Ribbon: ~30% smaller at similar query cost, more CPU/temp space to build; hybrid mixes Bloom for the top levels (cheap to rebuild on flush) with Ribbon below (`bloomBeforeLevel=1` is RocksDB's own standard example) |
| `RateLimiter`      | `create`, `createAutoTuned`, `createWithMode` (`READS_ONLY`, `WRITES_ONLY`, `ALL_IO`) | Rate given as `MemorySize` per second |
| `LoadedOptions` | `RocksDB.loadLatestOptions(Path, boolean)` / `(Path, boolean, Env, Cache)` | DB options plus one `ColumnFamilyDescriptor` per CF read from the latest `OPTIONS-*` file; owns and closes them all; `columnFamilyOptions(name)` reaches one family's options; object-valued settings (comparator, merge operator, filters, listeners, loggers) are not restored |
| `WriteBufferManager` | `create(MemorySize, boolean)`, `create(MemorySize, boolean, FlushPolicy)`, `createWithCache(MemorySize, Cache, boolean)`, `createWithCache(MemorySize, Cache, boolean, FlushPolicy)` | Shared write-buffer memory budget across DBs/CFs; `MemorySize.ZERO` = no limit; `createWithCache` charges memtables to the cache (e.g. the block cache, for one shared budget); `setBufferSize` (must be > 0), `setAllowStall`, `getFlushPolicy` / `setFlushPolicy` (`FlushPolicy`: `OLDEST`, `LARGEST`, `LARGEST_ACROSS_DBS`), `isEnabled`, `bufferSize`, `memoryUsage`, `mutableMemtableMemoryUsage`, `dummyEntriesInCacheUsage`, `costToCache` |
| `SstFileManager`   | `create(Env)`                                                          | `setMaxAllowedSpaceUsage`, `setCompactionBufferSize`, `setDeleteRateBytesPerSecond`, `setMaxTrashDbRatio`, `getTotalSize`, `getTotalTrashSize`, `isMaxAllowedSpaceReached` |
| `Env`              | `defaultEnv()`, `memEnv()`                                             | `setBackgroundThreads`, `setHighPriorityBackgroundThreads` |
| `FileChecksumGenFactory` | `newCrc32cFactory()`                                              | CRC32C SST file checksums via `Options.setFileChecksumGenFactory`; shared ownership, so it and the `Options` close independently |
| `Logger`           | `newStderrLogger(LogLevel, String prefix)`, `newCallbackLogger(LogLevel, LogCallback)` | Callback must not throw |

## WriteBatch

`WriteBatch.create()` — an atomic set of operations applied with `db.write(batch)`.

| Method                                  | Tiers                                |
|:----------------------------------------|:-------------------------------------|
| `put(key, value)`                       | `byte[]`, plus `put(Arena, byte[], byte[])` |
| `delete(key)`                           | `byte[]`                             |
| `deleteRange(startKey, endKey)`         | `byte[]`, `ByteBuffer`, `MemorySegment` |
| `put/delete/deleteRange(ColumnFamilyHandle, …)` | all three tiers              |
| `clear()`                               | Reuse the batch                      |
| `count()`                               | Number of buffered operations        |

## Iterators

`RocksIterator` from `db.newIterator()`, `newIterator(ReadOptions)`, `newIterator(cf)`, or
`newIterator(cf, ReadOptions)`.

| Group      | Methods                                                                       |
|:-----------|:-------------------------------------------------------------------------------|
| Position   | `seekToFirst()`, `seekToLast()`, `seek(target)`, `seekForPrev(target)`, `next()`, `prev()` — seeks accept all three tiers |
| State      | `isValid()`, `checkError()` (throws), `error()` → `Optional<String>`, `refresh()` |
| Zero copy  | `key(Mapper)`, `value(Mapper)` — view scoped to the callback                    |
| One copy   | `key(ByteBuffer)`, `value(ByteBuffer)` → `CopyResult`                           |
| Convenience| `key()`, `value()` → fresh `byte[]` per call                                    |
| Stream     | `stream(Mapper, Mapper)` → `Stream<KeyValue<K, V>>` from the current position; same positioning contract as `next()`, does not close the iterator |

`isValid()` turning false means "end of range **or** error" — always call `checkError()` after the
loop. `stream(Mapper, Mapper)` calls it automatically when the stream reaches the natural end of
the range, but not if a short-circuiting operation (`limit`, `findFirst`, ...) stops it early.

## Snapshots

`db.getSnapshot()` returns a `Snapshot`; pass it to `ReadOptions.setSnapshot(...)` for reads and
iterators. `sequenceNumber()` gives the pinned `SequenceNumber`. Open snapshots hold back
compaction, so close them promptly.

## Transactions

| Type                                   | Conflict handling                                     |
|:---------------------------------------|:------------------------------------------------------|
| `TransactionDB` (pessimistic)          | Locks keys as they are touched; `beginTransaction(WriteOptions[, TransactionOptions])` |
| `OptimisticTransactionDB`              | No locks; conflicts throw from `commit()`; `beginTransaction(WriteOptions[, OptimisticTransactionOptions])` |

`Transaction` methods: `put`, `delete`, `get(ReadOptions, key)`,
`getForUpdate(ReadOptions, key, boolean exclusive)`, `newIterator(cf, ReadOptions)`, `getSnapshot()`,
`commit()`, `rollback()`, `setSavePoint()`, `rollbackToSavePoint()` — plus a
`ColumnFamilyHandle` overload of each data method.

## Column families

| Type                     | Description                                                        |
|:-------------------------|:-------------------------------------------------------------------|
| `ColumnFamilyName`       | `of(String)`, `DEFAULT`; holds the raw name bytes (lossless for non-UTF-8 names), `toString()` decodes for display |
| `ColumnFamilyDescriptor` | `of(ColumnFamilyName)`, `of(ColumnFamilyName, Options)`; `withTtl(Duration)` (a `TtlDB` only); `name()`, `ttl()` |
| `ColumnFamilyHandle`     | Live handle owned by its database; `getId()`, `getName()`; `close()` is a no-op       |

`createColumnFamily(ColumnFamilyDescriptor)` and `dropColumnFamily(handle)` exist on `ReadWriteDB`,
`TtlDB`, `TransactionDB`, and `OptimisticTransactionDB`. Every read method
(`get`/`keyMayExist`/`newIterator`/`getProperty`) has a first-argument `ColumnFamilyHandle`
overload across all three access tiers on those five types plus `ReadOnlyDB`; write methods
(`put`/`delete`/`deleteRange`/`flush`) add the same overload on the five writable types.
Reopening requires listing every existing column family, `default` included — for
`SecondaryDB`, via `openSecondary(Path primary, Path secondary, Options, List<ColumnFamilyDescriptor>)`.
Handles are owned by the database, whether returned by the open or by `createColumnFamily`: they are
released when it closes, and `dropColumnFamily` releases (and unregisters) the dropped one.

## Backup, checkpoint, ingest

| Type                  | API                                                                                              |
|:----------------------|:--------------------------------------------------------------------------------------------------|
| `Checkpoint`          | `newCheckpoint(db)` for any `RocksDBReadOperations` implementor (`ReadWriteDB`/`TtlDB`/`ReadOnlyDB`/`SecondaryDB`/`OptimisticTransactionDB`); `exportTo(Path[, MemorySize logSizeForFlush])` |
| `BackupEngine`        | `open(Path, Options)`, `open(BackupEngineOptions, Env)`; `createNewBackup(db[, boolean flushBeforeBackup])`, `getBackupInfo()`, `purgeOldBackups(int)`, `verifyBackup(BackupId)`, `restoreDbFromLatestBackup(...)`, `restoreDbFromBackup(BackupId, ...)` |
| `BackupEngineOptions` | `create(Path)`; `setShareTableFiles`, `setSync`, `setDestroyOldData`, `setBackupLogFiles`, `setBackupRateLimit`, `setRestoreRateLimit`, `setMaxBackgroundOperations`, `setCallbackTriggerIntervalSize`, `setMaxValidBackupsToOpen`, `setShareFilesWithChecksumNaming`, `setEnv` |
| `BackupInfo`          | Record: `backupId()`, `timestamp()` (epoch seconds), `size()` (`MemorySize`), `numberOfFiles()`   |
| `SstFileWriter`       | `newSstFileWriter(Options[, EnvOptions])`; `open(Path)`, `put`, `delete`, `deleteRange`, `finish()`, `fileSize()` — keys must be added in sorted order |
| `EnvOptions`          | `newEnvOptions()`; per-file I/O tuning for a single `SstFileWriter` — `setUseMmapReads`/`Writes`, `setUseDirectReads`/`Writes`, `setAllowFallocate`, `setFdCloexec`, `setBytesPerSync`, `setStrictBytesPerSync`, `setFallocateWithKeepSize`, `setCompactionReadaheadSize`, `setWritableFileMaxBufferSize`, `setRateLimiter`. Distinct from `Env`, which selects the environment itself |
| Ingest                | `db.ingestExternalFile(Path \| List<Path>[, IngestExternalFileOptions])`                          |

## WAL

| Type              | API                                                                    |
|:------------------|:------------------------------------------------------------------------|
| `SequenceNumber`  | `db.getLatestSequenceNumber()`                                          |
| `WalIterator`     | `db.getUpdatesSince(SequenceNumber)`; `isValid()`, `next()`, `getBatch()`, `checkStatus()` |
| `WalBatchResult`  | Record: `sequenceNumber()`, `writeBatch()`; `AutoCloseable`             |

## Compaction and background jobs

`RocksDBCompactionOperations` (all rows below except `cancelAllBackgroundWork`/`flush*`, which
stay on `RocksDBWriteOperations`) is implemented by `ReadWriteDB`/`TtlDB`/
`OptimisticTransactionDB` and, through its base-db pointer, `TransactionDB` too.

| Method                                                        | Notes                                    |
|:---------------------------------------------------------------|:-----------------------------------------|
| `compactRange()`                                               | Entire keyspace, blocking                |
| `compactRange(start, end)`                                     | All three tiers                          |
| `compactRange(ColumnFamilyHandle)` / `(handle, start, end)`    | One column family; `byte[]` bounds       |
| `compactRange(CompactOptions, byte[] start, byte[] end)`       | With level control                       |
| `deleteFilesInRange(start, end)` / `(handle, start, end)`      | All three tiers; drops whole SST files inside the range, no rewrite; level-0 files are kept |
| `suggestCompactRange(start, end)`                              | Hint; returns immediately                |
| `waitForCompact(WaitForCompactOptions)`                        | Wait for background compaction to settle |
| `cancelAllBackgroundWork(boolean wait)`                        | Shutdown path                            |
| `disableManualCompaction()` / `enableManualCompaction()`       | —                                        |
| `disableFileDeletions()` / `enableFileDeletions()`             | Bracket an external copy of live files   |
| `flush(FlushOptions)` / `flush(cf, FlushOptions)`              | Memtable → SST                           |
| `flushWal(boolean sync)`                                       | WAL only                                 |

`Options.setCompactionStyle(CompactionStyle)` selects the compaction algorithm at DB-open time;
`FifoCompactionOptions`/`UniversalCompactionOptions` tune it further and only take effect under
the matching style:

| Type                          | Factory / Methods                                                                 |
|:-------------------------------|:------------------------------------------------------------------------------------|
| `Options.CompactionStyle`      | `LEVEL` (default), `UNIVERSAL`, `FIFO`                                              |
| `FifoCompactionOptions`        | `newFifoCompactionOptions()`; `setMaxTableFilesSize`, `setMaxDataFilesSize`, `setAllowCompaction`, `setUseKvRatioCompaction` — attach via `Options.setFifoCompactionOptions` |
| `UniversalCompactionOptions`   | `newUniversalCompactionOptions()`; `setSizeRatio`, `setMinMergeWidth`, `setMaxMergeWidth`, `setMaxSizeAmplificationPercent`, `setCompressionSizePercent`, `setStopStyle(StopStyle)` — attach via `Options.setUniversalCompactionOptions` |

`CompactionFilter.create(String name, FilterFn fn)` (`rocksdb_compactionfilter_create`) attaches a
Java callback that decides, per `Put`-originated key-value pair rewritten during compaction, to
keep it, drop it (`FilterDecision.remove()`), or replace its value (`FilterDecision.changeValue`)
— attach via `Options.setCompactionFilter`. Merge operands are never passed to it (routed through
a separate C++-only `FilterMergeOperand`, filter merge semantics inside `MergeOperator` instead);
a single instance attached this way is shared across every concurrent background compaction, so
`fn` must be thread-safe; a `changeValue` decision copies into a small per-compaction-thread
native scratch buffer, reused and grown as needed rather than allocated fresh per call, since
`rocksdb_compactionfilter_create`'s C API has no free hook for it (unlike
`rocksdb_mergeoperator_create`'s `delete_value`).

`CompactionFilterFactory.create(String name, CreateFilterFn fn)` (`rocksdb_compactionfilterfactory_create`)
attaches via `Options.setCompactionFilterFactory` instead: RocksDB calls `fn` once per table-file
creation, on the single thread performing that compaction, and destroys the returned
`CompactionFilter` once the compaction finishes — no shared-instance thread-safety requirement,
unlike the direct `CompactionFilter` above. `fn` receives a `CompactionFilterContext`
(`isFullCompaction()`/`isManualCompaction()`) describing why the compaction is running, and may
return `null` to run that compaction with no filter at all.

## Observability

| Area          | API                                                                                       |
|:--------------|:-------------------------------------------------------------------------------------------|
| Properties    | `getProperty(Property)` → `Optional<String>`, `getLongProperty(Property)` → `OptionalLong`; `Property` has 80 constants, each `Type.STRING` or `Type.NUMERIC` (`propertyName()`, `type()`) |
| Statistics    | `Options.enableStatistics()`, `setStatisticsLevel(StatsLevel)`, `getStatisticsString()`, `getTickerCount(TickerType)` (267 tickers), `getHistogramData(HistogramType, StatisticsHistogramData)` (80 histograms) |
| Histogram data| `StatisticsHistogramData.newStatisticsHistogramData()`; `getMedian`, `getP95`, `getP99`, `getAverage`, `getStdDev`, `getMin`, `getMax`, `getCount`, `getSum` |
| Perf context  | `PerfContext.setPerfLevel(PerfLevel)`, `newPerfContext()` (resets), `currentPerfContext()` (does not reset), `metric(PerfMetric)` (83 metrics), `report(boolean excludeZeroCounters)`, `reset()` — thread-local |
| Logging       | `Options.setInfoLog(Logger)`, `setInfoLogLevel(LogLevel)`                                  |
| Event listeners| `Options.addEventListener(EventNotifier)` (callable repeatedly to register several); `EventNotifier` has 8 no-op default methods — `onFlushBegin`, `onFlushCompleted`, `onCompactionBegin`, `onCompactionCompleted`, `onExternalFileIngested`, `onBackgroundError`, `onStallConditionsChanged`, `onMemTableSealed`. Callbacks run on RocksDB background threads; the `*Info` arguments are zero-copy views valid only for the duration of the call — see [explanation.md#background-thread-callbacks](explanation.md#background-thread-callbacks) |
| JFR events     | `Options.addEventListener(JfrEventNotifier.create())` (or `create(SstFileManager)` to add SST space fields): `rocksdbffm.Flush`/`Compaction`/`WriteStall` duration events, `MemTableSealed`/`BackgroundError`/`ExternalFileIngested` instant events, category `RocksDB`. One `isEnabled()` check per callback when no recording runs; use one instance per database |
| Event payloads | `FlushJobInfo`, `CompactionJobInfo`, `ExternalFileIngestionInfo`, `MemTableInfo`, `WriteStallInfo` |
| Micrometer    | `rocksdbffm-micrometer` (beta): `RocksDBMetrics.builder(db)` with `statistics(Options)`, `columnFamilies(List)`, `tags(Iterable<Tag>)`, `tickers`/`histograms`/`properties(Set)` (defaults in `DEFAULT_*`); `bindTo(MeterRegistry)`, `close()` unbinds |
| Approximate sizes | `getApproximateSizes(List<Range>[, ColumnFamilyHandle][, SizeApproximationOptions])` — estimates on-disk size in bytes per range without scanning; `Range.of(startKey, endKey)`; `SizeApproximationOptions` controls what counts (memtables/files/blob files) and the allowed error margin |

## Domain types

| Type              | Purpose                                                                                     |
|:------------------|:---------------------------------------------------------------------------------------------|
| `MemorySize`      | Byte counts. `ofBytes`, `ofKB`, `ofMB`, `ofGB`, `ZERO`, `toBytes()`; immutable, `Comparable` |
| `SequenceNumber`  | RocksDB sequence numbers. `of(long)`, `toLong()`, `isAfter`, `isBefore`; `Comparable`        |
| `BackupId`        | Backup identity (native `uint32`). `of(long)`, `toLong()`; `Comparable`                      |
| `Ratio`           | Fraction in `[0.0, 1.0]`. `of(double)`, `toDouble()`, `ZERO`, `ONE`; immutable, `Comparable` |
| `CopyResult`      | Sealed: `Copied()`, `NotEnoughCapacity(long required)`, `NotFound()`                         |
| `DbPath`          | SST directory plus the target size to fill before spilling to the next. `of(Path, MemorySize)`; used by `Options.setDbPaths`/`setCfPaths` |
| `Range`           | Half-open key range `[startKey, endKey)`. `of(byte[], byte[])`; used by `getApproximateSizes` |
| `RocksDBException`| Unchecked; thrown for a genuine RocksDB-reported error (see [explanation.md#errors-are-always-loud](explanation.md#errors-are-always-loud)) |
| `NativeObject`    | Base class of every native wrapper; `ptr()`, `close()` (idempotent), abstract `tryClose`      |
| `NativeObjectChild`     | `NativeObject` subclass for wrappers that borrow native memory from an owner (`RocksIterator`, `Snapshot`, `ColumnFamilyHandle`, ...); `childOf(owners)` registers it so the owner closes it first |
| `NativeObjectParent` | `NativeObjectChild` subclass for wrappers that can produce children borrowing their pointer (every DB type producing `Snapshot`/`RocksIterator`); children register with `NativeObjectChild#childOf`, its `tryClose` starts with `releaseChildren()` — see [explanation.md](explanation.md#lifecycle-and-ownership) |
| `NativeDBWithBaseDB` | `NativeObjectParent` subclass for wrappers with a second owned pointer (`TransactionDB`/`OptimisticTransactionDB`'s `rocksdb_t*` "base DB"); guarded `dbPtr()`, `tryClose(ptr, baseDb)` hands subclasses the private base pointer — see [explanation.md](explanation.md#lifecycle-and-ownership) |

`Path` is used for every filesystem argument; there is no `String` path overload anywhere.

## Enums

| Enum                                | Constants                                                                                     |
|:------------------------------------|:-----------------------------------------------------------------------------------------------|
| `CompressionType`                   | `NO_COMPRESSION`, `SNAPPY`, `ZLIB`, `BZLIB2`, `LZ4`, `LZ4HC`, `XPRESS`, `ZSTD`                 |
| `LogLevel`                          | `DEBUG`, `INFO`, `WARN`, `ERROR`, `FATAL`, `HEADER`                                            |
| `StatsLevel`                        | `DISABLE_ALL`, `EXCEPT_TICKERS`, `EXCEPT_HISTOGRAM_OR_TIMERS`, `EXCEPT_TIMERS`, `EXCEPT_DETAILED_TIMERS`, `EXCEPT_TIME_FOR_MUTEX`, `ALL` |
| `PerfLevel`                         | `UNINITIALIZED`, `DISABLE`, `ENABLE_COUNT`, `ENABLE_WAIT`, `ENABLE_TIME_EXCEPT_FOR_MUTEX`, `ENABLE_TIME_AND_CPU_TIME_EXCEPT_FOR_MUTEX`, `ENABLE_TIME` |
| `PrepopulateBlobCache`              | `DISABLE`, `FLUSH_ONLY`                                                                        |
| `Temperature`                       | `UNKNOWN`, `HOT`, `WARM`, `COOL`, `COLD`, `ICE` — storage-tier hint, no-op for the default `FileSystem` |
| `RateLimiter.Mode`                  | `READS_ONLY`, `WRITES_ONLY`, `ALL_IO`                                                          |
| `IOPriority`                        | `LOW`, `MID`, `HIGH`, `USER`, `TOTAL`                                                          |
| `IOActivity`                        | `FLUSH`, `COMPACTION`, `DB_OPEN`, `GET`, `MULTI_GET`, `DB_ITERATOR`, `VERIFY_DB_CHECKSUM`, `VERIFY_FILE_CHECKSUMS`, `GET_ENTITY`, `MULTI_GET_ENTITY`, `GET_FILE_CHECKSUMS_FROM_CURRENT_MANIFEST`, `LAZY_RESOLVE`, `UNKNOWN` |
| `BlockBasedTableOptions.IndexType`  | Block-based index layout selection                                                             |
| `FlushReason`                       | Why a flush ran: `MANUAL_FLUSH`, `WRITE_BUFFER_FULL`, `WAL_FULL`, `AUTO_COMPACTION`, `ERROR_RECOVERY`, … (16 constants) |
| `CompactionReason`                  | Why a compaction ran: `MANUAL_COMPACTION`, `LEVEL_L0_FILES_NUM`, `TTL`, `BOTTOMMOST_FILES`, `PERIODIC_COMPACTION`, … (21 constants) |
| `BackgroundErrorReason`             | `FLUSH`, `COMPACTION`, `WRITE_CALLBACK`, `MEMTABLE`, `MANIFEST_WRITE`, `FLUSH_NO_WAL`, `MANIFEST_WRITE_NO_WAL`, `ASYNC_FILE_OPEN` |
| `WritePolicy`                       | `WRITE_COMMITTED` (default), `WRITE_PREPARED`, `WRITE_UNPREPARED` — when a `TransactionDB`'s writes reach the DB; set via `TransactionDBOptions.setWritePolicy` |
| `WriteStallCondition`               | `NORMAL`, `DELAYED`, `STOPPED`                                                                 |
| `Property`, `TickerType`, `HistogramType`, `PerfMetric` | Large enumerations; see the Javadoc for the full lists                     |

`XPRESS` is only available on Windows (it wraps the Windows compression API) and isn't
linked into the macOS/Linux libraries — `Options.setCompression`/`setBlobCompressionType`
reject it eagerly there with `UnsupportedOperationException` rather than deferring to a
native failure at DB-open time.

## Feature status

Parity tracking against `rocksdbjni`. ✅ implemented · 🚧 partial · ❌ not implemented yet ·
🚫 blocked on the C API (see [c-api-gaps.md](c-api-gaps.md)).

| Feature                    | Status | Notes                                                                                      |
|:---------------------------|:------:|:-------------------------------------------------------------------------------------------|
| DB open/create             |   ✅    | Options, createIfMissing, read-only                                                        |
| Put/Get/Delete             |   ✅    | All three tiers; zero-copy reads via `PinnableSlice`                                        |
| WriteBatch                 |   ✅    | Atomic multi-op writes                                                                      |
| Transactions (pessimistic) |   ✅    | `TransactionDB`, savepoints, get-for-update                                                 |
| Optimistic transactions    |   ✅    | Conflict detection at commit                                                                |
| Checkpoints                |   ✅    | Point-in-time on-disk snapshot                                                              |
| Table options              |   ✅    | `BlockBasedTableOptions`, `CuckooTableOptions`, `PlainTableOptions`, `LRUCache`, `HyperClockCache`, `FilterPolicy` (Bloom, Ribbon) |
| Iterators                  |   ✅    | seek/seekForPrev/next/prev; all three tiers                                                 |
| Snapshots                  |   ✅    | `ReadOptions.setSnapshot`, sequence numbers                                                 |
| Flush                      |   ✅    | `flush(FlushOptions)`, `flushWal(boolean)`                                                  |
| DB properties              |   ✅    | `getProperty`, `getLongProperty`                                                            |
| Live SST file inspection   |   ✅    | `getLiveFiles()` (`rocksdb_livefiles`); lazy `LiveFileInfo` view per file — column family, level, size, key range, seqno range, entry/deletion counts. No `numReadsSampled`/`beingCompacted` (not in the C API's `rocksdb_livefiles_*` accessors, unlike `rocksdbjni`'s `LiveFileMetaData`); checksums are available through `getLiveFilesStorageInfo()` instead |
| Live files storage info    |   ✅    | `getLiveFilesStorageInfo()` (`rocksdb_get_livefiles_storage_info`); lazy `LiveFileStorageInfo` view per file — every file needed to reconstruct the DB (SST, WAL, MANIFEST, `CURRENT`, `OPTIONS`, blob), `FileType`, size, `Temperature`, `FileChecksum` (CRC32C, raw bytes) + checksum-function-name (opt-in via `LiveFilesStorageInfoOptions`), `CURRENT`'s captured replacement contents |
| Approximate sizes          |   ✅    | `getApproximateSizes(List<Range>)` (`rocksdb_approximate_sizes`/`_cf`/`_with_options`/`_cf_with_options`); estimates on-disk byte size per key range without scanning, tunable via `SizeApproximationOptions` (memtables/files/blob files, error margin) |
| Statistics                 |   ✅    | `TickerType`, `HistogramType`, `StatsLevel`                                                 |
| Compression                |   ✅    | `CompressionType`; `Options.setCompression`                                                 |
| Column families            |   ✅    | Multi-CF open for every DB type; CF overloads on all data methods and `WriteBatch`          |
| DeleteRange                |   ✅    | Range tombstones on the DB and in `WriteBatch`; all three tiers                             |
| Compaction control         |   ✅    | `compactRange` (+`CompactOptions`), `suggestCompactRange`, `deleteFilesInRange`, file-deletion toggles |
| SST Partitioner             |  🚧    | `SstPartitionerFactory.newFixedPrefix(long)` + `Options.setSstPartitionerFactory` — built-in fixed-prefix only; no callback-based custom partitioner (`rocksdb_sst_partitioner_factory_t` has no callback constructor in `c.h`, unlike `CompactionFilterFactory` — see [c-api-gaps.md](c-api-gaps.md)) |
| Temperature hints          |   ✅    | `Temperature`; 5 `Options` setter/getter pairs (metadata/WAL/last-level/default-write/default). EXPERIMENTAL upstream, no-op for the default `FileSystem` |
| SST file ingest            |   ✅    | `SstFileWriter`, `ingestExternalFile`, `IngestExternalFileOptions`                          |
| Backup engine              |   ✅    | Incremental backup/restore, purge, verify                                                   |
| TTL DB                     |   ✅    | `openTtl(path, Duration)`; lazy expiry via compaction                                   |
| WAL iterator               |   ✅    | `getUpdatesSince`, `getLatestSequenceNumber` — CDC, replication, auditing                   |
| Rate limiter               |   ✅    | Writes-only, reads-only, all-IO; auto-tuned variant                                         |
| Env                        |   ✅    | `defaultEnv()`, `memEnv()`, background thread pools                                         |
| SST file manager           |   ✅    | Disk-space limits, trash-deletion rate, compaction buffer                                   |
| Multi-path storage         |   ✅    | `Options.setDbPaths`/`setCfPaths(List<DbPath>)` — tiered SST placement across mount points |
| Write buffer manager       |   ✅    | Shared write-buffer memory budget across DBs/CFs via `Options.setWriteBufferManager`      |
| Secondary DB               |   ✅    | `tryCatchUpWithPrimary`, get, iterator, snapshot, properties                                |
| Blob DB                    |   ✅    | Blob options, blob properties, `PrepopulateBlobCache`                                       |
| Logger                     |   ✅    | Stderr and callback loggers                                                                 |
| Perf context               |   ✅    | `PerfContext`, `PerfLevel`, `PerfMetric`                                                    |
| Event listeners            |   ✅    | `EventNotifier` via `Options.addEventListener`; 8 of the C API's 10 callbacks (the two subcompaction ones are deliberately not exposed) |
| JFR events                 |   ✅    | `JfrEventNotifier`: flush/compaction/write-stall durations plus memtable-seal, background-error and ingestion events |
| Background jobs            |   🚧    | `cancelAllBackgroundWork`, manual-compaction toggles, `waitForCompact`                       |
| Compaction style            |   ✅    | `Options.CompactionStyle` (`LEVEL`/`UNIVERSAL`/`FIFO`); `FifoCompactionOptions`, `UniversalCompactionOptions` |
| Command-line tools         |   ✅    | `rocksdbffm-tool-ldb`/`rocksdbffm-tool-sstdump` — `LdbTool`/`SstDumpTool` wrap the bundled `ldb`/`sst_dump` binaries (not in `c.h`, no C API equivalent) as subprocesses; also directly `java -jar`-able |
| MultiGet                   |  🚧    | `ReadBatch` (all three tiers; built on `rocksdb_batched_multi_get_cf`, single CF per call). Legacy `rocksdb_multi_get`/`_cf`/`_with_ts` and `TransactionDB`/`Transaction` multi-get are not wrapped — see [how-to.md](how-to.md#batch-multiple-reads-together), [c-api-gaps.md](c-api-gaps.md) |
| Merge                      |   ✅    | `merge()` write op on all 7 write-capable types (byte[]/ByteBuffer/MemorySegment, CF variants), see [#8](https://github.com/dfa1/rocksdb-ffm/issues/8); requires a `MergeOperator` configured via `Options.setMergeOperator`, else calls fail with `RocksDBException` |
| MergeOperator              |   ✅    | `MergeOperator.uint64Add()` and `MergeOperator.custom(String, FullMergeFn)` (`full_merge` in Java with zero-copy `MemorySegment` views; `partial_merge` always declines), see [#94](https://github.com/dfa1/rocksdb-ffm/issues/94) |
| Tracing & Replay           |   ✅    | `RocksDBTracingOperations`: `startTrace`/`endTrace` (+ `TraceOptions`, `TraceFilter`), `startIoTrace`/`endIoTrace`, `startBlockCacheTrace`/`endBlockCacheTrace` (+ `BlockCacheTraceOptions`, `BlockCacheTraceWriterOptions`); `Replayer` + `ReplayOptions`. Available on read-only and secondary handles too. `rocksdbjni` has capture only, no replayer |
| CompactionFilter           |   ✅    | `CompactionFilter.create(String, FilterFn)` (`rocksdb_compactionfilter_create`) + `Options.setCompactionFilter`; `CompactionFilterFactory.create(String, CreateFilterFn)` (`rocksdb_compactionfilterfactory_create`) + `Options.setCompactionFilterFactory` for a fresh, thread-confined filter per compaction |
| Custom comparators         |   ❌    | `rocksdb_comparator_create()` exists in the C API                                           |
| Advanced column family     |   ❌    | Per-CF compaction style, level multipliers                                                  |
| Advanced memtable config   |   ❌    | SkipList tuning, hash-memtable variants                                                     |
| Persistent cache           |   🚫    | Not in `rocksdb/c.h` — C++ only (`NewPersistentCache`)                                      |
| Wide columns               |   🚫    | Not in `rocksdb/c.h` — C++ only (`PutEntity`, `GetEntity`)                                  |

The gap analysis — which features the C API exposes but this library has not wrapped, versus which
need an upstream contribution to `facebook/rocksdb` — is in [c-api-gaps.md](c-api-gaps.md).
