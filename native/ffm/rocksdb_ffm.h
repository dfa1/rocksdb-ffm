#pragma once

#include "rocksdb/c.h"

#ifdef __cplusplus
extern "C" {
#endif

/* "major.minor.patch" of the RocksDB this library was built from. Static: do not free. */
extern ROCKSDB_LIBRARY_API const char* rocksdb_ffm_version_string(void);

#ifdef __cplusplus
}
#endif
