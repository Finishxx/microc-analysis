#include <argparse/argparse.hpp>
#include <cstdlib>
#include <fstream>
#include <iostream>
#include <memory>
#include <sstream>
#include <variant>

#include "interpreter.h"
#include "microc.h"
#include "parser.h"
#include "semantic.h"

struct RunOptions {
  bool ascii;
  bool output_retval;
  std::optional<std::string> input_file;
  std::optional<std::string> input;
  std::string program;
  std::vector<i32> args;
};

struct TypeOptions {
  std::string program;
};

struct Error {
  std::string msg;
};

using Options = std::variant<RunOptions, TypeOptions, Error>;

Options parse_cli(int argc, char *argv[]);
int run(RunOptions const &opts);
int type(TypeOptions const &opts);
static void print_error(microc::ProgramError const &err,
                        std::string const &path);

int main(int argc, char *argv[]) {
  auto options = parse_cli(argc, argv);

  return std::visit(
      overload{[&](RunOptions const &opts) { return run(opts); },
               [&](TypeOptions const &opts) { return type(opts); },
               [&](Error const &opts) {
                 std::cerr << opts.msg << std::endl;
                 return EXIT_FAILURE;
               }},
      options);
}

int run(RunOptions const &opts) {
  std::ifstream file(opts.program);
  if (!file.is_open()) {
    std::cerr << "Error opening file: " << opts.program << std::endl;
    return EXIT_FAILURE;
  }

  std::string code((std::istreambuf_iterator<char>(file)),
                   std::istreambuf_iterator<char>());

  auto cont = [&](std::istream &sin) {
    try {
      auto prog = microc::parse_program(code);
      auto analysis = microc::semantic_analysis(*prog);
      auto io = microc::IO{std::cout, sin, opts.ascii};
      auto res = microc::interpret(*prog, opts.args, io);

      if (opts.output_retval) {
        std::cout << res << std::endl;

        return EXIT_SUCCESS;
      } else {
        std::cout.flush();
        return res;
      }
    } catch (microc::SemanticErrors const &e) {
      for (auto const &err : e.errors) {
        print_error(err, opts.program);
      }
    } catch (microc::ProgramError const &e) {
      print_error(e, opts.program);
    } catch (std::exception const &e) {
      std::cerr << opts.program << ": unexpected error: " << e.what()
                << std::endl;
    }

    return EXIT_FAILURE;
  };

  if (opts.input_file) {
    auto sin = std::ifstream(*opts.input_file);
    return cont(sin);
  } else if (opts.input) {
    auto sin = std::istringstream(*opts.input);
    return cont(sin);
  } else {
    return cont(std::cin);
  }
}

int type([[maybe_unused]] TypeOptions const &opts) {
  std::cerr << "Not implemented" << std::endl;
  return EXIT_FAILURE;
}

Options parse_cli(int argc, char *argv[]) {
  argparse::ArgumentParser uc{"microc"};

  argparse::ArgumentParser cmd_run{"run"};

  // clang-format off
  cmd_run.add_description("Run uc program");
  cmd_run.add_argument("--ascii")
      .default_value(false)
      .implicit_value(true)
      .help("Convert input/output ASCII");
  cmd_run.add_argument("--output-retval")
      .default_value(false)
      .implicit_value(true)
      .help("Output return value from main and return 0");
  cmd_run.add_argument("--input-file")
      .nargs(1)
      .metavar("FILE")
      .help("Input from file");
  cmd_run.add_argument("--input")
      .nargs(1)
      .metavar("INTS")
      .help("Input from command line");
  cmd_run.add_argument("program")
      .help("Program to run");
  cmd_run.add_argument("args")
      .nargs(argparse::nargs_pattern::any)
      .scan<'i', i32>()
      .help("Args to main function");
  // clang-format on

  uc.add_subparser(cmd_run);

  argparse::ArgumentParser cmd_type{"type"};

  // clang-format off
  cmd_type.add_description("Type uc program");
  cmd_type.add_argument("program")
      .help("Program to type");
  // clang-format on

  uc.add_subparser(cmd_type);

  try {
    uc.parse_args(argc, argv);

    if (uc.is_subcommand_used(cmd_run)) {
      return RunOptions{
          .ascii = cmd_run.get<bool>("--ascii"),
          .output_retval = cmd_run.get<bool>("--output-retval"),
          .input_file = cmd_run.present<std::string>("--input-file"),
          .input = cmd_run.present<std::string>("--input"),
          .program = cmd_run.get<std::string>("program"),
          .args = cmd_run.get<std::vector<i32>>("args"),
      };
    } else if (uc.is_subcommand_used(cmd_type)) {
      return TypeOptions{
          .program = cmd_type.get<std::string>("program"),
      };
    } else {
      return Error{
          "Missing command",
      };
    }
  } catch (std::exception const &e) {
    return Error{
        e.what(),
    };
  }
}

static std::string read_line(std::string const &path, size_t n) {
  std::ifstream fileStream(path);
  std::string line;

  size_t i = 0;

  while (std::getline(fileStream, line)) {
    if (++i == n) {
      return line;
    }
  }

  throw std::runtime_error("Line not found");
}

static void print_error(microc::ProgramError const &err,
                        std::string const &path) {
  std::cerr << path << ":" << err.loc << ": " << err.kind << ": " << err.msg
            << std::endl;
  if (err.loc.line() > 0) {
    auto const &line = read_line(path, err.loc.line());
    std::cerr << "  " << line << std::endl;
    std::cerr << "  " << std::string(err.loc.col() - 1, ' ') << "^" << std::endl
              << std::endl;
  }
}
