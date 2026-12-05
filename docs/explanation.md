# Explanation

This page explains why the library is built the way it is: the limits it accepts, the trade-offs behind the API, and
how the native library is loaded.

You do not need any of this to use the library. To learn it, read the [tutorial](tutorial.md) and the
[how-to guides](how-to.md). To see what exists, read [reference.md](reference.md).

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

The official Java binding, `rocksdbjni`, uses JNI. Every function it exposes needs hand-written C++ glue code. That
code must be compiled for each platform and kept in step with RocksDB itself. This is slow work, so new RocksDB
features reach Java late. Today the newest `rocksdbjni` release is 11.8.1, while this library already uses 11.14.0.

With `java.lang.foreign` (FFM), a new function is just a `MethodHandle` and a `FunctionDescriptor` in a Java file.
There is no second language in the build and no glue code to compile. Adding a function is a normal Java code review.

The second reason is safety, within limits. On the Java side, FFM is safer than JNI: reading a closed
`MemorySegment`, or reading past its end, throws an exception instead of corrupting memory. But FFM cannot protect
the JVM from native code. If RocksDB gets a bad pointer, the JVM can still crash. This is why the ownership rules
below matter so much.

The third reason is speed. The JIT compiles FFM calls straight into the calling code, without the extra work JNI does
on every call. Reads are about 2× faster. See [benchmarks.md](benchmarks.md) for the numbers and their limits.

The cost is the Java version. FFM is stable only from JDK 22 (JEP 454). This project needs **JDK 25 or newer**, so it
uses no preview features and starts from a long-term support release.

See [ADR-0001](adr/0001-ffm-instead-of-jni.md) for the full decision record.

## The C API is the whole contract

This library uses `rocksdb/include/rocksdb/c.h` and nothing else. It never calls C++ functions directly.

This is a choice, not a missing feature. The C API is stable and has a clear deprecation policy. C++ function names
depend on the compiler and change between releases. Using only C means one `librocksdb` build works with every
compiler and platform, and the Java code never needs to know how C++ objects are laid out in memory.

The price: if the C API does not offer something, this library cannot offer it either. Persistent cache and wide
columns are examples today. They exist only in C++. Before any Java work can start, someone must send a pull request
to `facebook/rocksdb` that adds them to `c.h`/`c.cc`. [c-api-gaps.md](c-api-gaps.md) lists what the C API has but this
library does not wrap yet, and what the C API does not have at all.

## Lifecycle and ownership

