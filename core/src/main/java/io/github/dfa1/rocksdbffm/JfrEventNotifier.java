package io.github.dfa1.rocksdbffm;

import jdk.jfr.Category;
import jdk.jfr.DataAmount;
import jdk.jfr.Description;
import jdk.jfr.Event;
import jdk.jfr.Label;
import jdk.jfr.Name;
import jdk.jfr.StackTrace;
import jdk.jfr.Timespan;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/// An [EventNotifier] that records RocksDB's background activity as JDK Flight Recorder events, so
/// flushes, compactions and write stalls show up in a JFR timeline next to GC pauses and thread
/// states. RocksDB runs that work on its own native threads, which JFR cannot otherwise see.
///
/// ```
/// try (var opts = Options.newOptions().setCreateIfMissing(true)
///         .addEventListener(JfrEventNotifier.create());
///      var db = RocksDB.openReadWrite(dbPath, opts)) {
///     ...
/// }
/// ```
///
/// | Event                             | Kind     | Spans                                              |
/// |:----------------------------------|:---------|:---------------------------------------------------|
/// | `rocksdbffm.Flush`                | duration | flush begin → completed                            |
/// | `rocksdbffm.Compaction`           | duration | compaction begin → completed                       |
/// | `rocksdbffm.WriteStall`           | duration | one [WriteStallCondition] other than `NORMAL`      |
/// | `rocksdbffm.MemTableSealed`       | instant  |                                                    |
/// | `rocksdbffm.BackgroundError`      | instant  |                                                    |
/// | `rocksdbffm.ExternalFileIngested` | instant  |                                                    |
///
/// With no recording running, a callback costs little more than an `isEnabled()`/`shouldCommit()`
/// check, and nothing is retained beyond one pending flush per thread and column family (see
/// [#onFlushBegin(FlushJobInfo)]), one pending compaction per thread and one open stall per
/// column family. Nothing else in this library references
/// `jdk.jfr`, so a runtime image without that module works as long as this class is never loaded.
///
/// Use one instance per database: write stalls are tracked by column family name (compared as raw bytes, so
/// two families whose display strings coincide stay apart), which RocksDB's
/// callback does not qualify with a database. A flush, compaction or stall already in progress
/// when a recording starts is not recorded.
///
/// RocksDB delivers one column family's stall transitions from different threads, so two
/// transitions close together can arrive out of order. A stall caught in that is dropped rather
/// than recorded with wrong timing.
public final class JfrEventNotifier implements EventNotifier {

    private final SstFileManager sstFileManager;
    private final Map<FlushSlot, PendingFlush> flushes;
    private final Map<Long, PendingCompaction> compactions;
    private final Map<ColumnFamilyName, OpenStall> stalls;

    private JfrEventNotifier(SstFileManager sstFileManager) {
        this.sstFileManager = sstFileManager;
        this.flushes = new ConcurrentHashMap<>();
        this.compactions = new ConcurrentHashMap<>();
        this.stalls = new ConcurrentHashMap<>();
    }

    static {
        // load every event class here, not inside the first RocksDB callback that needs it,
        // which would widen the stall-transition race described in onStallConditionsChanged
        new FlushEvent();
        new CompactionEvent();
        new WriteStallEvent();
        new MemTableSealedEvent();
        new BackgroundErrorEvent();
        new ExternalFileIngestedEvent();
    }

    /// Creates a notifier whose flush, compaction and ingestion events carry no SST space fields
    /// (they stay `0`/`false`).
    ///
    /// @return a new notifier
    public static JfrEventNotifier create() {
        return new JfrEventNotifier(null);
    }

    /// Creates a notifier that also records `sstFileManager`'s total size, trash size and
    /// space-limit flag on every flush, compaction and ingestion event — the only moments SST
    /// space changes, so no timer is needed. Pass the same instance given to
    /// [Options#setSstFileManager(SstFileManager)], and keep it open as long as the database.
    ///
    /// @param sstFileManager the manager to read space usage from
    /// @return a new notifier
    public static JfrEventNotifier create(SstFileManager sstFileManager) {
        return new JfrEventNotifier(Objects.requireNonNull(sstFileManager, "sstFileManager"));
    }

