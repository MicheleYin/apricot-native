# Apricot Native integration notice

This limited Android custom-Vulkan-driver loader is vendored from Peanuts Native's
`dm/third_party/libadrenotools` copy of libadrenotools and liblinkernsbypass by Billy Laws.
The loader and hook sources retain their BSD-2-Clause notices in `LICENSE` and source headers.
`src/hook/kgsl.h` is a Linux KGSL UAPI header under `GPL-2.0 WITH Linux-syscall-note`; its
SPDX identifier and copyright notices are retained. The Android package includes the BSD
license and GPL-2.0 text in `THIRD_PARTY_LICENSES.txt`.

Apricot builds the three required shared libraries with
`scripts/android/adrenotools/CMakeLists.txt`. `scripts/android/adrenotools/binder_compat.c`
provides a compatibility forwarder for Android's Binder transaction-name annotation.
