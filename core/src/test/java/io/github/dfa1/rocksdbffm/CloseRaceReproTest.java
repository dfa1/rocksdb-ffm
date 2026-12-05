package io.github.dfa1.rocksdbffm;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.lang.foreign.Arena;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/// Throwaway: a put that fills the memtable runs onMemTableSealed on the writing thread, between RocksDB's
/// mutex_.Unlock() and mutex_.Lock(). The callback holds the put there while another thread closes the database.
class CloseRaceReproTest {

    @Test
    void unguardedArenaPut(@TempDir Path dir) throws Exception {
        race(dir, true);
    }

    @Test
    void guardedPut(@TempDir Path dir) throws Exception {
        race(dir, false);
    }

    /// A transaction's calls pass only its own pointer, never the database's.
    @Test
    void transactionCommit(@TempDir Path dir) throws Exception {
        var inCallback = new CountDownLatch(1);
        var closed = new CountDownLatch(1);
        EventNotifier notifier = new EventNotifier() {
            @Override
            public void onMemTableSealed(MemTableInfo info) {
                inCallback.countDown();
                try {
                    closed.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        var options = Options.newOptions().setCreateIfMissing(true)
                .setWriteBufferSize(MemorySize.ofKB(64))
                .addEventListener(notifier);
        TransactionDB db = RocksDB.openTransaction(dir, options, TransactionDBOptions.newTransactionDBOptions());
        byte[] value = new byte[4096];

        Thread writer = Thread.ofPlatform().start(() -> {
            try {
                for (int i = 0; ; i++) {
                    Transaction txn = db.beginTransaction(WriteOptions.newWriteOptions());
                    txn.put(("k" + i).getBytes(), value);
                    txn.commit();
                }
            } catch (IllegalStateException expected) {
                System.out.println("writer stopped cleanly: " + expected.getMessage());
            }
        });

        inCallback.await();
        System.out.println("commit is inside onMemTableSealed; closing the TransactionDB from another thread");
        db.close();
        System.out.println("close() returned");
        closed.countDown();
        writer.join();
        System.out.println("survived transactionCommit");
    }

    private static void race(Path dir, boolean arenaVariant) throws Exception {
        var inCallback = new CountDownLatch(1);
        var closed = new CountDownLatch(1);
        EventNotifier notifier = new EventNotifier() {
            @Override
            public void onMemTableSealed(MemTableInfo info) {
                inCallback.countDown();
                try {
                    // the guarded close waits for this put, so don't wait forever
                    closed.await(3, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        var options = Options.newOptions().setCreateIfMissing(true)
                .setWriteBufferSize(MemorySize.ofKB(64))
                .addEventListener(notifier);
        ReadWriteDB db = RocksDB.openReadWrite(dir, options);
        byte[] value = new byte[4096];

        Thread writer = Thread.ofPlatform().start(() -> {
            try (Arena arena = Arena.ofConfined()) {
                for (int i = 0; ; i++) {
                    byte[] key = ("k" + i).getBytes();
                    if (arenaVariant) {
                        db.put(arena, key, value);
                    } else {
                        db.put(key, value);
                    }
                }
            } catch (IllegalStateException expected) {
                System.out.println("writer stopped cleanly: " + expected.getMessage());
            }
        });

        inCallback.await();
        System.out.println("put is inside onMemTableSealed; closing from another thread, arenaVariant=" + arenaVariant);
        db.close();
        System.out.println("close() returned");
        closed.countDown();
        writer.join();
        System.out.println("survived, arenaVariant=" + arenaVariant);
    }
}