    /// Starts a `rocksdbffm.Flush` event if a recording has it enabled.
    ///
    /// A failed flush never reaches [#onFlushCompleted(FlushJobInfo)], so the pending event is
    /// keyed by thread and column family rather than by job: the next flush there replaces it
    /// instead of it leaking.
    ///
    /// @param info details of the flush about to run
    @Override
    public void onFlushBegin(FlushJobInfo info) {
        var event = new FlushEvent();
        if (event.isEnabled()) {
            event.begin();
            flushes.put(new FlushSlot(info.threadId(), info.columnFamilyId()), new PendingFlush(info.jobId(), event));
        }
    }

    /// Commits the `rocksdbffm.Flush` event started by [#onFlushBegin(FlushJobInfo)].
    ///
    /// @param info details of the completed flush
    @Override
    public void onFlushCompleted(FlushJobInfo info) {
        if (flushes.isEmpty()) {
            return;
        }
        PendingFlush pending = flushes.remove(new FlushSlot(info.threadId(), info.columnFamilyId()));
        if (pending == null || pending.jobId() != info.jobId()) {
            return; // nothing started, or left over from a flush that failed
        }
        FlushEvent event = pending.event();
        event.end();
        if (event.shouldCommit()) {
            event.columnFamily = info.columnFamilyName().toString();
            event.reason = nameOf(info::flushReason);
            event.fileNumber = info.fileNumber();
            event.triggeredWritesSlowdown = info.triggeredWritesSlowdown();
            event.triggeredWritesStop = info.triggeredWritesStop();
            recordSstSpace(event);
            event.commit();
        }
    }

    /// Starts a `rocksdbffm.Compaction` event if a recording has it enabled.
    ///
    /// RocksDB skips [#onCompactionCompleted(CompactionJobInfo)] when the database closes in the
    /// middle of a compaction, so the pending event is keyed by thread rather than by job: a thread
    /// runs one compaction at a time, and the next one there replaces it instead of it leaking.
    ///
    /// @param info details of the compaction about to run
    @Override
    public void onCompactionBegin(CompactionJobInfo info) {
        var event = new CompactionEvent();
        if (event.isEnabled()) {
            event.begin();
            compactions.put(info.threadId(), new PendingCompaction(info.jobId(), event));
        }
    }

    /// Commits the `rocksdbffm.Compaction` event started by
    /// [#onCompactionBegin(CompactionJobInfo)].
    ///
    /// @param info details of the completed compaction
    @Override
    public void onCompactionCompleted(CompactionJobInfo info) {
        if (compactions.isEmpty()) {
            return;
        }
        PendingCompaction pending = compactions.remove(info.threadId());
        if (pending == null || pending.jobId() != info.jobId()) {
            return; // nothing started, or left over from a compaction the database closed on
        }
        CompactionEvent event = pending.event();
        event.end();
        if (event.shouldCommit()) {
            event.columnFamily = info.columnFamilyName().toString();
            event.reason = nameOf(info::compactionReason);
            event.inputLevel = info.baseInputLevel();
            event.outputLevel = info.outputLevel();
            event.inputFiles = info.inputFilesCount();
            event.outputFiles = info.outputFilesCount();
            event.inputBytes = info.totalInputBytes().toBytes();
            event.outputBytes = info.totalOutputBytes().toBytes();
            event.inputRecords = info.inputRecords();
            event.outputRecords = info.outputRecords();
            event.elapsed = info.elapsed().toNanos();
            event.compression = nameOf(info::compression);
            event.aborted = info.aborted();
            recordSstSpace(event);
            event.commit();
        }
    }

