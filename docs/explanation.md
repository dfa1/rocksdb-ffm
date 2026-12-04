# Explanation

Why the library is built the way it is: the constraints it accepts, the trade-offs behind the API
shape, and how the native library gets loaded.

Nothing here is needed to use the library — for that see the [tutorial](tutorial.md) and the
[how-to guides](how-to.md); for what exists, see [reference.md](reference.md).

- [Why FFM instead of JNI](#why-ffm-instead-of-jni)
- [The C API is the whole contract](#the-c-api-is-the-whole-contract)
- [Lifecycle and ownership](#lifecycle-and-ownership)
- [Only valid operations](#only-valid-operations)
- [Errors are always loud](#errors-are-always-loud)
- [Background thread callbacks](#background-thread-callbacks)
- [Domain types instead of raw scalars](#domain-types-instead-of-raw-scalars)
- [Three access tiers](#three-access-tiers)
- [Static factories, no public constructors](#static-factories-no-public-constructors)
- [Native library loading](#native-library-loading)
- [Building with Zig](#building-with-zig)
- [What is not wrapped yet](#what-is-not-wrapped-yet)

---

## Why FFM instead of JNI

The official Java binding, `rocksdbjni`, is a JNI wrapper: every mapped function needs hand-written
C++ glue, compiled per platform, kept in sync with the C++ core. That glue is the bottleneck. New
features land in the RocksDB C++ core well before they reach the Java API — at the time of writing,
`rocksdbjni`'s newest release is 11.8.1, while the vendored core is already at 11.14.0.

With `java.lang.foreign`, a new function is a `MethodHandle` and a `FunctionDescriptor` in a Java
file. There is no second language in the build, no per-platform glue to compile, and adding a
mapping is a normal Java code review.

The second reason is safety, with an honest boundary. On the Java side FFM is strictly better than
JNI: reading a closed or out-of-bounds `MemorySegment` throws instead of silently corrupting memory,
and segment bounds are checked. But FFM does not sandbox native execution — a bad pointer handed to
RocksDB can still take down the JVM. That is exactly why the ownership model below is not optional
bookkeeping.

The third is performance. FFM downcall stubs are JIT-compiled directly into the caller, with none of
JNI's frame setup or thread-state transitions. On reads that is worth roughly 2× — see
[benchmarks.md](benchmarks.md) for the measurements and their caveats.

The cost is the floor: `java.lang.foreign` is only stable from JDK 22 (JEP 454), and this project
requires **JDK 25+** so that no preview flags are involved and the baseline is an LTS release.

See [ADR-0001](adr/0001-ffm-instead-of-jni.md) for the decision record behind this section.

## The C API is the whole contract

This library maps `rocksdb/include/rocksdb/c.h` and nothing else. It never links C++ symbols
directly.

That is a deliberate constraint, not a limitation waiting to be lifted. The C API is a stable ABI
with a maintained deprecation policy; C++ symbols are mangled, compiler-dependent, and change shape
between releases. Binding to C means one `librocksdb` build works across compilers and platforms,
and the FFM mappings do not need to model C++ object layout.

The price is that when the C API does not expose something, neither can this library. Persistent
cache and wide columns are the current examples: they exist in C++ only, and reaching them requires
a PR to `facebook/rocksdb` adding the shim to `c.h`/`c.cc` before any Java work is possible. The
full breakdown of "C API exists, wrapper missing" versus "no C API yet" is in
[c-api-gaps.md](c-api-gaps.md).

## Lifecycle and ownership

See [ADR-0003](adr/0003-ownership-model.md) for the decision record behind this section, and the
[Ownership](https://dfa1.github.io/articles/ffm-design-patterns.html#ownership) items of *FFM Design Patterns* for
the general rules it applies.

Every native pointer is owned by a Java object extending `NativeObject`, which implements
`AutoCloseable`. There is no finalizer, no cleaner, and no GC-driven release: you close it, or it
leaks.

The interesting part is what happens when close is called *twice*, or from two threads. RocksDB's
destroy functions are not idempotent, and a double free crashes the JVM — a failure mode with no
Java-level stack trace and no exception to catch. `NativeObject` holds the pointer in an
`AtomicReference` and atomically swaps it to `MemorySegment.NULL` on close, so `tryClose` runs
exactly once no matter how many times or from how many threads `close()` is called ([Item 4](https://dfa1.github.io/articles/ffm-design-patterns.html#item-4)). Using the
pointer afterwards throws `IllegalStateException` instead of dereferencing freed memory.

That guarantee is narrower than it might read: it covers concurrent or repeated calls to
`close()` itself, not `close()` racing a concurrent call to any *other* method. There is no lock
between `close()` and, say, `get()`/`put()` running on another thread — one thread's `ptr()`
succeeding does not stop a second thread's `close()` from freeing that same memory immediately
afterward, before the native call that read `ptr()` actually runs. Every method on every
`NativeObject` has this same narrow window; it is a property of the base class, not something
specific to any one wrapper. Closing it fully would mean a lock around every native call site in
the codebase (e.g. a read/write lock — every method takes a read lock, `close()` takes a write
lock), at a real cost to a library whose design otherwise leans on zero-copy, lock-free FFM
calls. Until that trade is made deliberately: do not call `close()` on one thread while another
thread might still be calling any method on the same object — synchronize externally if your
usage can't rule that out.

The second hazard is *ownership transfer*. Several C API calls hand a pointer's ownership to another
native object: `rocksdb_block_based_options_set_filter_policy` makes the table options responsible
for destroying the filter policy. Closing the Java wrapper afterwards would be a double free. The
library models this explicitly — the setter that takes ownership calls `transferOwnership()` on the
argument, which nulls its pointer, making its own `close()` a no-op ([Item 5](https://dfa1.github.io/articles/ffm-design-patterns.html#item-5)). This is why the following
is correct rather than a bug:

```java
try (var policy = FilterPolicy.newBloom(10);
     var tableConfig = BlockBasedTableOptions.newBlockBasedConfig().setFilterPolicy(policy);
     var options = Options.newOptions().setTableFormatConfig(tableConfig)) {
	// policy.close() is a no-op: the table config frees it. The options copied the table config,
	// so tableConfig.close() frees only its own copy
}
```

Callers get to write ordinary try-with-resources everywhere and never think about which C function
consumed which pointer. Determining *which* calls transfer ownership is not guesswork: it is read
off `db/c.cc` (does `rocksdb_block_based_options_destroy` delete the filter policy?), the C API
docs, or how `rocksdbjni` handles the same object.

The opposite case is an *immortal default*. When a convenience overload needs default options that
the native call only reads or copies (`rocksdb_create_column_family` copies its options into a
fresh `ColumnFamilyOptions`; `BeginTransaction` takes `TransactionOptions` by const reference), the
library keeps one process-wide instance instead of creating and destroying one per call — e.g.
`ColumnFamilyDescriptor.of(name)` carries `Options.DEFAULTS`, and `beginTransaction(WriteOptions)`
passes `TransactionOptions.DEFAULTS`. `makeImmortal()` marks such an instance so its
`close()` is a no-op: it lives for the whole JVM, and a stray `close()` cannot break every later
caller. The same rule as for transfer applies in reverse: it is only safe after reading `db/c.cc`
and confirming the call does not retain, mutate, or take ownership of the pointer.

Two objects are made immortal for a different reason: a native holder keeps a raw pointer that nothing
ever frees or that outlives every Java object able to release it. An attached `CompactionFilter` (kept by
`Options` as a raw pointer the database then copies) and `Env.memEnv()` (kept raw by `Options`, `BackupEngine`
and traces, and deleted by `rocksdb_env_destroy`) cannot be released at any safe point, so they live for the whole JVM
and each one created leaks. Create them once and reuse them.

The third hazard is a *second owned pointer on the same object*. `TransactionDB` and
`OptimisticTransactionDB` each hold a `rocksdb_t*` "base DB" handle (from
`rocksdb_transactiondb_get_base_db` / `rocksdb_optimistictransactiondb_get_base_db`) that most of
their data-plane methods use directly instead of their own primary handle. A private field read
directly from within the class bypasses `NativeObject`'s closed-check entirely — nothing stops a
method from touching a dangling pointer after `close()`, no matter what the field is named, since a
private field is visible to every method in its own class. Renaming it doesn't help: the fix has to
put the pointer somewhere the subclass genuinely cannot see it. `NativeDBWithBaseDB` is that
place — a `NativeObject` subclass holding the base DB pointer as a private field of *its own*, with
the only access being `dbPtr()`, which calls `ptr()` first and therefore throws
`IllegalStateException` once the object is closed, exactly like every other native call already
does — and `tryClose(ptr, baseDb)`, which hands it to the subclass as a parameter only for its close. A future class with the same "second owned pointer" shape should extend it rather than
re-inventing a guard.

The fourth hazard is a *borrowed pointer from a different object*. `Snapshot` needs its owning
DB's pointer to call `rocksdb_release_snapshot`, but doesn't own that pointer or control its
lifetime — closing the DB before the snapshot leaves `Snapshot` holding a dangling reference to
memory it never owned in the first place. This is not the same shape as the third hazard: there
the second pointer belongs to the *same* object, so `NativeDBWithBaseDB`'s guard (check
`ptr()` before returning it) is enough. Here the pointer's owner is a *different* object whose
lifetime `Snapshot` can't observe from the outside.

`NativeObjectParent` solves this the other direction: instead of the child defensively
checking whether its parent is still alive, the parent tracks every child it has handed a
borrowed pointer to and closes them itself — synchronously, while its own pointer is still
valid — before running its own real `tryClose`. A `Snapshot` registers with its owning DB at
construction and unregisters when closed on its own; if the DB closes first, the still-registered
snapshot is released as part of that same `close()` call, using the DB's pointer before it's
freed, not after. This removes the ordering hazard by construction rather than by runtime detection: `Snapshot`'s
own release code never has to ask "is my pointer still good?" because the design guarantees it
always is by the time that code runs.

That guarantee has its own narrow TOCTOU window ([issues/143](https://github.com/dfa1/rocksdb-ffm/issues/143)):
a child's native "create" call can succeed an instant before the parent closes, so its constructor's
`registerChild` call can arrive *after* the parent's one-shot sweep already ran and iterated whatever
was registered at that instant. Checking "is this object still open" and then adding are two separate
operations no matter how the check is implemented, so a plain check-then-add is racy regardless — but
`NativeObjectParent` closes the window without a lock at all: `registerChild` adds the child
first, unconditionally, then rechecks. `ConcurrentHashMap` guarantees that an add completing before
another thread's later traversal of the same set is visible to it, so if the parent's sweep genuinely
hasn't started yet, the eventual sweep is still guaranteed to see the child. If the recheck instead
finds the parent already closed, `registerChild` removes what it just added and, only if that removal
still finds it there (i.e. the sweep's weakly-consistent iterator missed it), abandons the child via
`transferOwnership()` instead — no release call against a pointer the parent may have already freed,
at the cost of a real (but crash-free) native resource leak in that narrow window. If the removal
instead finds the child already gone, the sweep won the race and closed it properly itself. Either
way, `NativeObject#close()`/`transferOwnership()` both just idempotently null the same pointer
reference, so a "sweep closes it" and "registerChild abandons it" racing for the same instance can
never double-free — whichever runs second is a no-op. No lock, no cost added to any native call site
at all — a stronger result than the "lock around every native call site" trade the second paragraph
of this section declines for the unrelated, broader close()-vs-any-method race.

The fifth case is a child that is handed out *and kept* by its owner: a `ColumnFamilyHandle`. Destroying one after
its database is closed is a use-after-free (its destructor locks the database's mutex), and the previous API pushed
that ordering onto the caller through an output list. Now every database type (`NativeDB`) owns its handles in a
name-to-handle registry, filled from the open call and by `createColumnFamily`, and registers each one as a child. The
sweep above releases them before the database's own pointer, and `close()` on a handle is a no-op, because a handle
looked up by name is shared by every user of that database and closing it early would break them all. It differs from
`makeImmortal()` (which is never freed) and from the other children (which the holder closes): it is freed exactly
once, by its owner. Only `dropColumnFamily` releases one earlier; a thread still using that handle at that moment is
in the same close-versus-call window as any other `NativeObject`. See
[ADR 0009](adr/0009-db-owned-column-family-handles.md).

### The ownership tree

The cases above compose into one rule: *an object that borrows a native pointer from another object is that object's
child, and children are released before their parent* ([Item 6](https://dfa1.github.io/articles/ffm-design-patterns.html#item-6)). The three diagrams below are the whole model: the states one
wrapper goes through, who releases whom, and what a setter does to the object handed to it.

**One wrapper.** Every `NativeObject` holds one pointer and is in one of four states:

```text
                    static factory
                          │
                          ▼
                     ┌──────────┐
         ┌───────────┤   Open   ├────────────┐
         │           └────┬─────┘            │
         │ close(), or    │ handed to a      │ makeImmortal()
         │ owner's close  │ setter that      │
         │                │ takes ownership  │
         ▼                ▼                  ▼
    ┌──────────┐   ┌─────────────┐     ┌──────────┐
    │  Closed  │   │ Transferred │     │ Immortal │
    └──────────┘   └─────────────┘     └──────────┘
    freed exactly  freed by the        never freed:
    once           native owner        lives for the JVM
```

| State         | `ptr()`                        | `close()`                         | Who frees the native object          |
|:--------------|:-------------------------------|:----------------------------------|:-------------------------------------|
| Open          | returns the pointer            | releases children, then itself    | —                                    |
| Closed        | throws `IllegalStateException` | no-op                             | this wrapper did, once               |
| Transferred   | throws `IllegalStateException` | no-op                             | the native object it was handed to   |
| Immortal      | returns the pointer, forever   | no-op                             | nobody: it lives for the whole JVM   |

**Who releases whom.** Each object sits under the owner whose native memory it borrows. Closing an owner releases
everything under it first, depth first, and only then frees its own pointer:

```text
Database (ReadWriteDB, ReadOnlyDB, SecondaryDB, TtlDB,
          TransactionDB, OptimisticTransactionDB)
├── ColumnFamilyHandle                      close() is a no-op
├── RocksIterator                           also a child of its ReadOptions
├── Snapshot
├── WalIterator, Checkpoint, Replayer
├── Transaction                             the two transaction databases only
│   ├── RocksIterator (txn.newIterator)     also a child of its ReadOptions
│   └── Snapshot (txn.getSnapshot)
└╌╌ pinned value inside a Mapper            not registered: lives for one call

ReadOptions
└── RocksIterator                           from db.newIterator or txn.newIterator

EnvOptions
└── SstFileWriter
```

Siblings are released in no particular order; only a child always goes before its parent. A child closed on its own
unregisters from its parent, so a long-lived database does not accumulate dead children. Once a database is closed,
every object in its graph throws `IllegalStateException` instead of dereferencing freed memory.

It is a graph, not a tree, because a `RocksIterator` has two owners: its database (or transaction), and the
`ReadOptions` it was created with, whose iterate bounds it keeps pointers into. Closing either closes the iterator.

Three calls release part of the graph while its owner stays open, because RocksDB frees or invalidates the native
objects behind it:

| Call                              | Releases                                  |
|:----------------------------------|:------------------------------------------|
| `dropColumnFamily(handle)`        | that `ColumnFamilyHandle`                 |
| `txn.commit()`, `txn.rollback()`  | the transaction's iterators and snapshot  |
| `txn.rollbackToSavePoint()`       | the transaction's iterators               |

Closing a `Snapshot` that is installed in a `ReadOptions` makes the next read through those options throw until
another snapshot (or `null`) is set.

**What a setter does to its argument.** Read off `db/c.cc`, one of four things happens, and it decides whether closing
the argument afterwards is a no-op, a real release, or required:

```text
transfers
  FilterPolicy ───────────────────▶ BlockBasedTableOptions
  SliceTransform ─────────────────▶ Options
  MergeOperator.custom ───────────▶ Options
  CompactionFilterFactory ────────▶ Options

shared
  Cache ──────────────────────────▶ BlockBasedTableOptions, Options
  RateLimiter ────────────────────▶ Options, EnvOptions
  SstFileManager, WriteBufferManager, Logger,
  SstPartitionerFactory, FileChecksumGenFactory ──▶ Options

copied
  BlockBasedTableOptions ─────────▶ Options
  CuckooTableOptions, FifoCompactionOptions,
  UniversalCompactionOptions ─────▶ Options
  Options ────────────────────────▶ Database, at open

raw pointer (immortal)
  CompactionFilter ───────────────▶ Options
  Env.memEnv() ───────────────────▶ Options, BackupEngineOptions
```

| Edge              | Native side                               | The argument's wrapper afterwards                            |
|:------------------|:------------------------------------------|:-------------------------------------------------------------|
| **transfers**     | takes the pointer and frees it            | Transferred: `close()` is a no-op                            |
| **shared**        | copies a `shared_ptr`                     | Open: close it whenever you like, the last holder frees      |
| **copied**        | copies the value                          | Open: close it whenever you like, even before the open       |
| **raw pointer**   | keeps a pointer nothing can free safely   | Immortal: never freed, so create it once and reuse it        |

For callers that means: close what you open, innermost first, and you are fine; if you forget, closing the parent is
safe. Two things the graph cannot make safe: a method running on another thread *while* its parent closes (the
close-versus-call window described above), and a close from *inside* a callback, next.

### Closing from inside a callback

A callback runs in the middle of a native call that is still using the database, so closing the database there frees
it under its own caller. Each of these was reproduced before `close()` refused it:

| Callback that closes the database                                           | Runs on               | What happened                                                     |
|:----------------------------------------------------------------------------|:----------------------|:------------------------------------------------------------------|
| `Mapper` of a pinned get                                                    | the reading thread    | SIGSEGV releasing the pinned value after its block cache          |
| `MergeOperator` during a `get`                                              | the reading thread    | SIGSEGV when the `Get` returned its super version                 |
| `Logger` during a `flush`                                                   | the flushing thread   | SIGSEGV in `DBImpl::Flush`                                        |
| `MergeOperator`, `CompactionFilter`, `CompactionFilterFactory`, `EventNotifier` | a background thread   | `rocksdb_close` waits forever for the job running the callback    |
| `Mapper` of an iterator entry or a `ReadBatch` value                        | the reading thread    | reads of freed memory that happened not to crash                  |

So a database's `close()` throws `IllegalStateException` when it is called from inside any callback this library is
running on the calling thread, and the database stays open. Close it once the callback has returned, or hand the
close to another thread. The check is a stack walk in `close()`, which is cold, and not a flag set around each callback:
the callbacks sit on the hottest paths there are (a pinned get, a merge per key), and a pinned value is deliberately
not registered as a child of its database for the same reason.

The guard covers the database only. Closing the iterator, the `ReadOptions` or the transaction a `Mapper` is reading
from, inside that `Mapper`, still leaves its view pointing at freed memory: do not.

For contributors: a new wrapper whose native object points into another wrapper's memory takes that owner in its
constructor and calls `childOf(parent)` last in it: the registration, and the unregistration when the child is closed on its own, are then automatic. A
borrowed object with no owner is a bug: it is exactly what made `Transaction.newIterator` and `Transaction.getSnapshot`
read freed memory once their transaction was gone ([#312](https://github.com/dfa1/rocksdb-ffm/issues/312)).

## Only valid operations

Each way of opening a database gets its own Java type, exposing only the operations that are
meaningful for it: `ReadOnlyDB`, `SecondaryDB`, `TtlDB`, `TransactionDB`,
`OptimisticTransactionDB`, `ReadWriteDB`.

`rocksdbjni` uses a single `RocksDB` type for every open mode. Calling `put()` on a read-only
instance compiles and runs; underneath, the C++ object is a `DBImplReadOnly` whose write methods all
return `Status::NotSupported`, which JNI converts into a thrown exception. The mistake is only
visible in production.

Here `ReadOnlyDB` has no `put`, `delete`, `merge`, or `write` method, so the same mistake is a
compile error. The cost is more types and some duplicated method signatures across them; the benefit
is that the type system, not a runtime status code, carries the constraint. The full capability
matrix is in [reference.md#db-types](reference.md#db-types).

## Errors are always loud

Every operation that can fail throws, unchecked. There is no `Status` object to inspect, no `-1`
return, no error code a caller can forget to check.

`RocksDBException` means exactly one thing: RocksDB itself reported an operational failure through
its `errptr` out-parameter — corruption, an IO error, an invalid argument at the DB level. It is never
thrown for a bug in this library's own FFM plumbing. A misused API surfaces as its own natural
exception type instead (`NullPointerException`, `IllegalStateException`, …), and anything that should
be structurally impossible for a correctly configured native call becomes an `AssertionError`. See
[ADR-0004](adr/0004-error-handling.md) for the full reasoning — this split exists so that
`catch (RocksDBException e)` is always meaningful, never a library bug wearing a "real error" costume.

`null` survives as a return value on the tiers where a miss is a normal outcome on the hot read path
and boxing it in an `Optional` would allocate on every read: `byte[] get(byte[])` returns `null` for
a missing key, and `get(key, Mapper<R>)` returns a `null` `R` for the same reason — there's no
destination buffer to be too small for, so "present, mapped to a result" and "absent" are the only
two outcomes. The buffer and segment tiers do better — they return a sealed `CopyResult`, so "the key
is absent" and "the value did not fit in your buffer" are different cases the compiler makes you
handle:

```java
switch (db.get(key, dst)) {
	case CopyResult.Copied() -> dst.flip();
	case CopyResult.NotEnoughCapacity(long required) -> retryWithCapacity(required);
	case CopyResult.NotFound() -> handleMiss();
}
```

That replaced an earlier `int` return carrying the value length, or `-1` for not-found. The old
encoding let a too-small destination silently truncate while still reporting the full length, and a
value larger than `Integer.MAX_VALUE` collided with the `-1` sentinel.

## Background thread callbacks

Most of this library calls into RocksDB. Three features let RocksDB call back into Java:
`EventNotifier` (via `Options.addEventListener`), the callback `Logger`, and
`MergeOperator.custom`. Those callbacks do not run on the thread that registered them — they run
on whichever RocksDB background thread is doing the flush, the compaction, or the logging.

Three consequences the API cannot hide, and one it can.

**Callbacks must be thread-safe.** Several background threads can be in your callback at once.
Nothing is serialized on your behalf.

**A callback must not close a database.** The close throws `IllegalStateException` instead; see
[Closing from inside a callback](#closing-from-inside-a-callback).

**A callback must not throw.** An exception escaping an upcall stub does not propagate to a
caller — the `Linker` javadoc is explicit that the JVM terminates abruptly. Every dispatch in this
library therefore wraps the call in `try`/`catch (Throwable)` and logs through `System.Logger`
rather than letting anything cross the native frame. That is also why an escaping `AssertionError`
is caught rather than allowed to abort the JVM, which matters under Surefire where assertions are
enabled by default.

**The `*Info` arguments are borrowed.** `FlushJobInfo`, `CompactionJobInfo` and the rest are
zero-copy views over memory RocksDB owns for the duration of the call. Retaining one past the
method that received it reads freed memory. Copy out the fields you need.

**Process exit is handled for you.** This is the one the library can absorb, and it is worth
knowing about because the failure mode is spectacular. The first time RocksDB invokes one of these
callbacks on a background thread, HotSpot attaches that thread to the JVM so it can run Java code;
it stays attached for the life of the thread, which for a pooled worker means the life of the
process. RocksDB's default `Env` separately registers a static destructor that `pthread_join`s
those same threads when libc `exit()` runs. Put the two together and `System.exit()` deadlocks,
every time: the exiting VM thread waits inside `exit()` for a thread that is itself blocked
detaching from a VM that has already declared itself exited.

`BackgroundUpcallThreads` breaks the cycle with a shutdown hook — installed only when a callback
is actually registered — that shrinks the default `Env`'s thread pools to zero and waits for the
attached threads to terminate while the VM is still fully alive, so their detach completes
normally and the static destructor finds nothing left to join. The cost is that background flushes
and compactions stop for any database still open at shutdown; queued work was not going to survive
the exit regardless.

Note that the attach behavior is a HotSpot implementation detail, not a specified one — neither
`java.lang.foreign.Linker` nor the dev.java upcall tutorial mentions threads at all. If a future
JDK stops attaching, the hook becomes a no-op rather than a bug, and `EventNotifierExitTest`
(which forks a JVM and asserts it exits) is what would catch the change either way.

## Domain types instead of raw scalars

Raw numbers carry no unit and cannot be validated where they are created.

| Concept              | `rocksdbjni`             | `rocksdbffm`          |
|:---------------------|:-------------------------|:----------------------|
| Cache / buffer sizes | `long` (bytes, silently) | `MemorySize.ofMB(64)` |
| Snapshot position    | `long`                   | `SequenceNumber`      |
| Backup identity      | `int` (native `uint32`)  | `BackupId`            |
| Fractions/thresholds | `double` (0.0–1.0, hoped)| `Ratio.of(0.5)`       |
| Filesystem locations | `String`                 | `java.nio.file.Path`  |
| Durations            | `long` (seconds)         | `java.time.Duration`  |

All are immutable, `Comparable`, and reject invalid values at construction — an illegal value cannot
be built, so it cannot be passed anywhere. `MemorySize.ofMB(64)` also removes the class of bug where
a caller passes megabytes to an API expecting bytes.

`Path` additionally rules out passing a non-path string, keeps absolute/relative handling in the NIO
layer, and composes with `@TempDir` in tests.

`SequenceNumber` has one wrinkle worth knowing: RocksDB sequence numbers are `uint64`, so comparison
uses `Long.compareUnsigned`, but the factory rejects negative `long` values. Values above
`Long.MAX_VALUE` are therefore not constructible from Java — in practice unreachable, since it would
take on the order of 10^19 writes.

## Three access tiers

Every read and write comes in `byte[]`, `ByteBuffer`, and `MemorySegment` flavors. This is not
API bloat for its own sake — the three answer different questions about who owns the bytes:

- `byte[]` — the convenience tier. Allocates and copies in both directions. Documented as the slow
  one, and still the right default for application code that already has arrays.
- `ByteBuffer` — for code already built on NIO. Direct buffers are wrapped with
  `MemorySegment.ofBuffer(...)`, so no copy happens on the way in; the value is copied once into the
  caller's buffer.
- `MemorySegment` — the native-first tier. The caller supplies the destination segment, so a read
  allocates nothing on the Java heap; the library still makes a few small native allocations per
  call (the error holder and out-parameters) in a short-lived confined arena.

On reads, the `byte[]` and buffer tiers each copy the value exactly once — what separates them is
the path. `get(byte[])` goes through `rocksdb_get_pinned_v2` (three downcalls: get, fetch the
pinned value, release the handle), then allocates a fresh array and copies into it. The
`ByteBuffer` and `MemorySegment` tiers make a single `rocksdb_get_into_buffer` downcall that copies
straight into the caller's buffer. So the buffer tiers save a Java allocation (with its zeroing and
GC pressure) and two downcalls, not a copy, which is why they only pull ahead of `byte[]` once
values are large enough for the allocation to matter — see [benchmarks.md](benchmarks.md) for
where that crossover sits.

`get(key, Mapper)` is the zero-copy tier: it uses the same `rocksdb_get_pinned_v2` path as
`byte[]`, but hands the callback a view directly into RocksDB's pinned memory (block cache or
memtable) instead of copying out. Iterators' `key(Mapper)` and `value(Mapper)` work the same
way. The trade-off is a lifetime rule enforced at runtime rather than compile time — the view is
bound to an arena that closes the moment the callback returns, so using it afterward throws instead
of silently reading whatever the next positioning call left behind.

## Static factories, no public constructors

Nothing in the library has a public constructor; objects come from named statics
(`Options.newOptions()`, `RocksDB.openReadOnly(path)`, `Checkpoint.newCheckpoint(db)`).

Two reasons. A constructor must call `super(...)` before anything else, which is impossible when the
pointer has to be obtained from a native call that can fail and needs error handling — a static
factory can do the work, check the error holder, and only then construct. And a named factory says
which *kind* of thing you are getting: `RocksDB.openReadWrite` versus `openReadOnly` versus `openTtl`
would otherwise all be constructor overloads distinguished only by argument types.

## Native library loading

The model is: **one build, all platforms, runtime dispatch.**

```
build (Zig cross-compiles every target)
  └── native/osx-aarch64/     → librocksdb.dylib → JAR resource /native/osx-aarch64/librocksdb.dylib
  └── native/linux-x86_64/    → librocksdb.so    → JAR resource /native/linux-x86_64/librocksdb.so
  └── native/windows-x86_64/  → librocksdb.dll   → JAR resource /native/windows-x86_64/librocksdb.dll

runtime (NativeLibrary.java)
  └── detect OS + arch → classifier → extract resource → load
```

`NativeLibrary` detects the platform on startup:

```java
String osName   = os.contains("mac") ? "osx" : os.contains("win") ? "windows" : "linux";
String archName = arch.equals("aarch64") || arch.equals("arm64") ? "aarch64" : "x86_64";
// → e.g. "linux-x86_64", "windows-x86_64"
```

It then loads `/native/<classifier>/librocksdb.<ext>` from the classpath, extracts it to a temp
file, and calls `SymbolLookup.libraryLookup()`. If no bundled library matches the platform, it
throws `UnsatisfiedLinkError` with a message naming the classifier it looked for.

There is **no** fallback to a Homebrew or system-installed `librocksdb`, by design: a system library
is a different build at a different version, and silently binding to it turns a missing-dependency
error into an undefined-behavior bug. There is also deliberately no path override
(no `-Drocksdb.lib.path`): loading a caller-supplied native library is arbitrary native code
execution in the JVM process, so the loader trusts only the signed artifact on the classpath. To
run a self-built `librocksdb`, package it into the native resource jar — see
[Build the native library from source](how-to.md#build-the-native-library-from-source).

All native modules are ordinary unconditional dependencies — applications declare all five, the loader
ignores the ones that don't match the running platform, and declaring all five is a normal thing to do
for a cross-platform application. Producing them is not unconditional, though: since `zig cc` lets any
host cross-compile any classifier, a plain local build only cross-compiles the host's own by default
(an OS-family-activated Maven profile skips the exec step for the other four); `-Pall-natives` forces
every classifier regardless of host, which is what CI and releases use.

## Building with Zig

See [ADR-0002](adr/0002-why-zig.md) for the decision record behind this section, including the
alternatives considered.

The native library is compiled with `zig cc` / `zig c++` acting as drop-in C/C++ compilers. Zig
bundles clang, libc++, and the macOS/Linux/MinGW-w64 sysroots for every target, so a single macOS or
Linux machine can cross-compile all five classifiers hermetically, with no separate sysroot or
system toolchain.

macOS and Linux go through RocksDB's POSIX `Makefile` (`PORTABLE=1 make shared_lib`), driven by
`scripts/build-rocksdb.sh`:

| Classifier      | Zig target triple   | Library            |
|:----------------|:--------------------|:-------------------|
| `osx-aarch64`   | `aarch64-macos`     | `librocksdb.dylib` |
| `linux-x86_64`  | `x86_64-linux-gnu`  | `librocksdb.so`    |
| `linux-aarch64` | `aarch64-linux-gnu` | `librocksdb.so`    |

RocksDB's Makefile has no Windows target, so Windows goes through RocksDB's **CMake** build instead
(`CMAKE_SYSTEM_NAME=Windows`), driven by `scripts/build-rocksdb-windows.sh`. There, `zig cc` /
`zig c++` are wrapped in thin scripts to act as a MinGW-w64-compatible cross compiler, because CMake
requires `CC`/`CXX`/`AR`/`RANLIB` to each be a single executable — unlike `make`, which accepts
`CC="zig cc -target ..."` directly:

| Classifier        | Zig target triple     | Library          |
|:------------------|:----------------------|:-----------------|
| `windows-x86_64`  | `x86_64-windows-gnu`  | `librocksdb.dll` |
| `windows-aarch64` | `aarch64-windows-gnu` | `librocksdb.dll` |

The reverse does not work: `build-rocksdb.sh` cannot build *any* classifier — not even a
macOS/Linux one — from a native Windows host, because RocksDB's `build_detect_platform` relies on
POSIX shell and `uname` semantics, and `make` is absent from `windows-latest` runners altogether. It
detects a Windows host and exits cleanly with no output rather than failing the build. CI therefore
splits the work: the macOS/Linux legs build and validate the three POSIX classifiers, and the
Windows leg builds and tests the two Windows ones.

Each `native/<classifier>` Maven module runs the appropriate script at `generate-resources` and
packages the result as a classpath resource. Because `exec-maven-plugin` cannot launch a `.sh`
directly on native Windows (`CreateProcess error=193`), every native module invokes the script
through `bash` explicitly, which works uniformly on macOS, Linux, and Windows (via Git Bash on
`windows-latest`).

## What is not wrapped yet

Two different kinds of gap, and the distinction decides who can fix them:

- **Type A** — the C API exposes it, this library has no Java wrapper yet. Actionable here and now
  (WriteBatchWithIndex, custom comparators, WAL filter, …).
- **Type B** — the C API does not expose it at all. Needs an upstream PR to `facebook/rocksdb`
  (`c.h` + `c.cc` + `c_test.c`) before any Java work is possible (persistent cache, wide columns,
  SST file reader, …).

The catalogue of both, with the specific C functions each would need, is in
[c-api-gaps.md](c-api-gaps.md). Current parity status against `rocksdbjni` is in
[reference.md#feature-status](reference.md#feature-status).