See [ADR-0003](adr/0003-ownership-model.md) for the decision record behind this section, and the
[Ownership](https://dfa1.github.io/articles/ffm-design-patterns.html#ownership) items of *FFM Design Patterns* for
the general rules it applies.

Every native pointer belongs to a Java object that extends `NativeObject`, which implements `AutoCloseable`. There is
no finalizer, no cleaner, and nothing the garbage collector does for you. If you do not close an object, its native
memory leaks.

**Closing twice.** RocksDB's destroy functions must run only once. A second call frees the same memory twice and
crashes the JVM, with no Java stack trace and no exception to catch. `NativeObject` keeps the pointer in an
`AtomicReference`. On close it swaps the pointer to `MemorySegment.NULL` in one atomic step, so the real release
(`tryClose`) runs exactly once, however many times and from however many threads `close()` is called
([Item 4](https://dfa1.github.io/articles/ffm-design-patterns.html#item-4)). Using the object after that throws
`IllegalStateException` instead of reading freed memory.

This protects `close()` against other calls to `close()`. Closing against *other methods running at the same time* needs
more: one thread can be in the middle of `get()` or `put()` while another closes the object, and the memory would be
freed under the first. A lock around every native call would fix it, and would slow down a library built around fast,
lock-free calls. So the library does what the Linux kernel does for the same problem (sleepable RCU, see
[ADR 0010](adr/0010-reclamation-domains.md)):

- A call *enters* a **domain** before it reads any pointer, and *exits* when the native call has returned. A
  database's domain is a pair of striped counters (one per thread group, so threads do not contend); a transaction,
  iterator, checkpoint or WAL iterator has a smaller one of its own.
- `close()` swaps the pointer to `NULL` first, so a call that starts afterwards throws `IllegalStateException`, then
  waits for the calls that had already entered, and only then destroys the native object. The wait is a *grace period*:
  it ends when those calls return, and calls that start during it do not delay it, so it finishes even under steady load.
- The guard is part of the downcall `MethodHandle` (`NativeLibrary.guardedDowncall`): the call site passes the Java
  objects, not their pointers, so there is nothing to forget. The pointers are read inside the section.

So closing a database, a transaction or an iterator while another thread uses it waits for that thread instead of
crashing. Closing an iterator waits only for the iterator's own calls, never for an unrelated long call on the database.

What is still yours to get right: an object that belongs to no database (`Options`, `ReadOptions`, `WriteOptions`, ...)
must not be closed while another thread passes it to a call; and `close()` waits, so it must not be called from inside a
callback this library is running on the same thread (an event listener, a merge operator, a `Mapper`): it would wait for
itself, and it throws `IllegalStateException` instead.

**Ownership transfer.** Some C functions take over a pointer. For example, after
`rocksdb_block_based_options_set_filter_policy`, the table options will destroy the filter policy. If the Java filter
policy also destroyed it, that would be a double free. So the setter calls `transferOwnership()` on its argument. This
clears the argument's pointer, and its `close()` does nothing from then on
([Item 5](https://dfa1.github.io/articles/ffm-design-patterns.html#item-5)). That is why this code is correct:

```java
try (var policy = FilterPolicy.newBloom(10);
     var tableConfig = BlockBasedTableOptions.newBlockBasedConfig().setFilterPolicy(policy);
     var options = Options.newOptions().setTableFormatConfig(tableConfig)) {
    // policy.close() is a no-op: the table config frees it. The options copied the table config,
    // so tableConfig.close() frees only its own copy
}
```

You can use plain try-with-resources everywhere, without tracking which C function took which pointer. Which calls
take ownership is not a guess. It comes from reading `db/c.cc` (for example: does `rocksdb_block_based_options_destroy`
delete the filter policy?), the C API docs, or how `rocksdbjni` handles the same object.

**Immortal defaults.** This is the opposite case. Some convenience methods need default options that the native call
only reads or copies. For example, `rocksdb_create_column_family` copies its options, and `BeginTransaction` only reads
its `TransactionOptions`. For these, the library keeps one shared instance for the whole process instead of creating
and closing one on every call. `ColumnFamilyDescriptor.of(name)` uses `Options.DEFAULTS`, and
`beginTransaction(WriteOptions)` uses `TransactionOptions.DEFAULTS`. `makeImmortal()` turns `close()` into a no-op on
such an instance, so it lives as long as the JVM and a stray `close()` cannot break later callers. Like transfer, this
is safe only after reading `db/c.cc` and checking that the call does not keep, change, or take over the pointer.

Two objects are immortal for a different reason: RocksDB keeps a raw pointer to them that nothing can ever safely free.
An attached `CompactionFilter` is kept as a raw pointer by `Options`, and the database copies it. `Env.memEnv()` is kept
as a raw pointer by `Options`, `BackupEngine` and traces, and is deleted by `rocksdb_env_destroy`. There is no safe
moment to release either, so they live as long as the JVM, and each one you create leaks. Create them once and reuse
them.

**A second pointer on the same object.** `TransactionDB` and `OptimisticTransactionDB` each hold a second `rocksdb_t*`
"base DB" pointer (from `rocksdb_transactiondb_get_base_db` / `rocksdb_optimistictransactiondb_get_base_db`). Most of
their read and write methods use it instead of their main pointer. If the class read that pointer from a private
field, nothing would check whether the object is closed, and a method could use a freed pointer after `close()`.
Renaming the field does not help: every method in a class can see its private fields. The pointer has to live where
the class cannot see it. `NativeDBWithBaseDB` is that place. It is a `NativeObject` subclass that keeps the base DB
pointer in its own private field. The only ways to reach it are `dbPtr()`, which calls `ptr()` first and so throws
`IllegalStateException` once the object is closed, and `tryClose(ptr, baseDb)`, which passes it to the subclass only
for closing. Any new class with a second owned pointer should extend it instead of writing its own check.

**A pointer borrowed from another object.** `Snapshot` needs its database's pointer to call `rocksdb_release_snapshot`.
But it does not own that pointer and does not control how long it lives. If the database closes first, the snapshot
holds a pointer to freed memory. This is different from the case above: there, the second pointer belongs to the same
object, so checking `ptr()` is enough. Here the pointer belongs to a different object, and `Snapshot` cannot see from
outside whether that object is still alive.

`NativeObjectParent` solves this from the other side. The child does not check whether its parent is alive. Instead,
the parent remembers every child it lent a pointer to, and closes them itself, while its own pointer is still valid,
before releasing its own native object. A `Snapshot` registers with its database when it is created, and unregisters
when it is closed on its own. If the database closes first, it releases the still-registered snapshot in the same
`close()` call, before freeing its own pointer. So the snapshot's release code never needs to ask "is my pointer still
good?": by design, it always is.

There is one small race here ([issues/143](https://github.com/dfa1/rocksdb-ffm/issues/143)). A child's native
"create" call can succeed just before the parent closes. The child then registers itself just *after* the parent has
already closed all the children it knew about. Checking "is the parent open?" and then adding the child are two
separate steps, so a simple check-then-add has a race whatever the check is. `NativeObjectParent` closes this race
without any lock. `registerChild` first adds the child, always, and then checks again. `ConcurrentHashMap` guarantees
that if the add finishes before the parent starts going through its children, the parent will see the child. If the
second check finds the parent already closed, `registerChild` removes the child again. If the child was still there
(the parent missed it), `registerChild` gives the pointer up with `transferOwnership()` instead of releasing it. This
avoids calling a release function with a pointer the parent may already have freed. The cost is a real native leak in
this rare case, but no crash. If the child was already gone, the parent got there first and closed it properly. In
both cases, `close()` and `transferOwnership()` just clear the same pointer, and only once, so a parent closing a
child and the child giving itself up can never free it twice: whichever comes second does nothing. This needs no lock
and adds no cost to any native call. That is better than the lock around every call that the "close while another
thread uses it" paragraph above turns down.

**Handles the database keeps.** A `ColumnFamilyHandle` is a child that its owner hands out *and keeps*. Destroying
one after its database is closed reads freed memory (its destructor locks the database's mutex). The old API made the
caller get this order right through an output list. Now every database type (`NativeDB`) owns its handles in a map
from name to handle. The map is filled by the open call and by `createColumnFamily`, and each handle is registered as
a child. The parent releases them before its own pointer, as described above. `close()` on a handle does nothing: a
handle you look up by name is shared by everyone who uses that database, and closing it early would break them all.
This is different from `makeImmortal()` (never freed) and from other children (closed by whoever holds them): a handle
is freed exactly once, by its owner. Only `dropColumnFamily` releases one earlier, and it waits for the calls that already
use the handle (on the database and on its transactions and iterators) before destroying it, the same way a close waits.
See [ADR 0009](adr/0009-db-owned-column-family-handles.md) and [ADR 0010](adr/0010-reclamation-domains.md).

### The ownership tree

All the cases above follow one rule: *an object that borrows a native pointer from another object is that object's
child, and children are released before their parent* ([Item 6](https://dfa1.github.io/articles/ffm-design-patterns.html#item-6)).
The three diagrams below show the whole model: the states of one wrapper, who releases whom, and what a setter does to
the object you pass it.

**One wrapper.** Every `NativeObject` holds one pointer and is always in one of four states:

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
everything under it first, deepest first, and only then frees its own pointer:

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

Children of the same parent are released in no fixed order. The only promise is that a child goes before its parent.
A child closed on its own unregisters from its parent, so a long-running database does not collect dead children.
Once a database is closed, every object under it throws `IllegalStateException` instead of reading freed memory.

A `RocksIterator` has two owners: its database (or transaction), and the `ReadOptions` it was created with, because
it keeps pointers into the iterate bounds stored there. Closing either one closes the iterator.

Three calls release part of the tree while the owner stays open, because RocksDB frees or invalidates the native
objects behind it:

| Call                              | Releases                                  |
|:----------------------------------|:------------------------------------------|
| `dropColumnFamily(handle)`        | that `ColumnFamilyHandle`                 |
| `txn.commit()`, `txn.rollback()`  | the transaction's iterators and snapshot  |
| `txn.rollbackToSavePoint()`       | the transaction's iterators               |

If you close a `Snapshot` that is set in a `ReadOptions`, the next read with those options throws, until you set
another snapshot (or `null`).

**What a setter does to its argument.** From `db/c.cc`, one of four things happens. It decides whether closing the
argument afterwards does nothing, really releases it, or is needed:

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

What this means for you: close what you open, innermost first, and you are fine. If you forget, closing the parent is
safe. Two things the tree cannot make safe: a method running on another thread *while* its parent closes (the
close-versus-call problem above), and closing from *inside* a callback (next section).

### Closing from inside a callback

A callback runs in the middle of a native call that is still using the database. Closing the database there frees it
while that call is still running. Each case below was reproduced before `close()` started refusing it:

| Callback that closes the database                                           | Runs on               | What happened                                                     |
|:----------------------------------------------------------------------------|:----------------------|:------------------------------------------------------------------|
| `Mapper` of a pinned get                                                    | the reading thread    | SIGSEGV releasing the pinned value after its block cache          |
| `MergeOperator` during a `get`                                              | the reading thread    | SIGSEGV when the `Get` returned its super version                 |
| `Logger` during a `flush`                                                   | the flushing thread   | SIGSEGV in `DBImpl::Flush`                                        |
| `MergeOperator`, `CompactionFilter`, `CompactionFilterFactory`, `EventNotifier` | a background thread   | `rocksdb_close` waits forever for the job running the callback    |
| `Mapper` of an iterator entry or a `ReadBatch` value                        | the reading thread    | reads of freed memory that happened not to crash                  |

So a database's `close()` throws `IllegalStateException` if it is called from inside any callback this library is
running on the current thread, and the database stays open. Close it after the callback returns, or let another thread
close it. The check walks the stack inside `close()`, which is rarely called. It is not a flag set around each
callback, because callbacks run on the hottest paths (a pinned get, a merge for every key). For the same reason, a
pinned value is not registered as a child of its database.

The check covers only the database. Inside a `Mapper`, do not close the iterator, the `ReadOptions` or the transaction
it reads from: its view would then point at freed memory.

For contributors: if a new wrapper's native object points into another wrapper's memory, take that owner in the
constructor and call `childOf(parent)` as the last line. Registering, and unregistering when the child is closed on its
own, then happen automatically. A borrowed object with no owner is a bug: that is exactly what made
`Transaction.newIterator` and `Transaction.getSnapshot` read freed memory after their transaction was gone
([#312](https://github.com/dfa1/rocksdb-ffm/issues/312)).

## Only valid operations

Each way of opening a database has its own Java type, with only the operations that make sense for it: `ReadOnlyDB`,
`SecondaryDB`, `TtlDB`, `TransactionDB`, `OptimisticTransactionDB`, `ReadWriteDB`.

`rocksdbjni` uses one `RocksDB` type for every open mode. Calling `put()` on a read-only database compiles and runs.
Underneath, the C++ object is a `DBImplReadOnly` whose write methods all return `Status::NotSupported`, and JNI turns
that into an exception. You find the mistake only at run time, maybe in production.

Here `ReadOnlyDB` has no `put`, `delete`, `merge` or `write` method, so the same mistake does not compile. The cost is
more types, and some method signatures repeated across them. The benefit is that the compiler, not a runtime error,
enforces the rule. The full table of what each type can do is in [reference.md#db-types](reference.md#db-types).

## Errors are always loud

Every operation that can fail throws an unchecked exception. There is no `Status` object to inspect, no `-1` return,
and no error code you can forget to check.

`RocksDBException` means one thing only: RocksDB itself reported a failure through its `errptr` out-parameter, such as
corruption, an I/O error, or an invalid argument. It is never thrown for a bug in this library's own FFM code. Misusing
the API throws the usual exception for that mistake (`NullPointerException`, `IllegalStateException`, …). Something
that should never happen with a correctly set up native call throws `AssertionError`. See
[ADR-0004](adr/0004-error-handling.md) for the reasons. The point is that `catch (RocksDBException e)` always means a
real RocksDB error, never a library bug in disguise.

Some methods still return `null`, where a missing key is a normal result on the hot read path and wrapping it in an
`Optional` would allocate on every read. `byte[] get(byte[])` returns `null` for a missing key. `get(key, Mapper<R>)`
returns a `null` `R` for the same reason: there is no destination buffer that could be too small, so the only two
results are "found, mapped to a value" and "not found". The buffer and segment methods do better. They return a sealed
`CopyResult`, so "the key is missing" and "the value did not fit in your buffer" are separate cases the compiler makes
you handle:

```java
switch (db.get(key, dst)) {
    case CopyResult.Copied() -> dst.flip();
    case CopyResult.NotEnoughCapacity(long required) -> retryWithCapacity(required);
    case CopyResult.NotFound() -> handleMiss();
}
```

This replaced an older `int` return: the value length, or `-1` for not found. With that version, a buffer that was too
small cut the value short without warning while still reporting its full length, and a value longer than
`Integer.MAX_VALUE` could not be told apart from `-1`.

## Background thread callbacks

Most of the time this library calls into RocksDB. Three features let RocksDB call back into Java: `EventNotifier` (via
`Options.addEventListener`), the callback `Logger`, and `MergeOperator.custom`. These callbacks do not run on the
thread that registered them. They run on whatever RocksDB background thread is doing the flush, the compaction, or the
logging.

That has three effects the API cannot hide, and one it can.

**Callbacks must be thread-safe.** Several background threads can be inside your callback at the same time. Nothing
makes them take turns.

**A callback must not close a database.** The close throws `IllegalStateException` instead. See
[Closing from inside a callback](#closing-from-inside-a-callback).

**A callback must not throw.** An exception that leaves an upcall does not reach any caller: the `Linker` javadoc says
the JVM stops at once. So every callback in this library is wrapped in `try`/`catch (Throwable)` and logged through
`System.Logger`, and nothing reaches the native code. This also catches an `AssertionError`, which matters under
Surefire, where assertions are on by default.

**The `*Info` arguments are borrowed.** `FlushJobInfo`, `CompactionJobInfo` and the others are views over memory that
RocksDB owns only for the length of the call. Keeping one after your method returns reads freed memory. Copy out the
fields you need.

**Process exit is handled for you.** This is the one the library can absorb. It is still worth knowing, because the
failure is dramatic. The first time RocksDB runs one of these callbacks on a background thread, HotSpot attaches that
thread to the JVM so it can run Java code. The thread stays attached until it ends, and for a pooled worker that means
until the process ends. Separately, RocksDB's default `Env` registers a static destructor that waits (`pthread_join`)
for those same threads when libc `exit()` runs. Together, these make `System.exit()` hang, every time: the exiting JVM
thread waits inside `exit()` for a thread that is itself waiting to detach from a JVM that has already said it is gone.

`BackgroundUpcallThreads` breaks this cycle with a shutdown hook. The hook is added only when a callback is actually
registered. It shrinks the default `Env`'s thread pools to zero and waits for the attached threads to end while the
JVM is still fully running. Their detach then finishes normally, and the static destructor finds no threads left to
wait for. The cost: background flushes and compactions stop for any database still open at shutdown. Queued work
would not have survived the exit anyway.

The attach behavior is a HotSpot detail, not part of any specification: neither `java.lang.foreign.Linker` nor the
dev.java upcall tutorial says anything about threads. If a future JDK stops attaching threads, the hook just does
nothing. `EventNotifierExitTest`, which starts a separate JVM and checks that it exits, would catch the change either
way.

## Domain types instead of raw scalars

A raw number has no unit, and nothing checks it when it is created.

| Concept              | `rocksdbjni`             | `rocksdbffm`          |
|:---------------------|:-------------------------|:----------------------|
| Cache / buffer sizes | `long` (bytes, silently) | `MemorySize.ofMB(64)` |
| Snapshot position    | `long`                   | `SequenceNumber`      |
| Backup identity      | `int` (native `uint32`)  | `BackupId`            |
| Fractions/thresholds | `double` (0.0–1.0, hoped)| `Ratio.of(0.5)`       |
| Filesystem locations | `String`                 | `java.nio.file.Path`  |
| Durations            | `long` (seconds)         | `java.time.Duration`  |

All of these are immutable and `Comparable`, and they reject bad values when they are created. A bad value cannot be
built, so it cannot be passed anywhere. `MemorySize.ofMB(64)` also removes a whole kind of bug: passing megabytes to a
method that expects bytes.

`Path` also stops you from passing a string that is not a path, leaves absolute and relative paths to NIO, and works
well with `@TempDir` in tests.

`SequenceNumber` has one detail to know. RocksDB sequence numbers are unsigned 64-bit (`uint64`), so comparison uses
`Long.compareUnsigned`, but the factory rejects negative `long` values. So values above `Long.MAX_VALUE` cannot be
created from Java. In practice you will never reach them: it would take about 10^19 writes.

## Three access tiers

Every read and write comes in three versions: `byte[]`, `ByteBuffer`, and `MemorySegment`. This is not extra API for
its own sake. Each one answers a different question about who owns the bytes:

- `byte[]`: the easy version. It allocates and copies in both directions. It is documented as the slowest, and it is
  still the right default for code that already works with arrays.
- `ByteBuffer`: for code already built on NIO. A direct buffer is wrapped with `MemorySegment.ofBuffer(...)`, so
  nothing is copied on the way in. The value is copied once into your buffer.
- `MemorySegment`: the native-first version. You give the destination segment, so a read allocates nothing on the
  Java heap. The library still makes a few small native allocations per call (the error holder and out-parameters) in a
  short-lived confined arena.

On reads, the `byte[]` and buffer versions each copy the value exactly once. What differs is how they get there.
`get(byte[])` uses `rocksdb_get_pinned_v2`, which takes three native calls (get, fetch the pinned value, release the
handle), then allocates a new array and copies into it. The `ByteBuffer` and `MemorySegment` versions make a single
`rocksdb_get_into_buffer` call that copies straight into your buffer. So the buffer versions save one Java allocation
(with its zeroing and garbage collection cost) and two native calls, not a copy. That is why they only beat `byte[]`
once values are large enough for the allocation to matter. See [benchmarks.md](benchmarks.md) for where that point is.

`get(key, Mapper)` is the zero-copy version. It uses the same `rocksdb_get_pinned_v2` path as `byte[]`, but instead of
copying, it gives your callback a view straight into RocksDB's pinned memory (block cache or memtable). Iterators'
`key(Mapper)` and `value(Mapper)` work the same way. The trade-off is a lifetime rule that is checked at run time, not
at compile time: the view belongs to an arena that closes as soon as the callback returns. Using the view after that
throws, instead of quietly reading whatever the next iterator move left there.

## Static factories, no public constructors

Nothing in the library has a public constructor. You get objects from named static methods (`Options.newOptions()`,
`RocksDB.openReadOnly(path)`, `Checkpoint.newCheckpoint(db)`).

There are two reasons. First, a constructor must call `super(...)` before anything else. That is impossible when the
pointer comes from a native call that can fail and needs error handling. A static factory can make the call, check the
error, and only then build the object. Second, a named factory says what *kind* of thing you get.
`RocksDB.openReadWrite`, `openReadOnly` and `openTtl` would otherwise all be constructors that differ only in their
argument types.

## Native library loading

The idea is: **one build, all platforms, choose at run time.**

```
build (Zig cross-compiles every target)
  └── native/osx-aarch64/     → librocksdb.dylib → JAR resource /native/osx-aarch64/librocksdb.dylib
  └── native/linux-x86_64/    → librocksdb.so    → JAR resource /native/linux-x86_64/librocksdb.so
  └── native/windows-x86_64/  → librocksdb.dll   → JAR resource /native/windows-x86_64/librocksdb.dll

runtime (NativeLibrary.java)
  └── detect OS + arch → classifier → extract resource → load
```

`NativeLibrary` detects the platform at startup:

```java
String osName   = os.contains("mac") ? "osx" : os.contains("win") ? "windows" : "linux";
String archName = arch.equals("aarch64") || arch.equals("arm64") ? "aarch64" : "x86_64";
// → e.g. "linux-x86_64", "windows-x86_64"
```

It then reads `/native/<classifier>/librocksdb.<ext>` from the classpath, writes it to a temporary file, and calls
`SymbolLookup.libraryLookup()`. If no bundled library matches the platform, it throws `UnsatisfiedLinkError` with a
message naming the classifier it looked for.

On purpose, there is **no** fallback to a Homebrew or system-installed `librocksdb`. A system library is a different
build of a different version. Quietly using it would turn a clear "missing library" error into unpredictable crashes.
There is also no way to point the loader at another file (no `-Drocksdb.lib.path`). Loading a native library chosen by
the caller means running any native code inside the JVM, so the loader trusts only the signed jar on the classpath. To
run your own build of `librocksdb`, package it into the native resource jar. See
[Build the native library from source](how-to.md#build-the-native-library-from-source).

All native modules are normal dependencies. An application declares all five, and the loader ignores the ones that do
not match the running platform. Building them is different. Since `zig cc` lets any machine build for any platform, a
plain local build only builds the native library for your own platform by default (a Maven profile, chosen by your OS,
skips the other four). `-Pall-natives` builds all of them on any machine. CI and releases use it.

## Building with Zig

See [ADR-0002](adr/0002-why-zig.md) for the decision record, including the other options considered.

The native library is compiled with `zig cc` / `zig c++` in place of the usual C/C++ compilers. Zig includes clang,
libc++, and the system headers and libraries for macOS, Linux and MinGW-w64 for every target. So one macOS or Linux
machine can build all five platforms the same way every time, with no extra toolchain installed.

macOS and Linux use RocksDB's POSIX `Makefile` (`PORTABLE=1 make shared_lib`), run by `scripts/build-rocksdb.sh`:

| Classifier      | Zig target triple   | Library            |
|:----------------|:--------------------|:-------------------|
| `osx-aarch64`   | `aarch64-macos`     | `librocksdb.dylib` |
| `linux-x86_64`  | `x86_64-linux-gnu`  | `librocksdb.so`    |
| `linux-aarch64` | `aarch64-linux-gnu` | `librocksdb.so`    |

RocksDB's Makefile cannot build for Windows, so Windows uses RocksDB's **CMake** build instead
(`CMAKE_SYSTEM_NAME=Windows`), run by `scripts/build-rocksdb-windows.sh`. There, `zig cc` / `zig c++` are wrapped in
small scripts so they act like a MinGW-w64 cross compiler. CMake needs `CC`/`CXX`/`AR`/`RANLIB` to each be a single
program, unlike `make`, which accepts `CC="zig cc -target ..."` as is:

| Classifier        | Zig target triple     | Library          |
|:------------------|:----------------------|:-----------------|
| `windows-x86_64`  | `x86_64-windows-gnu`  | `librocksdb.dll` |
| `windows-aarch64` | `aarch64-windows-gnu` | `librocksdb.dll` |

It does not work the other way around: on a Windows machine, `build-rocksdb.sh` cannot build *any* platform, not even
macOS or Linux, because RocksDB's `build_detect_platform` needs a POSIX shell and `uname`. The script sees it is on
Windows, prints a message and skips the build without failing. So CI splits the work: the macOS and Linux jobs build and check the
three POSIX platforms, and the Windows job builds and tests the two Windows ones. On a Windows machine, the Windows
script makes CMake use the same `make` it uses itself: left alone, CMake picks the first `gmake` it finds, and on
`windows-latest` that is a copy bundled with Strawberry Perl that fails.

Each `native/<classifier>` Maven module runs the right script during `generate-resources` and packages the result as a
classpath resource. `exec-maven-plugin` cannot start a `.sh` file directly on Windows (`CreateProcess error=193`), so
every native module runs the script through `bash`. That works the same on macOS, Linux, and Windows (through Git Bash
on `windows-latest`).

## What is not wrapped yet

There are two kinds of gap, and the kind decides who can fix it:

- **Type A**: the C API has it, but this library has no Java wrapper yet. This can be done here, now
  (WriteBatchWithIndex, custom comparators, WAL filter, …).
- **Type B**: the C API does not have it at all. It needs a pull request to `facebook/rocksdb` (`c.h` + `c.cc` +
  `c_test.c`) before any Java work can start (persistent cache, wide columns, SST file reader, …).

[c-api-gaps.md](c-api-gaps.md) lists both kinds, with the C functions each one would need. How this library compares to
`rocksdbjni` today is in [reference.md#feature-status](reference.md#feature-status).
