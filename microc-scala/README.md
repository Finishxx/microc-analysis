# μC

A Scala template for the [μC language](https://courses.fit.cvut.cz/NI-APR/microc.html) used in the [NI-APR](https://courses.fit.cvut.cz/NI-APR/) course.


## Requirements

- OpenJDK 17 (please check `java -version`)
- Scala 2.13.12
- SBT 1.8.2
- GNU make if you want to use the provided Makefile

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
