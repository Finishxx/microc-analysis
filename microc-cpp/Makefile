BUILD_DIR ?= build

.PHONY: all
all: build

.PHONY: build
build: setup compile

.PHONY: setup
setup:
	cmake -DCMAKE_BUILD_TYPE=Debug -B $(BUILD_DIR)/debug -G Ninja .
	ln -sf $(BUILD_DIR)/debug/compile_commands.json compile_commands.json

.PHONY: compile
compile: setup
	ninja -C $(BUILD_DIR)/debug

.PHONY: clean
clean:
	rm -fr $(BUILD_DIR)

.PHONY: test
test: compile
	cd $(BUILD_DIR)/debug && ctest --output-on-failure

.PHONY: itest
itest: test
	../tests/test.sh --uc build/debug/microc

.PHONY: check
check:
	cppcheck --enable=all --suppress=missingIncludeSystem microc

.PHONY: release
release:
	mkdir -p $(BUILD_DIR)
	cmake -DCMAKE_BUILD_TYPE=Release -DCMAKE_EXPORT_COMPILE_COMMANDS=off -B $(BUILD_DIR)/release -G Ninja .
	ninja -C $(BUILD_DIR)/release
	ln -sf $(BUILD_DIR)/release/microc uc-release

