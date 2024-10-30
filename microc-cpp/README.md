# microc-cpp

A C++ template for the [μC language](https://courses.fit.cvut.cz/NI-APR/microc.html) used in the [NI-APR](https://courses.fit.cvut.cz/NI-APR/) course.

## Requirements

- C++20 compatible compiler
- cmake >= 3.5
- GNU make
- Ninja (optional)

To make it easier to hack, we provide a [devcontainer](https://code.visualstudio.com/docs/devcontainers/containers) that should have all the necessary dependencies.
You can use it directly from vscode or intellij, or from command line using either [devcontainer-cli](https://github.com/devcontainers/cli) or [devpod](https://devpod.sh/).


## Building (automatic)

You can build the project using the provided Makefile:

```sh
make
```

## Building (manual)

1. Setup the build directory:

```sh
cmake -DCMAKE_BUILD_TYPE=Debug -B build/debug -G Ninja .
```

2. Build the project:

```sh
ninja -C build/debug
```

3. Run the tests:

```sh
cd build/debug && ctest --output-on-failure
```

## Testing

You can run the unit tests and integration tests using the provided Makefile:

```sh
make test
make itest
```

Manually:

```sh
../tests/test.sh --uc build/debug/microc
```

(It might be a good idea to use release build for the integration tests.)
