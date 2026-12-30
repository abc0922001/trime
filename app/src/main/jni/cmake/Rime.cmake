# SPDX-FileCopyrightText: 2015 - 2024 Rime community
#
# SPDX-License-Identifier: GPL-3.0-or-later

if(ANDROID)
  # if you want to add some new plugins, add them to librime_jni/rime_jni.cc too
  set(RIME_PLUGINS librime-lua librime-octagram librime-predict)

  # symlink plugins
  foreach(plugin ${RIME_PLUGINS})
    if(NOT EXISTS "${CMAKE_SOURCE_DIR}/librime/plugins/${plugin}")
      file(CREATE_LINK "${CMAKE_SOURCE_DIR}/${plugin}"
           "${CMAKE_SOURCE_DIR}/librime/plugins/${plugin}" COPY_ON_ERROR SYMBOLIC)
    endif()
  endforeach()

  # librime-lua depends on the thirdparty sources in a separate submodule.
  if(NOT EXISTS "${CMAKE_SOURCE_DIR}/librime/plugins/librime-lua/thirdparty")
    file(CREATE_LINK "${CMAKE_SOURCE_DIR}/librime-lua-deps"
         "${CMAKE_SOURCE_DIR}/librime/plugins/librime-lua/thirdparty"
         COPY_ON_ERROR SYMBOLIC)
  endif()
endif()

# librime
option(BUILD_TEST "Build librime tests" OFF)
option(BUILD_STATIC "Build librime statically" ON)
add_subdirectory(librime)
if(MSVC AND TARGET leveldb)
  get_target_property(_leveldb_iface_opts leveldb INTERFACE_COMPILE_OPTIONS)
  if(_leveldb_iface_opts)
    list(FILTER _leveldb_iface_opts EXCLUDE REGEX "^-Wno-error$")
    set_target_properties(
      leveldb PROPERTIES INTERFACE_COMPILE_OPTIONS "${_leveldb_iface_opts}")
  endif()
  unset(_leveldb_iface_opts)
endif()
target_compile_options(
  rime-static
  PRIVATE "$<$<NOT:$<CXX_COMPILER_ID:MSVC>>:-Wno-error=deprecated-declarations>"
)
target_link_libraries(rime-static PRIVATE trime-reproducible-build)
if(TARGET rime-lua-objs)
  target_link_libraries(rime-lua-objs PRIVATE trime-reproducible-build)
endif()
if(TARGET rime-octagram-objs)
  target_link_libraries(rime-octagram-objs PRIVATE trime-reproducible-build)
endif()

if(NOT ANDROID)
  add_executable(
    rime_deployer "${CMAKE_SOURCE_DIR}/librime/tools/rime_deployer.cc"
                  "${CMAKE_SOURCE_DIR}/rime_deployer_host/modules.cc")
  target_compile_features(rime_deployer PRIVATE cxx_std_17)
  target_include_directories(
    rime_deployer
    PRIVATE "${CMAKE_SOURCE_DIR}/librime/src"
            "${CMAKE_BINARY_DIR}/librime/src"
            "${CMAKE_SOURCE_DIR}/librime/tools")
  target_link_libraries(rime_deployer PRIVATE rime-static)
  if(WIN32)
    target_link_libraries(rime_deployer PRIVATE bcrypt ws2_32)
  endif()
endif()
