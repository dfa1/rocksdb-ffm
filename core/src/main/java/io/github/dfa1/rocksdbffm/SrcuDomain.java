package io.github.dfa1.rocksdbffm;

import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.locks.LockSupport;
import java.util.concurrent.locks.ReentrantLock;

/// The reclamation [Domain] of a database: decides when a native object can be freed, the way Linux's sleepable RCU (SRCU) does. See
/// [ADR 0010](https://github.com/dfa1/rocksdb-ffm/blob/main/docs/adr/0010-reclamation-domains.md).
///
/// A native call runs between [#enter()] and [#exit(int)], a read-side section. [#synchronize()] is the grace
/// period: it returns once every section that began before it has ended. Sections that begin during the grace period
/// do not delay it: they count in the other of the domain's two banks.
///
/// Each bank is a striped counter: an [AtomicLongArray] of per-thread stripes, each padded to its own cache lines, so
/// threads sharing a domain do not contend on one counter. A thread enters and exits on the same stripe of the same
/// bank, so no stripe ever goes negative and a bank's sum cannot read zero while a section is open in it.
///
/// Retiring an object has three steps, in this order: swap its pointer to NULL (so a section that begins afterward
/// finds it closed), [#synchronize()], then destroy it. A section must count itself ([#enter()]) before it reads the
/// object's pointer: with all of it sequentially consistent, either the section reads NULL and throws, or its count is
/// visible to the grace period, which waits for it.
///
/// Never call [#synchronize()] from inside a section of the same domain on the same thread: it would wait for itself.
final class SrcuDomain implements Domain {

    private static final int STRIPES = 64;
    private static final int STRIPE_PADDING = 16;
    /// One bank: `STRIPES` padded stripes, plus a padding slot on each side against false sharing with the neighbor.
    private static final int BANK_LENGTH = (STRIPES + 2) * STRIPE_PADDING;

    /// Both banks, back to back: bank `b` starts at `b * BANK_LENGTH`.
    private final AtomicLongArray banks;

    /// The bank new sections count in.
    private volatile int index;

    /// Serializes grace periods: two concurrent flips would swap the banks back before the first drained. A
    /// private lock rather than `synchronized (this)`, which user code could hold, and which pins a virtual thread.
    private final ReentrantLock synchronizing;

    SrcuDomain() {
        this.banks = new AtomicLongArray(2 * BANK_LENGTH);
        this.index = 0;
        this.synchronizing = new ReentrantLock();
    }

    private static int stripe() {
        return (((int) Thread.currentThread().threadId() & (STRIPES - 1)) + 1) * STRIPE_PADDING;
    }

    /// Begins a read-side section.
    ///
    /// @return the bank the section counts in; hand it to [#exit(int)]
    @Override
    public int enter() {
        int bank = index;
        banks.getAndIncrement(bank * BANK_LENGTH + stripe());
        return bank;
    }

    /// Ends the read-side section [#enter()] began.
    ///
    /// @param bank the value [#enter()] returned
    @Override
    public void exit(int bank) {
        banks.getAndDecrement(bank * BANK_LENGTH + stripe());
    }

    /// The grace period: returns once every section that began before this call has ended. Flips the bank new
    /// sections count in, then waits for the other bank to drain.
    ///
    /// Must not be called from inside a section of this domain on the calling thread.
    @Override
    public void synchronize() {
        synchronizing.lock();
        try {
            int old = index;
            index = old ^ 1;
            while (sum(old) != 0) {
                LockSupport.parkNanos(100_000);
            }
        } finally {
            synchronizing.unlock();
        }
    }

    private long sum(int bank) {
        long sum = 0;
        for (int i = 1; i <= STRIPES; i++) {
            sum += banks.get(bank * BANK_LENGTH + i * STRIPE_PADDING);
        }
        return sum;
    }

    /// @return how many sections are open right now, in both banks, for tests asserting that none leaked
    @Override
    public long openSections() {
        return sum(0) + sum(1);
    }
}
