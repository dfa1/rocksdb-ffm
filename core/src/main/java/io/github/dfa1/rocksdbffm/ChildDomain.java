package io.github.dfa1.rocksdbffm;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.concurrent.locks.LockSupport;

/// The reclamation [Domain] of a child that receives calls (a [Transaction], [RocksIterator], [WalIterator],
/// [Checkpoint] or [Replayer]): the same two-bank scheme as [SrcuDomain], with one plain counter per bank instead of
/// a striped one. These objects are not shared across threads in normal use, so there is nothing to stripe, and two
/// ints in the object itself keep the per-instance memory and the cost of a call about what a single in-flight
/// counter was: an iterator enters and exits on every `next()`.
///
/// A thread enters and exits the same bank, so a bank's count cannot read zero while a section is open in it. See
/// [SrcuDomain] for why a close that swaps the pointer first, then calls [#synchronize()], cannot miss a section.
final class ChildDomain implements Domain {

    private static final VarHandle COUNT_0;
    private static final VarHandle COUNT_1;

    static {
        try {
            MethodHandles.Lookup lookup = MethodHandles.lookup();
            COUNT_0 = lookup.findVarHandle(ChildDomain.class, "count0", int.class);
            COUNT_1 = lookup.findVarHandle(ChildDomain.class, "count1", int.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /// The bank new sections count in.
    private volatile int index;

    /// The sections open in each bank, updated only through [#COUNT_0] and [#COUNT_1].
    private int count0;
    private int count1;

    ChildDomain() {
        this.index = 0;
        this.count0 = 0;
        this.count1 = 0;
    }

    @Override
    public int enter() {
        int bank = index;
        if (bank == 0) {
            COUNT_0.getAndAdd(this, 1);
        } else {
            COUNT_1.getAndAdd(this, 1);
        }
        return bank;
    }

    @Override
    public void exit(int bank) {
        if (bank == 0) {
            COUNT_0.getAndAdd(this, -1);
        } else {
            COUNT_1.getAndAdd(this, -1);
        }
    }

    /// Serializes grace periods on the domain's own monitor: nothing outside this class ever locks a child domain.
    @Override
    public synchronized void synchronize() {
        int old = index;
        index = old ^ 1;
        while (count(old) != 0) {
            LockSupport.parkNanos(100_000);
        }
    }

    private int count(int bank) {
        return (int) (bank == 0 ? COUNT_0.getVolatile(this) : COUNT_1.getVolatile(this));
    }

    @Override
    public long openSections() {
        return count(0) + count(1);
    }
}
