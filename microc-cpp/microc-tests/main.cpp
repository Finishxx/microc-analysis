#define APPROVALS_GOOGLETEST
#include <ApprovalTests/ApprovalTests.hpp>

// This puts "received" and "approved" files in a separate sub-directory,
// keeping the test source directory tidy:
auto directoryDisposer =
    ApprovalTests::Approvals::useApprovalsSubdirectory("snapshots");

// auto path = "nvim";
// auto arguments = "-d {Approved} {Received}";
// auto reporter =
//     ApprovalTests::CustomReporter::createForegroundReporter(path, arguments);
// auto defaultReporterDisposer =
//     ApprovalTests::Approvals::useAsDefaultReporter(reporter);
