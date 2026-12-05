# ADR 0010: Reclamation domains and guarded downcall handles

- **Status:** Proposed
- **Date:** 2026-12-05
- **Deciders:** project maintainer
- **Supersedes:** —
- **Superseded by:** —

## Context

Most JVM crashes fixed so far had one shape: one thread frees a native object while another thread is still
inside a native call that uses it (#104, #140, #143, #312, #327, #340, #362). Each fix added a local mechanism:
child registration, a close-time sweep, a stack walk for callbacks, an in-flight counter on the database (#362)
and another on `RocksIterator`.

The in-flight counters are opt-in: every call site must remember `NativeDB.enter()`/`exit()` around its
`invokeExact` and must read `dbPtr()` only inside them. An audit of `core` (every method that passes a database
pointer to `invokeExact`) found about 80 guarded call sites and about 90 that are not:

- `put(Arena, …)`, `write(Arena, …)`, `ingestExternalFile`, `createColumnFamily`, `dropColumnFamily`,
  `getSnapshot`;
- all of `RocksDBMonitoringOperations` (`verifyChecksum`, `verifyFileChecksums`, `getApproximateSizes`);
- `BackupEngine.createNewBackup(db)`, `Checkpoint`, `Replayer`, `ReadBatch`, `TtlDB.createColumnFamily`;
- every call of `TransactionDB` and `Transaction` (#363).

The long-running ones (`verifyChecksum`, `createNewBackup`, `ingestExternalFile`) leave the widest window. Two more
holes are structural rather than forgotten call sites:

- **Children freed under a call.** A database close waits for its own calls, then releases its children.
  `WalIterator`, `Checkpoint`, `Transaction` and `ReadBatch` do not count their calls, so the sweep can free one
  while another thread is inside it.
- **Arguments retired while the receiver stays open (#380).** `dropColumnFamily` destroys the handle while other
  threads may be using it. Waiting until the database's in-flight count reaches zero does not work here: under
  steady load it may never reach zero at any instant, so the drop would wait forever.

Adding more hand-written guards, plus a CI check to find the missing ones, would close today's list but keep the
cause: safety that depends on every call site remembering.

### Prior art

| Pattern | Source | Read side | Fit |
|:--|:--|:--|:--|
| Hazard pointers | C++26 `std::hazard_pointer` (P2530), folly | Publish each pointer in a per-thread slot, then a store-load fence | Waits only for users of the freed object, but needs a full fence per pointer: folly avoids it with asymmetric fences (`membarrier`), which Java does not have. Per-thread slots multiply with virtual threads |
| RCU / epochs | C++26 `std::rcu` (P2545), Rust `crossbeam-epoch` | Cheap read-side section; freed objects are retired and destroyed after a grace period | Classic RCU detects grace periods from quiescent states and assumes readers do not block; our native calls block for minutes (`compactRange`, a lock wait) |
| **SRCU** | Linux `kernel/rcu/srcutree.c` | Per-CPU lock/unlock counter pairs, in two banks selected by an index | Built for readers that sleep. A grace period flips the index, so new readers use the other bank, and waits for the old bank to drain |
| Lifetimes + `Arc` | Rust `rust-rocksdb` | The compiler stops a handle outliving its database; shared column family handles are reference counted | The lifetime half is our parent/child tree. The `Arc` half, in Java, is one shared counter per object: the contention #363 measured at ~500× |
| Session acquire | JDK FFM | A downcall acquires the session of each segment argument | Rejected in #363: a shared session has one acquire counter |

The striped counter `NativeDB` uses today is already one SRCU bank, and so is the two-`LongAdder` counter
tried on the `longadder-inflight` branch. What they lack is the second bank, which is what lets a grace period
end under steady load.

## Decision

### Domains

A **domain** decides when a native object can be freed. It has two operations, `int enter()` and `exit(int)`,
and a grace-period wait: `synchronize()` returns once every call that entered before it has exited. `Domain` is a
sealed interface with two final implementations.

- Each **database** has an `SrcuDomain`: two banks and a bank index. `synchronize()` flips the index and waits for
  the old bank to drain. New calls go to the other bank, so they never delay it. Each bank is the striped counter
  `NativeDB` used before (#362): an `AtomicLongArray` of 64 padded stripes picked by thread id. A thread enters and
  exits on the same stripe, so no stripe ever goes negative and the sum cannot read zero while a call is in flight.
  SRCU's own banks are sharded the same way, per CPU.
- Each **child that receives calls** (`Transaction`, `RocksIterator`, `WalIterator`, `Checkpoint`, `Replayer`) has a
  `ChildDomain`: the same two-bank scheme with one plain counter per bank (two `int` fields updated through `VarHandle`s), no striping.
  These objects are not shared across threads in normal use, so there is nothing to stripe, and the per-instance cost is
  about what `RocksIterator`'s single in-flight counter was. A child's close waits only on its own domain, so closing
  an iterator never waits for an unrelated long call on the database.
- `ReadBatch` is neither: it is confined to one thread, so its own close cannot race its calls, and it holds no
  pointer of its own. Its calls enter the database's domain.

Objects that are only ever passed as arguments (column family handles, snapshots) have no domain of their own.
They belong to their database's domain, and to the domains of the children whose calls take them along (below).

### Guarded downcall handles

`NativeLibrary` builds the guard into the `MethodHandle`. A guarded handle takes the wrapper objects
(`NativeDB`, `ColumnFamilyHandle`, `ReadOptions`, ...) instead of raw `MemorySegment` pointers, and runs, in order:

1. `token = receiver.domain().enter()`, where the receiver is the first wrapper that has a domain: usually the first
   argument, but `BackupEngine.createNewBackup` takes the engine (no domain) and then the database;
2. the pointer accessor of every wrapper, so each pointer is read inside the section and a closed object throws
   `IllegalStateException` here;
3. the downcall;
4. `exit(token)` in a `finally`.

It is assembled with `foldArguments`, `filterArguments` and `tryFinally` and held in a `private static final`
field, so the JIT inlines it like the plain handle. The receiver's concrete domain class (`SrcuDomain` or `ChildDomain`)
is resolved when the handle is built, never through the `Domain` interface, so the hot path stays monomorphic. A call
site has no pointer to pass, so it cannot skip the guard, and no CI check is needed to find one that did.

**Receiver pointers are named, not guessed.** Which pointer a symbol takes from its receiver is a fact about the symbol,
and a class does not determine it: a `TransactionDB` is both the owner of a `rocksdb_transactiondb_t*` and the holder
of the base `rocksdb_t*` that every shared `rocksdb_*` call takes. So the declaration says it:

```java
private static final MethodHandle MH_PUT_CF = NativeLibrary.guardedDowncall(
    "rocksdb_put_cf", FunctionDescriptor.ofVoid(...), Receiver.BASE_DB, NativeDB.class, WriteOptions.class, ColumnFamilyHandle.class
);
```

`Receiver.BASE_DB` reads `dbPtr()` (the shared `rocksdb_t*`: every `rocksdb_*` call on any database type);
`Receiver.OWN` reads `ptr()` (a `rocksdb_transactiondb_*` call on a `TransactionDB`, any call on a child that receives
calls). Of the other wrappers, `ReadOptions` is read through `readPtr()`, which also checks that its snapshot is still open,
and every other through `ptr()`. `CheckPrototypes` requires the `Receiver` argument and checks the wrapper classes
against the descriptor.

A scoped zero-copy read (a pinned value or an iterator entry handed to a `Mapper`) needs the section to stay open
until the `Mapper` returns, not only for the downcall. So does a call that creates a child (an iterator, a snapshot,
a column family handle, a transaction, a checkpoint): the section must span the child's registration with its owner,
or a close that sweeps the children between the downcall and the registration would leak it. Those sites enter and
exit their domain explicitly, with a one-line comment saying why. `RocksIterator` keeps its own enter and exit too,
because it records the calling thread on every call for its `Mapper` check, which a handle built from combinators
cannot do; only its counter became a `ChildDomain`.

### Closing is retiring

`close()` swaps the pointer to NULL, as today, so new calls throw. It then waits for a grace period before the
native destroy:

- a **database** waits on its own domain, then releases its children, still synchronously because a reopen right
  after `close()` needs the directory lock. The children that receive calls go first, each waiting for its own calls;
  only then the objects that are merely passed as arguments (column family handles, snapshots). A call on a child may
  still be using one, and destroying it first would free it under that call;
- a **child that receives calls** waits on its own domain only;
- a **column family handle or snapshot** is retired through its owner: it waits on the database's domain **and** on the
  domain of every live child registered under it, transitively (a transaction's iterator is a child of the
  transaction, not of the database). The calls on a child enter the child's domain, not the database's, yet they pass the
  handle along, so the database's domain alone would not cover them. A snapshot taken from a transaction also waits on
  the owners above it. This fixes #380 without a counter per handle: the drop waits only for calls that started before it.

### Rules

- Never wait for a grace period from inside a read-side section of the same domain: the classic RCU rule. This is
  the existing ban on closing a database from inside a callback (`CALLBACK_HOSTS`) and on releasing an iterator's
  owner from inside its `Mapper` (`refuseFromInsideAMapper`). Both checks stay, and the callback check now also guards
  `dropColumnFamily` and releasing a `Snapshot`.
- Objects that belong to no database (`ReadOptions`, `WriteOptions`, `Options`, ...) stay outside any domain. Closing
  one while another thread passes it to a call remains unsupported and documented, as #363 decided. A process-wide
  domain could cover them later.

### What this replaces, and what stays

| Mechanism | Fate |
|:--|:--|
| `NativeDB.enter()`/`exit()`/`awaitInFlightCalls()` at each call site | **Replaced** by guarded handles and the database's domain |
| The striped in-flight counter (`AtomicLongArray`, 64 padded stripes) | **Kept, moved**: it becomes one bank of the database's domain, two per database |
| Open-coded `NativeDB.enter()`/`exit()` sections | **Kept where the section must outlive the downcall**: pinned values handed to a `Mapper`, and the calls that create a child. Everything else is a guarded handle |
| The two-`LongAdder` counter (`longadder-inflight` branch) | **Dropped**, unless a same-harness benchmark shows it beats the striped counter: the spike measured it at 4–5 ns per call |
| `RocksIterator`'s hand-written `inFlight` counter | **Replaced** by a `ChildDomain`. `lastCaller`/`inUseByCurrentThread` stay, for the `Mapper` check, so its calls stay hand-written |
| Per-handle counter or deferred destroy for #380 | **Not needed**: the drop retires the handle into the database's domain |
| CI check for unguarded call sites | **Not needed**: there is no pointer to pass |
| `NativeObject`'s atomic pointer swap and idempotent `close()` | **Stays**: it is the first half of retiring |
| `transferOwnership()`, `makeImmortal()` | **Stay**: they decide *who* frees an object, not *when* |
| Parent/child tree, `releaseChildren()`, registration race fix (#143) | **Stay**: they decide *what* must be released first. The domain decides when that release is safe |
| `CALLBACK_HOSTS` stack walk, `refuseFromInsideAMapper()` | **Stay**: they enforce the RCU rule above |
| `BackgroundUpcallThreads`, `UpcallRegistry`, upcall error handling | **Stay**: callback plumbing, unrelated to freeing |
| `NativeCalls` error handling (ADR 0004) | **Stays**: unrelated |

### What this does not cover

Domains make *freeing* safe. These crash classes remain, each needing its own fix or contract:

| Class | Example | Remedy |
|:--|:--|:--|
| Closing an object that belongs to no database while another thread passes it to a call | `ReadOptions`, `WriteOptions`, `Options` closed mid-`get` | Documented as unsupported (#363); a process-wide domain later |
| Closing a free-standing receiver while another thread calls it | `WriteBatch`, `SstFileWriter`, `BackupEngine` (a restore), `Cache` | A single-counter domain each, if benchmarks allow it on `WriteBatch`'s hot path; otherwise documented |
| Bypassing the guard with a raw pointer | `NativeObject.ptr()` and `dbPtr()` are public, so user code can hand a pointer to its own downcall | Make them package-private once no capability interface needs them (see #290) |
| A native call made in a state where RocksDB's behavior is undefined | `key()` on an invalid iterator; `WalIterator.getBatch()` twice (#152) | Java-side state checks, per class |
| Binding bugs | A wrong `FunctionDescriptor` or `size_t`; reading past a native array (#147, #148) | `CheckPrototypes`, `CheckEnums`, PIT, tests |
| An exception escaping an upcall | Any callback without a `catch (Throwable)`: the JVM terminates | **Done**: `NativeLibrary.upcall` wraps every stub in one `catchException` that logs at ERROR and returns zero. Targets that have a better fallback keep their own catch |
| RocksDB aborting the process | A failed assertion, `std::terminate` on an exception that crosses `db/c.cc`, corruption handling | Out of reach of an in-process library |

Zero-copy views handed to a `Mapper` are not on this list: they are scoped to an arena closed when the `Mapper`
returns, so a retained view throws instead of reading freed memory.

### Where the migration stands

Call sites that pass a pointer owned by a database or a child, after the migration:

| Kind | Count | Where |
|:--|--:|:--|
| Guarded handles (`NativeLibrary.guardedDowncall`) | 79 | the read, write, compaction, tracing and monitoring bindings; `TransactionDB`; `Transaction`; `WalIterator`; `Checkpoint`; `LiveFiles`; `LiveFilesStorageInfo`; `SecondaryDB`; `BackupEngine` |
| Explicit sections: pinned values handed to a `Mapper`, or copied out | 30 | the read bindings (4), `TransactionDB` (9), `Transaction` (14), `ReadBatch` (3) |
| Explicit sections: a call that creates a child | 15 | iterators, snapshots, WAL iterators, column family handles (`createCf`, `TtlDB`, `TransactionDB`), transactions, checkpoints, replayers |
| Explicit sections: `Replayer`, which checks a list of column family handles inside the section | 3 | `prepare`, `replay`, `getHeaderTimestamp` |
| `RocksIterator`, which records its calling thread on every call | 21 | its own enter and exit, on its `ChildDomain` |

Before, about 90 call sites were unguarded, `TransactionDB`, `Transaction`, `ReadBatch`, `Checkpoint`, `Replayer`,
`WalIterator`, `put(Arena, ...)`, `write(Arena, ...)`, `ingestExternalFile`, `createColumnFamily`, `getSnapshot` and
the monitoring and tracing calls among them. None is left. `RocksDB.open*` still reads `dbPtr()` once, right after the
open, before any other thread can hold the database.

## Consequences

### Positive

- Every native call that receives a domain-owned object is guarded by construction: the ~90 unguarded call sites
  above, `TransactionDB` and `Transaction` included, are covered by converting their handles.
- One mechanism for databases, call-receiving children and argument objects, instead of one per incident.
- Column family drop and snapshot release become safe against in-flight calls, with no per-call cost beyond the
  domain the call already enters.

### Negative

- `invokeExact` call sites change from pointers to wrapper types, and the `MH_` shape rules in `AGENTS.md`
  and `scripts/CheckPrototypes.java` must allow guarded handles.
- A close that retires an argument object (drop, snapshot release) waits for the longest call that started
  before it, including an unrelated long `compactRange` on the same database.
- Every guarded call pays the domain's counter pair, including cold calls that skip the guard today.

### Risks to manage

- The spike guarded one wrapper argument. The builder must handle descriptors with several, at any position,
  and stay inlined: measure a two- and three-argument shape before converting call sites.
- The counter implementation matters more than the combinator (see below). Benchmark the striped counter and
  `LongAdder` under the same harness before picking one.

## Spike

JMH 1.37, JDK 25.0.5, 18-core Apple M5 Max, 2 forks. `strlen` on a 1-byte string stands in for a cheap native
call, so the guard dominates. ns/op:

| Threads | No guard | Hand-written guard (two `LongAdder`s) | Guarded handle (SRCU, two banks of `LongAdder`s) |
|--:|--:|--:|--:|
| 1 | 3.04 | 6.98 | 7.77 |
| 8 | 3.36 | 8.04 | 8.31 |
| 18 | 3.65 | 8.53 | 8.73 |

- Building the guard into the handle costs 0.2–0.8 ns over writing it by hand.
- The `LongAdder` pair costs 4–5 ns per call. #363's spike measured the striped counter on `main` at ~1.4 ns,
  under a different harness.

The implementation (`NativeLibrary.guardedDowncall`, `SrcuDomain`: two banks of the striped counter from `main`) measured
with `GuardedHandleBenchmark`, same JMH settings, 1 to 3 wrapper arguments. `strlen` (1 pointer), `memcmp` (2 pointers
and a length) and `strtok_r` (3 pointers) stand in for the native call; the first pointer is the shared database.
ns/op, hand-written / guarded handle (no guard in brackets):

| Threads | 1 wrapper | 2 wrappers | 3 wrappers |
|--:|--:|--:|--:|
| 1 | 5.00 / 4.84 (3.13) | 5.19 / 5.03 (3.19) | 5.49 / 5.39 (3.76) |
| 8 | 5.68 / 5.34 (3.36) | 5.81 / 5.65 (3.64) | 6.43 / 6.43 (4.35) |
| 18 | 6.35 / 6.04 (3.74) | 6.90 / 6.64 (4.21) | 7.78 / 7.53 (5.08) |

- The guarded handle is never slower than the hand-written guard, at any arity or thread count.
- The striped counter's guard costs about 2 ns per call, against 4 to 5 ns for the `LongAdder` pair above.

A correctness check of the guarded handle, with a slow Java method standing in for the downcall:

- a grace period waits for a call already inside;
- a new call on the retired object throws at once (0.04 ms) instead of blocking;
- the grace period ends when the inside call returns;
- both banks balance after a call that throws.

## Alternatives considered

- **More hand-written guards plus a CI check.** Closes today's gaps; keeps the dependence on every call site, and
  needs a separate mechanism for #380.
- **Hazard pointers.** Precise waits, but a full fence per pointer argument and a slot registry per thread.
- **A reference count per object (`Arc`-style).** One contended counter on every shared object.
- **FFM shared sessions.** Rejected in #363 for the same contention.
- **Defer destroying dropped column family handles until the database closes.** Zero cost, but a dropped column
  family's disk space is not reclaimed until then, and it fixes only #380.
- **One process-wide domain.** Would also cover options objects, but couples every close to the longest call in
  the process, across databases.

## References

- #362, #363, #380: in-flight guard, its follow-ups, column family drop
- [P2530R3: Hazard pointers for C++26](https://open-std.org/jtc1/sc22/wg21/docs/papers/2023/p2530r3.pdf)
- [P2545R3: Read-Copy Update (RCU)](https://www.open-std.org/JTC1/SC22/WG21/docs/papers/2023/p2545r3.pdf)
- [Paul McKenney: RCU API in C++26](https://people.kernel.org/paulmck/stupid-rcu-tricks-rcu-api-in-cpp26)
- [Linux `kernel/rcu/srcutree.c`](https://stuff.mit.edu/afs/sipb.mit.edu/contrib/linux/kernel/rcu/srcutree.c)
- [rust-rocksdb `BoundColumnFamily`](https://docs.rs/rocksdb/latest/rocksdb/struct.BoundColumnFamily.html)
- [ADR 0003](0003-ownership-model.md): ownership model; [ADR 0004](0004-error-handling.md): error handling
