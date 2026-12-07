cmake_minimum_required(VERSION 3.22)
project(apricot_adrenotools LANGUAGES C CXX)

if(NOT ANDROID OR NOT CMAKE_ANDROID_ARCH_ABI STREQUAL "arm64-v8a")
  message(FATAL_ERROR "Apricot's Vulkan driver hooks are built for Android arm64-v8a")
endif()

set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(ADT "${CMAKE_CURRENT_LIST_DIR}/../../../third_party/libadrenotools")
set(OUT "${CMAKE_BINARY_DIR}/lib")

add_library(nx_linkernsbypass STATIC
  "${ADT}/lib/linkernsbypass/android_linker_ns.cpp"
  "${ADT}/lib/linkernsbypass/elf_soname_patcher.cpp")
target_include_directories(nx_linkernsbypass PUBLIC "${ADT}/lib/linkernsbypass")
target_compile_options(nx_linkernsbypass PRIVATE -O2 -w)

add_library(nxadreno SHARED "${ADT}/src/driver.cpp")
target_include_directories(nxadreno PRIVATE "${ADT}/include" "${ADT}")
target_compile_options(nxadreno PRIVATE -O2 -w)
target_link_libraries(nxadreno PRIVATE nx_linkernsbypass android log dl)
set_target_properties(nxadreno PROPERTIES OUTPUT_NAME nxadreno LIBRARY_OUTPUT_DIRECTORY "${OUT}")

add_library(hook_impl SHARED
  "${ADT}/src/hook/hook_impl.cpp"
  "binder_compat.c")
target_include_directories(hook_impl PRIVATE "${ADT}/include")
target_compile_options(hook_impl PRIVATE -O2 -w)
target_link_options(hook_impl PRIVATE -Wl,-z,global)
set_target_properties(hook_impl PROPERTIES CXX_VISIBILITY_PRESET hidden OUTPUT_NAME hook_impl LIBRARY_OUTPUT_DIRECTORY "${OUT}")
target_link_libraries(hook_impl PRIVATE nx_linkernsbypass android log dl)

add_library(main_hook SHARED "${ADT}/src/hook/main_hook.c")
target_include_directories(main_hook PRIVATE "${ADT}/include")
target_compile_options(main_hook PRIVATE -O2 -w)
target_link_options(main_hook PRIVATE -Wl,-z,global)
set_target_properties(main_hook PROPERTIES OUTPUT_NAME main_hook LIBRARY_OUTPUT_DIRECTORY "${OUT}")
target_link_libraries(main_hook PRIVATE hook_impl)

add_library(apricot_angle_vulkan SHARED "angle_vulkan_loader.c")
target_include_directories(apricot_angle_vulkan PRIVATE "${ADT}/include")
target_compile_options(apricot_angle_vulkan PRIVATE -O2 -Wall -Wextra)
set_target_properties(apricot_angle_vulkan PROPERTIES
  OUTPUT_NAME apricot_angle_vulkan
  LIBRARY_OUTPUT_DIRECTORY "${OUT}")
target_link_libraries(apricot_angle_vulkan PRIVATE android log dl)
