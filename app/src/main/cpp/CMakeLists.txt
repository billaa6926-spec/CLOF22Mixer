cmake_minimum_required(VERSION 3.22.1)
project(clofdsp CXX)
add_library(clofdsp SHARED jni.cpp)
target_compile_features(clofdsp PRIVATE cxx_std_17)
target_compile_options(clofdsp PRIVATE -O3 -ffast-math -fno-finite-math-only -Wall -Wextra)
# Required for devices with 16 KB memory pages.
target_link_options(clofdsp PRIVATE "-Wl,-z,max-page-size=16384")
