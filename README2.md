# μC

A Scala template for the [μC language](https://courses.fit.cvut.cz/NI-APR/microc.html) used in the [NI-APR](https://courses.fit.cvut.cz/NI-APR/) course.

## Requirements

- OpenJDK 17 (please check `java -version`)
- Scala 3.5.2
- SBT 1.9.9
- GNU make if you want to use the provided Makefile

To make it easier to hack, we provide a [devcontainer](https://code.visualstudio.com/docs/devcontainers/containers) that should have all the necessary dependencies.
You can use it directly from vscode or intellij, or from command line using either [devcontainer-cli](https://github.com/devcontainers/cli) or [devpod](https://devpod.sh/).

Note that for intellij you need to manually install
the Scala plugin (Settings -> Plugins (Host)).

## Building

The following will produce a fat JAR that includes all the code and dependencies.

```sh
make       # or sbt assembly
```

After you have the fat jar, you can use the provided `uc` script to run microc.

## Testing

You can run the unit tests and integration tests using the provided Makefile:

```sh
make test  # or sbt test -- runs the unit tests
make itest #             -- runs the integration tests
```
