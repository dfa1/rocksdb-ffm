# How-to guides

Task-oriented recipes. Each section solves one concrete goal and assumes you already have a working
project — if you don't, start with the [tutorial](tutorial.md).

For class-by-class API details see [reference.md](reference.md); for the reasoning behind the
patterns used here see [explanation.md](explanation.md).

Every snippet omits imports; all types live in `io.github.dfa1.rocksdbffm`.

- [Pick an access tier](#pick-an-access-tier)
- [Batch multiple reads together](#batch-multiple-reads-together)
- [Open a database read-only](#open-a-database-read-only)
- [Use column families](#use-column-families)
- [Read a consistent point-in-time view](#read-a-consistent-point-in-time-view)
- [Scan a key range](#scan-a-key-range)
- [Speed up prefix-based Seek() with a bloom filter](#speed-up-prefix-based-seek-with-a-bloom-filter)
- [Delete a range of keys](#delete-a-range-of-keys)
- [Merge values without a read-modify-write](#merge-values-without-a-read-modify-write)
- [Run a pessimistic transaction](#run-a-pessimistic-transaction)
- [Run an optimistic transaction](#run-an-optimistic-transaction)
- [Expire keys automatically](#expire-keys-automatically)
- [Take a checkpoint](#take-a-checkpoint)
- [Back up and restore](#back-up-and-restore)
- [Bulk-load data with SST files](#bulk-load-data-with-sst-files)
- [Tail the write-ahead log](#tail-the-write-ahead-log)
- [Capture and replay a workload](#capture-and-replay-a-workload)
- [Serve reads from a secondary instance](#serve-reads-from-a-secondary-instance)
- [Store large values in blob files](#store-large-values-in-blob-files)
- [Tune the block cache and bloom filters](#tune-the-block-cache-and-bloom-filters)
- [Throttle background I/O](#throttle-background-io)
- [Cap disk usage](#cap-disk-usage)
- [Spread SST files across several disks](#spread-sst-files-across-several-disks)
- [Inspect properties and statistics](#inspect-properties-and-statistics)
- [Inspect a database with ldb and sst_dump](#inspect-a-database-with-ldb-and-sst_dump)
- [Profile a single operation](#profile-a-single-operation)
- [Route RocksDB logs into your logger](#route-rocksdb-logs-into-your-logger)
- [Observe flushes and compactions](#observe-flushes-and-compactions)
- [Compact manually](#compact-manually)
- [Split SST files on a key prefix](#split-sst-files-on-a-key-prefix)
- [Build the native library from source](#build-the-native-library-from-source)
- [Run the benchmarks](#run-the-benchmarks)

---

## Pick an access tier

Every read and write exists in three tiers, differing only in how key and value bytes cross the
Java/native boundary. Reads have a fourth, zero-copy option on top: instead of copying the value
into a destination you provide, `get(key, Mapper)` hands your callback a view directly into
RocksDB's own pinned memory.

```java
// byte[] — convenience. Allocates and copies on every call.
db.put("k".getBytes(), "v".getBytes());
byte[] value = db.get("k".getBytes());

// ByteBuffer — for NIO-based code. Use direct buffers; heap buffers force a copy.
ByteBuffer key = ByteBuffer.allocateDirect(64);
ByteBuffer dst = ByteBuffer.allocateDirect(1024);
switch (db.get(key, dst)) {
    case CopyResult.Copied() -> dst.flip();
    case CopyResult.NotEnoughCapacity(long required) -> retryWith(required);
    case CopyResult.NotFound() -> handleMiss();
}

// MemorySegment — you own the arena, so you own the lifetime. Still one copy,
// into your own destination segment.
try (Arena arena = Arena.ofConfined()) {
    MemorySegment k = arena.allocateFrom("k");
    MemorySegment v = arena.allocate(1024);
    CopyResult result = db.get(k, v);
}

// Mapper — fastest: no destination buffer at all. fn gets a read-only view
// straight into RocksDB's own pinned memory; nothing is copied.
try (Arena arena = Arena.ofConfined()) {
    MemorySegment k = arena.allocateFrom("k");
    Integer len = db.get(k, value -> (int) value.byteSize());
}
```

The `byte[]` `get` returns `null` when the key is absent. The buffer/segment tiers return a
[`CopyResult`](reference.md#domain-types) instead, which distinguishes "missing" from "present but
your destination is too small" — a distinction the old `int` return could not make. `get(key, Mapper)`
returns `R` directly, nullable, like the `byte[]` tier — wrapping it in `Optional` would allocate a
box on every present result, defeating the point of a zero-copy path. See
[explanation.md#three-access-tiers](explanation.md#three-access-tiers) for why `byte[]`/`ByteBuffer`/
`MemorySegment` exist as three separate tiers, and for the zero-copy `Mapper` path layered on top of
the `MemorySegment` tier.

**Which tier to pick, by value size:** up to ~1 KB they all cost the same — the lookup dominates —
so use `byte[]` if that is what your code already has. From ~2 KB up, reading into a reused
`ByteBuffer`/`MemorySegment` wins, and it is ~1.6–2× faster than `byte[]` from 32 KB on, because `byte[]` both zeroes a fresh array and
copies into it. If you only need part of the value (a header, a length, one field), `get(key, Mapper)`
costs the same at any size. Numbers in [benchmarks.md](benchmarks.md#value-size-when-do-bytebuffermemorysegment-beat-byte).

The `Mapper` view is only valid for the duration of the callback — it's bound to an arena that
closes the moment `fn` returns, so copy anything you need to keep (`value.toArray(JAVA_BYTE)`,
a parsed primitive, …) before returning. Retaining the view itself throws `IllegalStateException`.

## Batch multiple reads together

`ReadBatch` runs one `rocksdb_batched_multi_get_cf` native call instead of *N* separate `get()`
calls, reusing its bookkeeping arrays across every call instead of allocating fresh ones each time:

```java
try (var batch = ReadBatch.create(db, 100)) {
    List<byte[]> values = batch.get(keys); // one entry per key, null where not found
}
```

The column family is fixed once at `create`, not passed per call — give it there for a CF-scoped
batch:

```java
try (var batch = ReadBatch.create(db, cf, 100)) {
    List<byte[]> values = batch.get(keys);
}
```

All three access tiers are available, mirroring single-key `get()`:

```java
List<byte[]> values = batch.get(keys);                             // byte[]
List<CopyResult> results = batch.get(keyBuffers, valueBuffers);    // ByteBuffer
List<Long> sizes = batch.get(keySegments, MemorySegment::byteSize); // MemorySegment, zero-copy
```

The number passed to `create` is a *capacity*, not a fixed size — a batch created with room for
100 keys can still be called with fewer, so size it for your largest expected call and reuse the
same batch across smaller ones.

Only worth it once you're actually batching: benchmarks show `ReadBatch` is noticeably *slower*
than a single `get()` call for one key — the fixed per-call overhead (column family resolution,
capacity check) isn't amortized over just one lookup. With the zero-copy (`MemorySegment`) tier it
breaks even around 4 keys and wins by roughly 12–20% from 8 keys upward; with `byte[]` keys it
breaks even closer to 8 and only edges ahead (single-digit percent) — see
[benchmarks.md](benchmarks.md#multiget-individual-gets-vs-readbatch). For one-off single-key
lookups, use `get()` directly.

## Open a database read-only

`ReadOnlyDB` has no `put`, `delete`, or `write` method at all, so a write attempt fails to compile
rather than at runtime:

```java
try (var db = RocksDB.openReadOnly(dbPath)) {
    byte[] value = db.get("k".getBytes());
}
```

Pass `errorIfWalFileExists = true` to refuse opening when the primary left an unflushed WAL behind:

```java
try (var options = Options.newOptions();
     var db = RocksDB.openReadOnly(dbPath, options, true)) {
    // ...
}
```

## Use column families

Create a column family on an open database:

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts);
     var accounts = db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("accounts")))) {
    db.put(accounts, "alice".getBytes(), "100".getBytes());
    byte[] balance = db.get(accounts, "alice".getBytes());
}
```

On reopen you must list **every** column family that exists in the database, including `default`,
or the open fails. The database owns the handles and releases them when it is closed, so look them up by
name; there is nothing to close:

```java
try (var options = Options.newOptions();
     var db = RocksDB.openReadWrite(dbPath, options,
             List.of(ColumnFamilyDescriptor.of(ColumnFamilyName.DEFAULT),
                     ColumnFamilyDescriptor.of(ColumnFamilyName.of("accounts"))))) {
    var accounts = db.getColumnFamily(ColumnFamilyName.of("accounts"));
    db.put(accounts, "bob".getBytes(), "200".getBytes());
}
```

`db.getColumnFamilies()` returns every handle in open order, followed by the ones created since.

Not sure what exists on disk? Ask first:

```java
try (var options = Options.newOptions()) {
    List<ColumnFamilyName> names = RocksDB.listColumnFamilies(dbPath, options);
}
```

This gives names only, not the families' options: descriptors built from them with
`ColumnFamilyDescriptor.of(name)` reopen every family with **default** options, not the ones it was created
with. To reopen a database as it was configured, load its saved options instead (next section).

**Who owns a descriptor's `Options`?** The descriptor only references them and never closes them.
`ColumnFamilyDescriptor.of(name)` uses a shared default owned by the library; with `of(name, options)` you own
`options` and close them yourself. RocksDB copies them during the open or create call, so you may close them
right after it, but don't reuse the descriptor afterward: it throws `IllegalStateException`. One `Options` can
back several descriptors as long as it stays open until the last call using any of them.

Every DB type has the same column-family overloads — see
[reference.md#column-families](reference.md#column-families).

## Reopen a database with the options it was created with

Instead of repeating every setting in Java, read them back from the database's latest `OPTIONS-*` file and
reopen with them:

```java
try (var loaded = RocksDB.loadLatestOptions(dbPath, false);
     var db = RocksDB.openReadWrite(dbPath, loaded.dbOptions(), loaded.columnFamilies())) {
    // ...
}
```

Only settings RocksDB can serialize come back: set comparators, merge operators, compaction filters, listeners and
loggers again yourself, on `loaded.dbOptions()` or `loaded.columnFamilyOptions("name")`, before opening. Pass `true` as the second argument to skip options this build does not know; RocksDB honors
that only when the `OPTIONS` file was written by a newer version.

To tweak a few settings from a string, apply overrides on top of existing options:

```java
try (var base = Options.newOptions();
     var tuned = base.withOverrides("write_buffer_size=67108864;max_background_jobs=4")) {
    // base is unchanged
}
```

## Read a consistent point-in-time view

A snapshot pins a sequence number; reads through it ignore everything written afterwards.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts)) {
    db.put("k".getBytes(), "before".getBytes());

    try (var snapshot = db.getSnapshot();
         var readOptions = ReadOptions.newReadOptions().setSnapshot(snapshot)) {
        db.put("k".getBytes(), "after".getBytes());

        byte[] pinned = db.get(readOptions, "k".getBytes());   // "before"
        try (var it = db.newIterator(readOptions)) {           // also sees "before"
            for (it.seekToFirst(); it.isValid(); it.next()) { /* ... */ }
        }
    }
}
```

Close snapshots promptly: an open snapshot blocks compaction from dropping the versions it pins.
`snapshot.sequenceNumber()` returns a [`SequenceNumber`](reference.md#domain-types), which is also
what the WAL iterator consumes.

## Scan a key range

Seek to the start and set an exclusive upper bound on `ReadOptions` — the iterator turns invalid
once it reaches the bound, so the loop needs no comparison of its own:

```java
try (var readOptions = ReadOptions.newReadOptions().setIterateUpperBound("user:5".getBytes());
     var it = db.newIterator(readOptions)) {
    for (it.seek("user:1".getBytes()); it.isValid(); it.next()) {
        process(it.key(), it.value());   // user:1 … user:4
    }
    it.checkError();
}
```

To walk backwards, use `seekForPrev` plus `prev`, or `seekToLast`:

```java
for (it.seekForPrev("user:9".getBytes()); it.isValid(); it.prev()) { /* ... */ }
```

`setIterateLowerBound` is the mirror image for reverse scans. If you compare keys against a bound
yourself instead, compare **unsigned** (`Arrays.compareUnsigned`) — RocksDB orders keys as raw
bytes, and Java's signed `byte` comparison would place `0x80…0xFF` before `0x00`.

For the zero-copy variants (`key(Mapper)`, `value(Mapper)`) mind the lifetime rule: the view passed
to the callback is only valid for the duration of that call.

## Speed up prefix-based Seek() with a bloom filter

The default whole-key bloom filter only helps `get()`, not `Seek()`. If your keys share a common
(even synthetic) prefix and your workload is iterator-heavy, switch to a prefix bloom filter so
`Seek()` can skip whole SST files whose prefix bloom proves the target isn't there:

```java
try (var filter = FilterPolicy.newBloom(10);
     var transform = SliceTransform.newFixedPrefix(4);
     var tbl = BlockBasedTableOptions.newBlockBasedConfig()
             .setWholeKeyFiltering(false)   // bloom checks become prefix-based, not whole-key
             .setFilterPolicy(filter);
     var opts = Options.newOptions()
             .setCreateIfMissing(true)
             .setPrefixExtractor(transform) // required for prefix-mode filtering/iteration to apply
             .setTableFormatConfig(tbl);
     var db = RocksDB.openReadWrite(dbPath, opts)) {
    ...
}
```

Then, per read, opt into prefix-seek mode on `ReadOptions`:

```java
try (var ro = ReadOptions.newReadOptions()
        .setAutoPrefixMode(true)      // let RocksDB decide when prefix-seek mode is safe
        .setPrefixSameAsStart(true);  // stop iteration once the prefix changes
     var it = db.newIterator(ro)) {
    for (it.seek(target); it.isValid(); it.next()) {
        process(it.key(), it.value());
    }
}
```

`setAutoPrefixMode(true)` behaves like `setTotalOrderSeek(true)` by default, but RocksDB switches
to prefix mode on its own whenever it can prove that won't change the result (based on the seek
key and `setIterateUpperBound`) — so you get the pruning without manually reasoning about when
it's safe. `setPrefixSameAsStart(true)` is separate: it bounds the *iteration*, stopping once you
cross into the next prefix, rather than affecting the seek's file-skipping.

`SliceTransform.newFixedPrefix(n)` is the only extractor shape currently wrapped (a variable-length
"capped prefix" extractor has no C API entry point yet — see [c-api-gaps.md](c-api-gaps.md)); pick
`n` to cover exactly the prefix your access pattern actually groups by.

## Delete a range of keys

A range tombstone is one operation regardless of how many keys it covers — far cheaper than deleting
them individually. The end key is **exclusive**:

```java
db.deleteRange("user:1".getBytes(), "user:5".getBytes());   // deletes user:1 … user:4
```

It also works inside a batch and per column family:

```java
try (var batch = WriteBatch.create()) {
    batch.deleteRange("user:1".getBytes(), "user:5".getBytes());
    batch.put("user:9".getBytes(), "zoe".getBytes());
    db.write(batch);
}
```

## Merge values without a read-modify-write

`merge(key, operand)` queues an operand for `key` instead of overwriting it. RocksDB folds the
base value and all queued operands together — lazily, whenever the merged value is actually
needed (`get()`, flush, compaction) — using a `MergeOperator` you attach via
`Options.setMergeOperator`. Without one attached, every `merge()` call fails with
`RocksDBException`.

For counters, use the built-in operator: it sums 8-byte little-endian `uint64` operands, entirely
on the native side.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true)
            .setMergeOperator(MergeOperator.uint64Add());
     var db = RocksDB.openReadWrite(dbPath, opts)) {

    db.merge("page-views".getBytes(), encodeUint64(1));
    db.merge("page-views".getBytes(), encodeUint64(1));
    db.merge("page-views".getBytes(), encodeUint64(3));

    long total = decodeUint64(db.get("page-views".getBytes()));   // 5, no read-modify-write
}
```

```java
static byte[] encodeUint64(long value) {
    return ByteBuffer.allocate(Long.BYTES).order(ByteOrder.LITTLE_ENDIAN).putLong(value).array();
}

static long decodeUint64(byte[] bytes) {
    return ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).getLong();
}
```

For anything else, `MergeOperator.custom(name, fn)` wires a Java `FullMergeFn` through RocksDB's
callback-based merge operator. `fn` may run on RocksDB's own background threads (flush,
compaction), so it must be thread-safe and must not throw. It receives zero-copy `MemorySegment`
views (`existingValue` is `null` for a new key) that are only valid during the call:

```java
MergeOperator.FullMergeFn keepMax = (key, existingValue, operands) -> {
    long max = existingValue == null ? Long.MIN_VALUE : parseLong(existingValue);
    for (MemorySegment operand : operands) {
        max = Math.max(max, parseLong(operand));
    }
    return Long.toString(max).getBytes();
};

try (var opts = Options.newOptions().setCreateIfMissing(true)
            .setMergeOperator(MergeOperator.custom("numeric-max", keepMax));
     var db = RocksDB.openReadWrite(dbPath, opts)) {

    db.merge("high-score".getBytes(), "17".getBytes());
    db.merge("high-score".getBytes(), "42".getBytes());
    db.merge("high-score".getBytes(), "9".getBytes());

    byte[] best = db.get("high-score".getBytes());   // "42"
}
```

```java
static long parseLong(MemorySegment segment) {
    return Long.parseLong(new String(segment.toArray(ValueLayout.JAVA_BYTE)));
}
```

A `MergeOperator` is attached once per column family at `Options`-configuration time — every
`merge()` on that column family shares the same interpretation of what merging means, so keep
different kinds of merge semantics (a counter vs. a max-tracker) in separate column families.

## Run a pessimistic transaction

`TransactionDB` locks keys as you touch them, so conflicts surface at write time.

```java
try (var options = Options.newOptions().setCreateIfMissing(true);
     var txnDbOptions = TransactionDBOptions.newTransactionDBOptions();
     var db = RocksDB.openTransaction(dbPath, options, txnDbOptions);
     var writeOptions = WriteOptions.newWriteOptions();
     var txn = db.beginTransaction(writeOptions)) {

    txn.put("a".getBytes(), "1".getBytes());
    txn.put("b".getBytes(), "2".getBytes());
    txn.commit();     // or txn.rollback()
}
```

Uncommitted writes are invisible to readers outside the transaction. To read a key *and* lock it for
the rest of the transaction, use `getForUpdate` — `exclusive = true` takes a write lock:

```java
try (var readOptions = ReadOptions.newReadOptions()) {
    byte[] current = txn.getForUpdate(readOptions, "counter".getBytes(), true);
    txn.put("counter".getBytes(), increment(current));
    txn.commit();
}
```

Savepoints roll back part of a transaction without abandoning all of it:

```java
txn.put("a".getBytes(), "1".getBytes());
txn.setSavePoint();
txn.put("b".getBytes(), "2".getBytes());
txn.rollbackToSavePoint();   // "b" is gone, "a" survives
txn.commit();
```

## Run an optimistic transaction

`OptimisticTransactionDB` takes no locks and detects conflicts at `commit()`, which then throws.
Prefer it when contention is rare.

```java
try (var options = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openOptimistic(dbPath, options);
     var writeOptions = WriteOptions.newWriteOptions();
     var txn = db.beginTransaction(writeOptions)) {

    txn.put("k".getBytes(), "v".getBytes());
    try {
        txn.commit();
    } catch (RocksDBException e) {
        // another writer touched the same key — retry the whole transaction
    }
}
```

## Expire keys automatically

`TtlDB` stamps each value with a write timestamp and drops expired entries during compaction.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openTtl(dbPath, opts, Duration.ofHours(24))) {
    db.put("session:1".getBytes(), "...".getBytes());
}
```

Expiry is **lazy**: an expired key can still be returned until a compaction covering its range runs.
Force one with `db.compactRange()` if a test needs determinism. `Duration.ZERO` disables expiry.

A negative TTL, or one longer than `Integer.MAX_VALUE` seconds, is rejected with `IllegalArgumentException`.
`db.getTtl()` returns the TTL you passed (RocksDB cannot report it), as an `Optional`.

To give each column family its own TTL, put it on the descriptor with `withTtl`. A descriptor without one never
expires its keys, and `getTtl()` is empty for this open:

```java
var families = List.of(
        ColumnFamilyDescriptor.of(ColumnFamilyName.DEFAULT).withTtl(Duration.ofHours(1)),
        ColumnFamilyDescriptor.of(ColumnFamilyName.of("sessions")).withTtl(Duration.ofHours(24)));

try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openTtl(dbPath, opts, families)) {
    // default expires after 1 hour, sessions after 24 hours
    db.createColumnFamily(ColumnFamilyDescriptor.of(ColumnFamilyName.of("cache")).withTtl(Duration.ofMinutes(10)));
}
```

Each column family must already exist when you open it this way. A family created without a TTL never expires its
keys, even in a database opened with a single TTL: give it one with `withTtl`. Only a `TtlDB` accepts a descriptor with a TTL: any other
open or `createColumnFamily` rejects it with `IllegalArgumentException` instead of ignoring it.

## Take a checkpoint

A checkpoint is a point-in-time directory of hard links — near-instant and cheap on the same
filesystem.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts);
     var checkpoint = Checkpoint.newCheckpoint(db)) {
    checkpoint.exportTo(checkpointDir);   // directory must not already exist
}

try (var copy = RocksDB.openReadOnly(checkpointDir)) {
    byte[] value = copy.get("k".getBytes());
}
```

The single-argument `exportTo` always flushes the WAL first; `exportTo(dir, MemorySize)` flushes only
when the WAL exceeds the given size (pass `MemorySize.ofBytes(Long.MAX_VALUE)` to never flush).
`Checkpoint.newCheckpoint` accepts any `RocksDBReadOperations` implementor — every DB type except
`TransactionDB`.

## Back up and restore

Backups are incremental across calls: unchanged SST files are shared, not recopied.

```java
try (var options = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, options);
     var engine = BackupEngine.open(backupDir, options)) {

    db.put("k".getBytes(), "v".getBytes());
    engine.createNewBackup(db, true);      // true = flush the memtable first

    for (BackupInfo info : engine.getBackupInfo()) {
        System.out.println(info.backupId() + " " + info.size() + " " + info.numberOfFiles());
    }

    engine.purgeOldBackups(3);             // keep the 3 newest
    engine.verifyBackup(BackupId.of(1));   // throws if corrupt
}
```

Restoring writes into an empty directory:

```java
try (var options = Options.newOptions();
     var engine = BackupEngine.open(backupDir, options);
     var restoreOptions = RestoreOptions.create()) {
    engine.restoreDbFromLatestBackup(restoreDir, restoreOptions);
    // or engine.restoreDbFromBackup(BackupId.of(2), restoreDir, restoreOptions);
}
```

Pass `flushBeforeBackup = false` only if you also restore the WAL directory; otherwise WAL-only
writes will be missing from the restored database. For rate limits, shared-file naming, and the
other knobs use the `BackupEngineOptions` overload of `BackupEngine.open` — see
[reference.md#backup-checkpoint-ingest](reference.md#backup-checkpoint-ingest).

## Bulk-load data with SST files

Writing an SST file directly and ingesting it bypasses the memtable and WAL entirely. Keys must be
added in **sorted order**.

```java
try (var options = Options.newOptions().setCreateIfMissing(true);
     var writer = SstFileWriter.newSstFileWriter(options)) {
    writer.open(sstPath);
    writer.put("aaa".getBytes(), "v1".getBytes());
    writer.put("bbb".getBytes(), "v2".getBytes());
    writer.finish();
}

try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts)) {
    db.ingestExternalFile(sstPath);
    // or db.ingestExternalFile(List.of(sst1, sst2));
}
```

`IngestExternalFileOptions.newIngestExternalFileOptions().setMoveFiles(true)` moves instead of
copying when the files are on the same filesystem.

## Tail the write-ahead log

Useful for change-data-capture, replication, and auditing: read every batch written after a known
sequence number.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts)) {
    SequenceNumber from = db.getLatestSequenceNumber();

    db.put("a".getBytes(), "1".getBytes());
    db.put("b".getBytes(), "2".getBytes());

    try (WalIterator it = db.getUpdatesSince(from)) {
        for (; it.isValid(); it.next()) {
            try (WalBatchResult batch = it.getBatch()) {
                System.out.println(batch.sequenceNumber() + ": " + batch.writeBatch().count());
            }
        }
        it.checkStatus();
    }
}
```

Each `WalBatchResult` owns a `WriteBatch` and must be closed. Old WAL files are recycled, so a
sequence number that has already been compacted away is no longer reachable — checkpoint your
position often.

## Capture and replay a workload

Record every operation on a database to a file, then reissue them against a different
database — useful for validating a config change or a new build against real traffic before
rollout, without a full A/B deployment.

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts);
     var traceOptions = TraceOptions.newTraceOptions().setSamplingFrequency(1)) {
    db.startTrace(tracePath, traceOptions);
    // ... production workload runs while the trace is captured ...
    db.endTrace();
}

try (var opts = Options.newOptions().setCreateIfMissing(true);
     var candidate = RocksDB.openReadWrite(candidatePath, opts);
     var replayer = Replayer.create(candidate, tracePath);
     var replayOptions = ReplayOptions.newReplayOptions().setNumThreads(4)) {
    replayer.prepare();
    replayer.replay(replayOptions);
}
```

`startTrace`/`endTrace` are available on every direct-DB type, including read-only and secondary
handles, since tracing captures reads as well as writes. `TraceOptions.setFilter(Set<TraceFilter>)`
excludes specific operation types — e.g. skip `Get`s to capture only the write path — and
`setSamplingFrequency` captures one operation out of every N instead of all of them. The C API has
no pluggable capture sink, so tracing always writes to a file; `Replayer` reissues that file's
operations against any target database, reading and decoding it internally.

### Trace file I/O or block cache accesses instead

`startTrace` captures database-level operations (`Get`/`Put`/...). Two independent trace streams
capture lower-level activity instead, useful when diagnosing I/O amplification or a cold block
cache rather than replaying application traffic:

```java
try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts);
     var traceOptions = TraceOptions.newTraceOptions()) {
    // Every file read/write/open/close/etc.
    db.startIoTrace(ioTracePath, traceOptions);
    // ... workload runs ...
    db.endIoTrace();
}

try (var opts = Options.newOptions().setCreateIfMissing(true);
     var db = RocksDB.openReadWrite(dbPath, opts);
     var traceOptions = BlockCacheTraceOptions.newBlockCacheTraceOptions().setSamplingFrequency(1);
     var writerOptions = BlockCacheTraceWriterOptions.newBlockCacheTraceWriterOptions()) {
    // Every block cache hit/miss, with block type and calling code path.
    db.startBlockCacheTrace(blockCacheTracePath, traceOptions, writerOptions);
    // ... workload runs ...
    db.endBlockCacheTrace();
}
```

`startBlockCacheTrace` also has a `TraceOptions` overload (matching `rocksdb_start_block_cache_trace`,
which reuses the same options type as `startTrace`/`startIoTrace`); reach for the
`BlockCacheTraceOptions`/`BlockCacheTraceWriterOptions` overload above
(`rocksdb_start_block_cache_trace_with_options`) when sampling and rollover size need to be tuned
independently. Neither the C API nor this library decodes these trace files — they're consumed by
RocksDB's own `block_cache_trace_analyzer` tool, not `Replayer`.

## Serve reads from a secondary instance

A secondary opens the *same* directory as a running primary, read-only, and catches up on demand.

```java
try (var options = Options.newOptions();
     var secondary = RocksDB.openSecondary(primaryPath, secondaryPath, options)) {
    secondary.tryCatchUpWithPrimary();
    byte[] value = secondary.get("k".getBytes());
}
```

`secondaryPath` is a private scratch directory for the secondary's own info logs; it is not a copy
of the data. The secondary only sees data the primary has flushed to SST files or WAL.

## Store large values in blob files

Blob storage keeps large values out of the LSM tree, so compaction moves keys instead of payloads.

```java
try (var options = Options.newOptions()
        .setCreateIfMissing(true)
        .setEnableBlobFiles(true)
        .setMinBlobSize(MemorySize.ofKB(4))
        .setBlobFileSize(MemorySize.ofMB(256))
        .setBlobCompressionType(CompressionType.ZSTD)
        .setEnableBlobGc(true);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    db.put("k".getBytes(), largeValue);
}
```

Values below `minBlobSize` stay inline in the SST. Blob activity is visible through
`Property.BLOB_STATS` and `Property.NUM_BLOB_FILES`.

## Tune the block cache and bloom filters

```java
try (var cache = LRUCache.newLRUCache(MemorySize.ofMB(512));
     var tableConfig = BlockBasedTableOptions.newBlockBasedConfig()
             .setBlockCache(cache)
             .setBlockSize(MemorySize.ofKB(16))
             .setFilterPolicy(FilterPolicy.newBloom(10))
             .setCacheIndexAndFilterBlocks(true);
     var options = Options.newOptions()
             .setCreateIfMissing(true)
             .setTableFormatConfig(tableConfig);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ...
}
```

`HyperClockCache.newHyperClockCache(capacity, estimatedEntryCharge)` is the alternative to
`LRUCache`, designed to scale better under heavy concurrency; pass `MemorySize.ZERO` as the charge
to let RocksDB estimate it. `FilterPolicy.newRibbon(10)` is the Bloom successor — better space
efficiency at a similar query cost and the same false-positive rate.

`setFilterPolicy` and `setBlockCache` transfer ownership to the table options; `setTableFormatConfig`
transfers the table options to `Options`. Keeping them in the try-with-resources block is still
correct — a transferred object's `close()` is a no-op.

## Throttle background I/O

```java
try (var rateLimiter = RateLimiter.create(MemorySize.ofMB(10));   // 10 MB/s
     var options = Options.newOptions()
             .setCreateIfMissing(true)
             .setRateLimiter(rateLimiter);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ...
}
```

`RateLimiter.createAutoTuned(...)` lets RocksDB adjust the limit to the observed workload;
`RateLimiter.createWithMode(...)` selects whether reads, writes, or all I/O are limited.

## Cap disk usage

```java
try (var env = Env.defaultEnv();
     var sstFileManager = SstFileManager.create(env)
             .setMaxAllowedSpaceUsage(MemorySize.ofGB(10))
             .setDeleteRateBytesPerSecond(MemorySize.ofMB(64));
     var options = Options.newOptions()
             .setCreateIfMissing(true)
             .setSstFileManager(sstFileManager);
     var db = RocksDB.openReadWrite(dbPath, options)) {

    if (sstFileManager.isMaxAllowedSpaceReached()) {
        // writes are now failing with RocksDBException
    }
}
```

Throttling deletions keeps file removal from starving foreground I/O on slow disks.

## Spread SST files across several disks

Put hot data on a fast disk and let older data spill to a bigger, slower one. SST files fill the first
path up to its target size, then move on to the next; the WAL and MANIFEST stay in the database
directory.

```java
try (var options = Options.newOptions()
        .setCreateIfMissing(true)
        .setDbPaths(List.of(
                DbPath.of(Path.of("/mnt/nvme/db"), MemorySize.ofGB(100)),
                DbPath.of(Path.of("/mnt/hdd/db"), MemorySize.ofGB(2000))));
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ...
}
```

`setCfPaths` is the per-column-family equivalent and takes precedence over `setDbPaths` when set.
Create the directories beforehand; RocksDB offers no getter, so keep the list around if you need it
again.

## Inspect properties and statistics

Properties are per-database counters and reports, typed by the `Property` enum:

```java
Optional<String> stats = db.getProperty(Property.STATS);
OptionalLong keys = db.getLongProperty(Property.ESTIMATE_NUM_KEYS);
```

Statistics are opt-in on `Options` and survive for the life of the database:

```java
try (var options = Options.newOptions()
        .setCreateIfMissing(true)
        .enableStatistics()
        .setStatisticsLevel(StatsLevel.ALL);
     var db = RocksDB.openReadWrite(dbPath, options);
     var histogram = StatisticsHistogramData.newStatisticsHistogramData()) {

    db.get("k".getBytes());

    long hits = options.getTickerCount(TickerType.BLOCK_CACHE_HIT);
    options.getHistogramData(HistogramType.DB_GET, histogram);
    System.out.println(histogram.getP99() + " µs at p99");
}
```

There is no combined statistics object across several DB instances the way C++'s
`std::shared_ptr<Statistics>` allows — `c.h` has no `rocksdb_statistics_t` to build once and
attach to multiple `Options` (see [c-api-gaps.md](c-api-gaps.md)'s Type B entry). Each DB's
`Options` tracks its own counters independently; combine them in Java by summing the ticker you
care about across the `Options` instances you kept open:

```java
long totalHits = openDbOptions.stream()
        .mapToLong(o -> o.getTickerCount(TickerType.BLOCK_CACHE_HIT))
        .sum();
```

## Publish metrics to Micrometer

> **Beta:** meter names, tags and default sets may still change in a minor release.

With the BOM imported (see [the tutorial](tutorial.md#2-add-the-dependencies)), add the module next
to your native artifact. It brings `micrometer-core` along; if your application already has a
Micrometer version (Spring Boot pins one), Maven uses that one:

```xml
<dependency>
  <groupId>io.github.dfa1</groupId>
  <artifactId>rocksdbffm-micrometer</artifactId>
</dependency>
```

Bind one `RocksDBMetrics` per database. Meters read RocksDB only when the registry samples them;
there is no background thread:

```java
try (var options = Options.newOptions().setCreateIfMissing(true).enableStatistics();
     var db = RocksDB.openReadWrite(dbPath, options);
     var metrics = RocksDBMetrics.builder(db)
             .statistics(options)                      // tickers + histograms; omit for properties only
             .tags(Tags.of("db", "users"))
             .build()) {
    metrics.bindTo(registry);
    // ...
}
```

Declare `metrics` after `db` so it closes first: `close()` removes the meters, and a meter read
after the database closed reports `NaN` instead of throwing. Keep the `Options` open, and don't drop
a bound column family, until then. Give each database its own tag: `bindTo` throws if a meter with
the same name and tags is already registered. A `TransactionDB` can't be bound yet.

### What gets published

- Tickers become counters: `rocksdb.block.cache.hit`.
- Histograms become RocksDB-computed percentile gauges, `rocksdb.db.get.percentile{phi=0.99}`, plus
  `.max`, `.count` and `.sum`. They are cumulative since the database was opened, in RocksDB's units
  (microseconds for latencies): the C API exposes no buckets for Micrometer to aggregate.
- Numeric properties become gauges: `rocksdb.estimate-num-keys`.

On a Prometheus registry the same meters read:

```
rocksdb_block_cache_hit_total{db="users"} 1234
rocksdb_db_get_percentile{db="users",phi="0.99"} 12.0
rocksdb_db_get_count_total{db="users"} 1
rocksdb_estimate_num_keys{db="users"} 1
```

### Statistics or properties only

Statistics are not free: `enableStatistics()` adds a few percent to every read and write. Properties
cost nothing until a scrape reads them. Leave out `.statistics(options)` to publish properties only;
passing `Options` without `enableStatistics()` fails in `build()` rather than publishing zeros.

### Choose what to publish

The defaults are `RocksDBMetrics.DEFAULT_TICKERS`, `DEFAULT_HISTOGRAMS` and `DEFAULT_PROPERTIES`.
Each setter replaces its set. `columnFamilies(...)` publishes one gauge per column family, tagged
`cf`, for the per-column-family properties; database-wide ones (running compactions, snapshots,
write stops) stay a single gauge without `cf`. Use the same choice for every database bound to one
registry, since a name can't carry different tag keys:

```java
var metrics = RocksDBMetrics.builder(db)
        .statistics(options)
        .tickers(Set.of(TickerType.BLOCK_CACHE_HIT, TickerType.BLOCK_CACHE_MISS))
        .histograms(Set.of(HistogramType.DB_GET))
        .properties(Set.of(Property.ESTIMATE_NUM_KEYS, Property.LIVE_SST_FILES_SIZE))
        .columnFamilies(List.copyOf(db.getColumnFamilies().values()))
        .build();
```

### Spring Boot

Boot binds every `MeterBinder` bean to its registry, and destroys beans in reverse dependency order,
so the binder closes before the database and the database before its options:

```java
@Configuration
class RocksConfig {

    @Bean(destroyMethod = "close")
    Options rocksOptions() {
        return Options.newOptions().setCreateIfMissing(true).enableStatistics();
    }

    @Bean(destroyMethod = "close")
    ReadWriteDB usersDb(Options rocksOptions) {
        return RocksDB.openReadWrite(Path.of("/data/users"), rocksOptions);
    }

    @Bean(destroyMethod = "close")
    RocksDBMetrics usersDbMetrics(ReadWriteDB usersDb, Options rocksOptions) {
        return RocksDBMetrics.builder(usersDb)
                .statistics(rocksOptions)
                .tags(Tags.of("db", "users"))
                .build();
    }
}
```

## Inspect a database with ldb and sst_dump

`ldb` (offline database inspection/admin) and `sst_dump` (single SST file inspection) are RocksDB's
own command-line tools — not part of `rocksdb/c.h`, so nothing else in this library wraps them.
`rocksdbffm-tool-ldb` and `rocksdbffm-tool-sstdump` run the bundled binaries as subprocesses, either
programmatically or as a `java -jar`/`java -cp` CLI. Add the module plus a native artifact for your
platform, same as `rocksdbffm-core`:

```kotlin
implementation("io.github.dfa1:rocksdbffm-tool-ldb")
implementation("io.github.dfa1:rocksdbffm-tool-sstdump")
runtimeOnly("io.github.dfa1:rocksdbffm-native-linux-x86_64")
```

Both tools need the target database or SST file to not be open elsewhere — close your `RocksDB`
handle first:

```java
import io.github.dfa1.rocksdbffm.NativeTool;
import io.github.dfa1.rocksdbffm.ldb.LdbTool;
import io.github.dfa1.rocksdbffm.sstdump.SstDumpTool;
import io.github.dfa1.rocksdbffm.sstdump.SstDumpCommand;

NativeTool.Result result = LdbTool.checkConsistency(dbPath);
if (!result.isSuccess()) {
    System.out.println(result.stdout()); // ldb's own diagnostic output
}

LdbTool.manifestDump(dbPath, /* verbose */ true);

// Escape hatch for the ~30 other ldb subcommands not given a dedicated method:
LdbTool.run(dbPath, "list_file_range_deletes", "--max_keys=100");

SstDumpTool.request(sstFilePath)
        .command(SstDumpCommand.SCAN)
        .outputHex()
        .run();
```

A non-zero `NativeTool.Result.exitCode()` is a normal answer from the tool (e.g. "this database is
inconsistent"), not a failure of this library, so it's reported as a value rather than thrown. Only
a failure to launch or wait for the subprocess itself throws `UncheckedIOException`.

For direct command-line use without writing Java, both jars declare a `Main-Class` and forward
arguments verbatim to the underlying tool:

```console
$ java -cp rocksdbffm-tool-ldb.jar:rocksdbffm-core.jar:rocksdbffm-native-linux-x86_64.jar \
    io.github.dfa1.rocksdbffm.ldb.Main checkconsistency --db=/path/to/db
```

A bare `java -jar rocksdbffm-tool-ldb.jar` won't find the native dependency on its own — `-jar` ignores
`-cp`, so the native artifact jar needs to be on the classpath some other way (`-cp` as above, or a
manifest `Class-Path` entry if you copy the dependency jars alongside).

On `windows-*` classifiers, `ldb.exe`/`sst_dump.exe` are statically linked (a RocksDB CMake
constraint — see `docs/adr/0008-ldb-sst-dump-dynamic-linking.md`), so noticeably larger than the
macOS/Linux binaries but otherwise work the same way, no extra setup required.

## Profile a single operation

`PerfContext` is thread-local and measures the calling thread only.

```java
PerfContext.setPerfLevel(PerfLevel.ENABLE_COUNT);
try (var perf = PerfContext.newPerfContext()) {     // resets the counters
    db.get("k".getBytes());

    long comparisons = perf.metric(PerfMetric.USER_KEY_COMPARISON_COUNT);
    long cacheHits = perf.metric(PerfMetric.BLOCK_CACHE_HIT_COUNT);
    System.out.println(perf.report(true));          // true = skip zero counters
} finally {
    PerfContext.setPerfLevel(PerfLevel.DISABLE);
}
```

`PerfContext.currentPerfContext()` reads the counters without resetting them. `ENABLE_TIME` adds
timing at a measurable cost — leave the level at `DISABLE` in production.

## Route RocksDB logs into your logger

```java
try (var logger = Logger.newCallbackLogger(LogLevel.INFO,
        (level, message) -> slf4jLogger.info("[rocksdb {}] {}", level, message));
     var options = Options.newOptions()
             .setCreateIfMissing(true)
             .setInfoLog(logger)
             .setInfoLogLevel(LogLevel.INFO);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ...
}
```

The callback runs on RocksDB's own threads and **must not throw**. `Logger.newStderrLogger(level,
prefix)` is the zero-setup alternative.

## Observe flushes and compactions

Implement only the `EventNotifier` methods you care about — all eight have no-op defaults.

```java
EventNotifier notifier = new EventNotifier() {
    @Override
    public void onFlushCompleted(FlushJobInfo info) {
        metrics.flushCompleted(info.columnFamilyName(), info.flushReason());
    }

    @Override
    public void onCompactionCompleted(CompactionJobInfo info) {
        metrics.compactionCompleted(info.outputLevel(), info.compactionReason());
    }

    @Override
    public void onStallConditionsChanged(WriteStallInfo info) {
        metrics.writeStall(info.previous(), info.current());
    }
};

try (var options = Options.newOptions()
        .setCreateIfMissing(true)
        .addEventListener(notifier);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ...
}
```

Three rules, all consequences of these callbacks running on RocksDB's background threads rather
than yours:

- **Be thread-safe.** Several background threads can be inside your notifier at once.
- **Do not throw.** An escaping exception is caught and logged, never propagated into native code.
- **Do not retain the `*Info` argument.** It is a zero-copy view over memory RocksDB owns only for
  the duration of the call. Copy out the fields you need, as above.

`addEventListener` may be called repeatedly to register several independent notifiers.

Registering a notifier also installs a JVM shutdown hook that stops RocksDB's background threads
before the process exits; without it `System.exit()` would deadlock. You do not need to do
anything, but see
[explanation.md#background-thread-callbacks](explanation.md#background-thread-callbacks) if you
run your own shutdown sequencing.

## Compact manually

```java
db.compactRange();                                             // whole keyspace
db.compactRange("a".getBytes(), "m".getBytes());               // a subrange
db.suggestCompactRange("a".getBytes(), "m".getBytes());        // hint, returns immediately

try (var compactOptions = CompactOptions.newCompactOptions()
        .setChangeLevel(true)
        .setTargetLevel(3)) {
    db.compactRange(compactOptions, "a".getBytes(), "m".getBytes());
}
```

`compactRange` blocks until done. To wait for *background* compaction to settle — before a clean
shutdown, for example:

```java
try (var waitOptions = WaitForCompactOptions.create()
        .setFlush(true)
        .setTimeout(Duration.ofMinutes(5))) {
    db.waitForCompact(waitOptions);
}
```

`db.disableFileDeletions()` / `enableFileDeletions()` bracket an external copy of the live files.

## Split SST files on a key prefix

`SstPartitionerFactory` forces a new output SST file whenever a key's prefix changes, instead of
letting compaction pack unrelated prefixes into the same file — useful when you delete or ingest
data one prefix at a time and want that operation to touch as few files as possible.

```java
try (var partitioner = SstPartitionerFactory.newFixedPrefix(4);
     var options = Options.newOptions()
             .setCreateIfMissing(true)
             .setSstPartitionerFactory(partitioner);
     var db = RocksDB.openReadWrite(dbPath, options)) {
    // ... writes ...
    db.compactRange();
}
```

It's set on `Options` like any other table-level knob — no column family involved, and it applies
to the default column family the same way it would to any other.

Two things about *when* it takes effect are easy to miss:

- **Partitioning only happens during compaction, never during a memtable flush**, and it never
  splits a compaction's output at level 0 either — so writing keys and immediately flushing will
  never show split files; you need a compaction that outputs to L1 or below (automatic, or a
  manual `compactRange()`).
- **Reopening a database with a newly-attached factory does not retroactively repartition existing
  files.** Only a compaction that actually runs under the new factory does. If the keyspace is
  already fully compacted, a plain `compactRange()` finds nothing to merge and is a no-op — force
  it with `setBottommostLevelCompaction(true)`:

  ```java
  try (var compactOptions = CompactOptions.newCompactOptions()
             .setBottommostLevelCompaction(true)) {
    db.compactRange(compactOptions, null, null);
  }
  ```

Only the built-in fixed-prefix shape is wrapped — there is no callback-based custom partitioner
(`rocksdb_sst_partitioner_factory_t` has no callback constructor in `c.h`, unlike
`CompactionFilterFactory`; see [c-api-gaps.md](c-api-gaps.md)).

## Build the native library from source

Only needed when working on this repository — consumers of the published artifacts don't need any
of this; see the [Quickstart](../README.md#quickstart) instead.

### Prerequisites

| Tool                  | Version | Notes                                                                 |
|:----------------------|:--------|:-----------------------------------------------------------------------|
| JDK                   | 25+     | first LTS with stable `java.lang.foreign`                              |
| Zig                   | 0.17.x  | on `PATH`; compiles the vendored RocksDB C/C++ sources via `zig cc`/`zig c++` |
| Git                   | any     | needed for the `rocksdb` submodule                                     |
| CMake                 | any     | on `PATH`; builds the bundled Snappy codec on every target            |
| `make`/Ninja          | any     | Windows targets only (macOS/Linux already ship `make`)                 |

Maven itself is *not* required — the repo ships the Maven Wrapper (`./mvnw`/`./mvnw.cmd`), which
downloads the pinned Maven version on first run. Never use a system `mvn`.

**Installing Zig** — download a release archive from
[ziglang.org/download](https://ziglang.org/download/) and put the extracted `zig` binary on
`PATH`, or use a version manager (`asdf install zig 0.17.0`, `mise use zig@0.17.0`). On macOS,
`brew install zig` works too while Homebrew's current release is 0.17.x. Confirm with:

```bash
zig version   # must print 0.17.x — the build scripts reject any other release
```

**Installing CMake** — `brew install cmake` on macOS, `apt install cmake` (or your distro's
equivalent) on Linux, or a release from [cmake.org/download](https://cmake.org/download/).

### Clone and build

```bash
git clone --recurse-submodules https://github.com/dfa1/rocksdb-ffm.git
cd rocksdb-ffm
./mvnw test
```

If you already cloned without `--recurse-submodules` (the build fails with `rocksdb/` empty or
missing headers), fetch the submodule after the fact:

```bash
git submodule update --init --recursive
```

`./mvnw test` (same for `compile`/`package`) auto-detects your host OS/arch and cross-compiles
RocksDB for just that one `native/*` classifier — no separate build step and no profile flag
needed for a local, single-platform build. Add `-Pall-natives` only to build every classifier
regardless of host (what CI and releases use):

```bash
./mvnw test -Pall-natives
```

**NEVER run `mvn install` or `./mvnw install`** — it pollutes `~/.m2` with local artifacts.

## Run the benchmarks

```bash
./mvnw test-compile -q
./scripts/benchmark.sh
```

The script runs the FFM and JNI JMH suites and prints a side-by-side table. Published results and
the methodology caveats are in [benchmarks.md](benchmarks.md).
