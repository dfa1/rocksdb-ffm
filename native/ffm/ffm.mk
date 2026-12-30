# RocksDB plugin "ffm": this project's own C functions, compiled into librocksdb (#231).
# RocksDB's CMakeLists.txt reads the line below with a regex that takes the first match in this
# file: keep its exact spacing, and never write the same assignment in a comment.
ffm_SOURCES = patches-rocksdb-ffm.cc
