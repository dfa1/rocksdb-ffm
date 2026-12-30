// C functions missing from rocksdb/c.h, compiled into librocksdb as a RocksDB plugin (#231).
//
// Every function is named rocksdb_ffm_*, so it cannot collide with a future upstream one.
// No C++ exception may leave a function in this file.

#include "rocksdb_ffm.h"

#include "rocksdb/version.h"

#define FFM_STRINGIFY_(x) #x
#define FFM_STRINGIFY(x) FFM_STRINGIFY_(x)

extern "C" {

// Upstream PR: https://github.com/facebook/rocksdb/pull/15934
const char* rocksdb_ffm_version_string(void) {
  return FFM_STRINGIFY(ROCKSDB_MAJOR) "." FFM_STRINGIFY(ROCKSDB_MINOR) "." FFM_STRINGIFY(ROCKSDB_PATCH);
}

}  // extern "C"
