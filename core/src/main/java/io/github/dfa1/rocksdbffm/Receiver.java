package io.github.dfa1.rocksdbffm;

/// Which native pointer a guarded handle reads from its receiver, the first wrapper argument. Named at every
/// `NativeLibrary.guardedDowncall` declaration, never derived from the class: a [TransactionDB] is both the owner of a
/// `rocksdb_transactiondb_t*` and the holder of a base `rocksdb_t*`, and which one a symbol takes is a fact about the
/// symbol.
enum Receiver {

    /// The shared `rocksdb_t*`, [NativeDB#dbPtr()]: every `rocksdb_*` call that takes a `rocksdb_t* db`, on any database
    /// type. Only a [NativeDB] has one.
    BASE_DB,

    /// The receiver's own pointer, [NativeObject#ptr()]: a `rocksdb_transactiondb_*` call on a [TransactionDB], an
    /// `rocksdb_optimistictransactiondb_*` call on an [OptimisticTransactionDB], and any call on a child that receives
    /// calls (a [Transaction], [WalIterator], [Checkpoint]).
    OWN
}
