cmake_minimum_required(VERSION 3.5)
cmake_policy(SET CMP0135 NEW)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_EXPORT_COMPILE_COMMANDS on)

project(microc)

include(FetchContent)

FetchContent_Declare(
    argparse
    GIT_REPOSITORY https://github.com/p-ranav/argparse.git
    GIT_TAG v3.0
)

FetchContent_MakeAvailable(argparse)

file(GLOB_RECURSE MICROC_SRC "microc/*.cpp")
list(REMOVE_ITEM MICROC_SRC "${CMAKE_SOURCE_DIR}/microc/main.cpp")

add_executable(microc "microc/main.cpp" ${MICROC_SRC})
target_include_directories(microc PRIVATE ${CMAKE_SOURCE_DIR}/microc)
target_compile_options(microc PRIVATE -Wall -Wextra -Wpedantic)
target_link_libraries(microc argparse)

include(CTest)
if(BUILD_TESTING)
  add_subdirectory(microc-tests)
endif()
