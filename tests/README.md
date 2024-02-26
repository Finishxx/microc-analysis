# Integration tests

A poor-man's snapshot testing framework for integration tests is prepared for you in the `tests` directory.
It is a shell script that runs your implementation with various programs and checks the output and exit code against some expected, pre-recorded values (snapshots - hence the name snapshot testing).
If the output / exit code is different it will show a diff using either `diff` or [delta](https://github.com/dandavison/delta).
The tests are divided into `suites` found under [`tests/suites`](tests/suites).
The expected outputs are in [`tests/expected`](tests/expected).

For example, the following

```sh
./tests/test.sh --uc build/debug/microc
```

will run the `build/debug/microc` all the test suites.
The path to the executable can be set either using the `--uc` option or the `UC` environment variable.

See the `./tests/test.sh --help` for more info.
