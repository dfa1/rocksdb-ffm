package io.github.dfa1.rocksdbffm;

/// A reclamation domain: decides when the native object it guards can be freed. See
/// [ADR 0010](https://github.com/dfa1/rocksdb-ffm/blob/main/docs/adr/0010-reclamation-domains.md).
///
/// A native call runs between [#enter()] and [#exit(int)], a read-side section. [#synchronize()] is the grace
/// period: it returns once every section that began before it has ended. Sections that begin during the grace
/// period do not delay it.
///
/// Two implementations: a database's [SrcuDomain] (striped, shared by many threads) and the compact [ChildDomain] of
/// each child that receives calls. They are final classes, and a guarded handle names the one its receiver has, so
/// the hot path never dispatches on this interface.
///
/// Never call [#synchronize()] from inside a section of the same domain on the same thread: it would wait for itself.
sealed interface Domain permits SrcuDomain, ChildDomain {

    /// Begins a read-side section.
    ///
    /// @return the token to hand to [#exit(int)]
    int enter();

    /// Ends the read-side section [#enter()] began.
    ///
    /// @param token the value [#enter()] returned
    void exit(int token);

    /// The grace period: returns once every section that began before this call has ended.
    void synchronize();

    /// @return how many sections are open right now, for tests asserting that none leaked
    long openSections();
}