    /// Commits the `rocksdbffm.ExternalFileIngested` event.
    ///
    /// @param info details of the ingested file
    @Override
    public void onExternalFileIngested(ExternalFileIngestionInfo info) {
        var event = new ExternalFileIngestedEvent();
        if (event.shouldCommit()) {
            event.columnFamily = info.columnFamilyName().toString();
            event.externalFile = info.externalFilePath().toString();
            event.internalFile = info.internalFilePath().toString();
            event.globalSequenceNumber = info.globalSequenceNumber().toLong();
            recordSstSpace(event);
            event.commit();
        }
    }

    /// Commits the `rocksdbffm.BackgroundError` event.
    ///
    /// @param reason which subsystem reported the error
    /// @param error  the error RocksDB recorded; `null` when its status had already been cleared
    @Override
    public void onBackgroundError(BackgroundErrorReason reason, RocksDBException error) {
        var event = new BackgroundErrorEvent();
        if (event.shouldCommit()) {
            event.reason = reason.name();
            event.message = error == null ? null : error.getMessage();
            event.commit();
        }
    }

    /// Ends the column family's open `rocksdbffm.WriteStall` event, if any, and starts a new one
    /// when the new condition is not `NORMAL`.
    ///
    /// @param info the new and previous stall conditions
    @Override
    public void onStallConditionsChanged(WriteStallInfo info) {
        recordStall(info.columnFamilyName(), info.previous(), info.current());
    }

    /// The state machine behind [#onStallConditionsChanged(WriteStallInfo)], split out so tests can
    /// drive it with transitions in any order.
    void recordStall(ColumnFamilyName columnFamily, WriteStallCondition previous, WriteStallCondition current) {
        var next = new WriteStallEvent();
        if (stalls.isEmpty() && !next.isEnabled()) {
            return;
        }
        // ponytail: RocksDB delivers one column family's transitions from different threads, so
        // transitions closer together than that delivery skew can arrive out of order: the stall
        // is then dropped or, across several reordered steps, mis-timed. Matching `previous`
        // against the open condition stops the common close-before-open case from turning into
        // one long bogus stall. Needs a per-transition sequence number from RocksDB to fix fully.
        stalls.compute(columnFamily, (cf, open) -> {
            if (open != null && open.condition() == previous) {
                open.event().end();
                open.event().commit();
            }
            if (current == WriteStallCondition.NORMAL || !next.isEnabled()) {
                return null;
            }
            next.columnFamily = cf.toString();
            next.condition = current.name();
            next.begin();
            return new OpenStall(current, next);
        });
    }

    /// Commits the `rocksdbffm.MemTableSealed` event.
    ///
    /// @param info details of the sealed memtable
    @Override
    public void onMemTableSealed(MemTableInfo info) {
        var event = new MemTableSealedEvent();
        if (event.shouldCommit()) {
            event.columnFamily = info.columnFamilyName().toString();
            event.entries = info.numEntries();
            event.deletes = info.numDeletes();
            event.commit();
        }
    }

    /// Number of flush events started but not yet committed or replaced, for tests.
    int pendingFlushes() {
        return flushes.size();
    }

    /// Number of write stall events currently open, for tests.
    int openStalls() {
        return stalls.size();
    }

    private void recordSstSpace(SstSpaceEvent event) {
        if (sstFileManager == null) {
            return;
        }
        try {
            long total = sstFileManager.getTotalSize().toBytes();
            long trash = sstFileManager.getTotalTrashSize().toBytes();
            boolean limitReached = sstFileManager.isMaxAllowedSpaceReached();
            event.sstTotalSize = total;
            event.sstTrashSize = trash;
            event.sstSpaceLimitReached = limitReached;
        } catch (IllegalStateException _) {
            // the manager was closed before the database: keep the event, SST space fields stay 0/false
        }
    }

