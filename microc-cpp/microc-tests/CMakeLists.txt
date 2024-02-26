include(FetchContent)

FetchContent_Declare(
        googletest
        GIT_REPOSITORY https://github.com/google/googletest/
        GIT_TAG v1.14.0
)

FetchContent_Declare(
        approvaltests
        GIT_REPOSITORY https://github.com/approvals/ApprovalTests.cpp/
        GIT_TAG v.10.12.2
)

FetchContent_MakeAvailable(googletest)
FetchContent_MakeAvailable(approvaltests)

file(GLOB_RECURSE MICROC_TEST_SRC "*.cpp")

add_executable(
        microc-tests
        ${MICROC_TEST_SRC}
        ${MICROC_SRC}
)

target_include_directories(
        microc-tests
        PRIVATE
        ../microc
)

target_link_libraries(
        microc-tests
        PRIVATE
        ApprovalTests::ApprovalTests
        GTest::gtest_main
)

include(GoogleTest)
gtest_discover_tests(microc-tests)
