# NI-APR Project Template

This mono-repository contains the template for the [NI-APR](https://courses.fit.cvut.cz/NI-APR/) project.
It is a starting point for the project, providing the basic structure and testing infrastructure.

Currently, two languages are supported:

- [Scala](microc-scala/README.md)
- [C++](microc-cpp/README.md)

In the [tests](tests/README.md) you will find a simple test suite that you can use to test your implementation.

## How to use this template

1. Fork this repository
2. Clone your fork
3. Pick up the language you want to use, creating a new folder if it won't be Scala nor C++.

For each [task](https://courses.fit.cvut.cz/NI-APR/tasks/index.html):

1. Create a new branch for each task (`task-1`, `task-2`, etc.)
2. Implement the task
3. Create a merge request to the `master` branch of you own fork.
4. Let your instructor know about the merge request on Teams.

## Gitlab pipeline

Gitlab pipelines are not enabled by default as they can have some issues (timeouts, etc.).
If you want to enable them, just rename the `.gitlab-ci.yml.example` to `.gitlab-ci.yml`.

You also might to want to confgiure which template is tested (C++ or Scala). You can do it by changing the `ROOT_DIR`
variable in the root pipeline definition. You will also need to change the path in the `include` section.