    /// An enum value this library doesn't know yet (RocksDB added one) must not cost the event,
    /// so it is recorded as `UNKNOWN`.
    private static String nameOf(Supplier<? extends Enum<?>> value) {
        try {
            return value.get().name();
        } catch (IllegalArgumentException _) {
            return "UNKNOWN";
        }
    }

    /// One flush runs at a time per thread and column family; an atomic flush shares one `jobId`
    /// across column families, so the job id alone can't key it.
    private record FlushSlot(long threadId, int columnFamilyId) {
    }

    private record PendingFlush(int jobId, FlushEvent event) {
    }

    private record PendingCompaction(int jobId, CompactionEvent event) {
    }

    private record OpenStall(WriteStallCondition condition, WriteStallEvent event) {
    }

    @Category("RocksDB")
    @StackTrace(false)
    abstract static class SstSpaceEvent extends Event {
        @Label("SST Total Size")
        @Description("SstFileManager total SST size; 0 without an SstFileManager")
        @DataAmount
        long sstTotalSize;

        @Label("SST Trash Size")
        @DataAmount
        long sstTrashSize;

        @Label("SST Space Limit Reached")
        boolean sstSpaceLimitReached;
    }

    @Name("rocksdbffm.Flush")
    @Label("Flush")
    @Category("RocksDB")
    @StackTrace(false)
    static final class FlushEvent extends SstSpaceEvent {
        @Label("Column Family")
        String columnFamily;

        @Label("Reason")
        String reason;

        @Label("File Number")
        long fileNumber;

        @Label("Triggered Writes Slowdown")
        boolean triggeredWritesSlowdown;

        @Label("Triggered Writes Stop")
        boolean triggeredWritesStop;
    }

    @Name("rocksdbffm.Compaction")
    @Label("Compaction")
    @Category("RocksDB")
    @StackTrace(false)
    static final class CompactionEvent extends SstSpaceEvent {
        @Label("Column Family")
        String columnFamily;

        @Label("Reason")
        String reason;

        @Label("Input Level")
        int inputLevel;

        @Label("Output Level")
        int outputLevel;

        @Label("Input Files")
        long inputFiles;

        @Label("Output Files")
        long outputFiles;

        @Label("Input Bytes")
        @DataAmount
        long inputBytes;

        @Label("Output Bytes")
        @DataAmount
        long outputBytes;

        @Label("Input Records")
        long inputRecords;

        @Label("Output Records")
        long outputRecords;

        @Label("Elapsed")
        @Description("RocksDB's own measurement of the compaction's run time")
        @Timespan
        long elapsed;

        @Label("Compression")
        String compression;

        @Label("Aborted")
        boolean aborted;
    }

    @Name("rocksdbffm.WriteStall")
    @Label("Write Stall")
    @Category("RocksDB")
    @StackTrace(false)
    static final class WriteStallEvent extends Event {
        @Label("Column Family")
        String columnFamily;

        @Label("Condition")
        String condition;
    }

    @Name("rocksdbffm.MemTableSealed")
    @Label("MemTable Sealed")
    @Category("RocksDB")
    @StackTrace(false)
    static final class MemTableSealedEvent extends Event {
        @Label("Column Family")
        String columnFamily;

        @Label("Entries")
        long entries;

        @Label("Deletes")
        long deletes;
    }

    @Name("rocksdbffm.BackgroundError")
    @Label("Background Error")
    @Category("RocksDB")
    @StackTrace(false)
    static final class BackgroundErrorEvent extends Event {
        @Label("Reason")
        String reason;

        @Label("Message")
        String message;
    }

    @Name("rocksdbffm.ExternalFileIngested")
    @Label("External File Ingested")
    @Category("RocksDB")
    @StackTrace(false)
    static final class ExternalFileIngestedEvent extends SstSpaceEvent {
        @Label("Column Family")
        String columnFamily;

        @Label("External File")
        String externalFile;

        @Label("Internal File")
        String internalFile;

        @Label("Global Sequence Number")
        long globalSequenceNumber;
    }
}
