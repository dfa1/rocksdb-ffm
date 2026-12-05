package io.github.dfa1.rocksdbffm;

import java.util.concurrent.atomic.AtomicIntegerArray;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/// The reclamation [Domain] of a child that receives calls (a [Transaction], [RocksIterator], [WalIterator],
/// [Checkpoint] or [ReadBatch]): the same two-bank scheme as [SrcuDomain], with one plain counter per bank instead of
/// a striped one. These objects are not shared across threads in normal use, so there is nothing to stripe, and two
/// ints keep the per-instance memory about what a single in-flight counter cost.
///
/// A thread enters and exits the same bank, so a bank's count cannot read zero while a section is open in it. See
/// [SrcuDomain] for why a close that swaps the pointer first, then calls [#synchronize()], cannot miss a section.
final class ChildDomain implements Domain {

    private final AtomicIntegerArray banks;

    /// The bank new sections count in.
    private volatile int index;

    /// Serializes grace periods, as in [SrcuDomain].
    private final ReentrantLock synchronizing;

    ChildDomain() {
        this.banks = new AtomicIntegerArray(2);
        this.index = 0;
        this.synchronizing = new ReentrantLock();
    }

    @Override
    public int enter() {
        int bank = index;
        banks.getAndIncrement(bank);
        return bank;
    }

    @Override
    public void exit(int bank) {
        banks.getAndDecrement(bank);
    }

    @Override
    public void synchronize() {
        synchronizing.lock();
        try {
            int old = index;
            index = old ^ 1;
            while (banks.get(old) != 0) {
                LockSupport.parkNanos(100_000);
            }
        } finally {
            synchronizing.unlock();
        }
    }

    @Override
    public long openSections() {
        return banks.get(0) + banks.get(1);
    }
}
