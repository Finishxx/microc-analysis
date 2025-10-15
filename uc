#!/bin/bash

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" > /dev/null && pwd)"
JAR_PATH="$SCRIPT_DIR/target/scala-3.5.2/microc.jar"

if [ ! -f "$JAR_PATH" ]; then
  echo "$JAR_PATH: does not exist, build the project first using 'sbt assembly'"
  exit 255
fi

java -cp "$JAR_PATH" "microc.cli.Main" "$@"
