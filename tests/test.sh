#!/bin/bash

CURRENT_DIR="$(pwd)"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" >/dev/null && pwd)"
cd "$SCRIPT_DIR"

BASE_DIR=".."
SUITES_DIR="$BASE_DIR/tests/suites"
ACTUALS_DIR="$BASE_DIR/tests/actual"
EXPECTED_DIR="$BASE_DIR/tests/expected"
RESOURCES_DIR="$BASE_DIR/tests/resources"
BOOTSTRAP=0
FILTER=""
DIFF=diff

if [ -t 1 ]; then
	if command -v delta >/dev/null; then
		DIFF="delta -s --word-diff-regex='.'"
	fi
fi

[[ -d "$ACTUALS_DIR" ]] || mkdir -p "$ACTUALS_DIR"
[[ $BOOTSTRAP -eq 1 && ! -d "$ACTUALS_DIR" ]] && mkdir -p "$ACTUALS_DIR"

FAILED=0
OK=0
SKIP=0

check() {
	local name="$1"
	local actual="$2"
	local expected="$3"

	if [[ $BOOTSTRAP -eq 1 ]]; then
		echo "Bootstrapping $name in $expected"
		[[ -d $(dirname $expected) ]] || mkdir -p $(dirname $expected)
		cp $actual $expected
	fi

	failed=""

	if [[ ! -f "$expected" ]]; then
		echo "** MISSING: $name no expected file: $expected"
		touch $expected
		failed=1
		$DIFF "$actual" /dev/null
	else
		diff=$(diff "$actual" "$expected")

		if [[ -n "$diff" ]]; then
			echo "** FAILED: $name"
			$DIFF "$actual" "$expected"
			failed=1
		fi
	fi

	if [[ -n "$failed" ]]; then
		echo
		while true; do
			read -sn1 -p "Action: (a) accept, (r) reject, (s) skip, (q) quit" ans
			echo
			case "$ans" in
			a)
				echo "Updating '$expected' with '$actual'"
				cp $actual $expected
				break
				;;
			r)
				FAILED=$((FAILED + 1))
				break
				;;
			s)
				SKIP=$((SKIP + 1))
				break
				;;
			q)
				exit 1
				;;
			*)
				continue
				;;
			esac
		done
	else
		echo "** OK: $action $name"
		OK=$((OK + 1))
	fi
}

do_test() {
	local name=$1
	shift
	local params=$@
	local actual="$ACTUALS_DIR/$name.out"
	local expected="$EXPECTED_DIR/$name.out"

	if [[ -n "$FILTER" && ! "$name" =~ $FILTER ]]; then
		echo "** SKIP: $name"
		SKIP=$((SKIP + 1))
		return 0
	fi

	[[ -d $(dirname $actual) ]] || mkdir -p $(dirname $actual)

	local cmd="$UC $params"

	echo "---" >$actual
	echo "uc $params" >>$actual
	echo "---" >>$actual
	$cmd >>"$actual" 2>&1
	status=$?

	if [[ $status -eq 255 ]]; then
		echo "The uc command does not seem to work (error: 255)"
		rm $actual
		exit 255
	fi

	echo -e "\nexit: $status" >>"$actual"

	check "$name" "$actual" "$expected"
}

test_file() {
	local file=$1
	local name=$1
	shift
	local name=${name#$SUITES_DIR/}

	do_test $name $@ $file
}

suite_run() {
	for f in $(find "$SUITES_DIR/run" -regex '.*/[0-9]+.*uc$' | sort); do
		test_file "$f" run --output-retval
	done

	do_test "run/cli-test-1" run "$SUITES_DIR/run/cli-test-1.uc" 22 20
	do_test "run/cli-test-1-retval" run "$SUITES_DIR/run/cli-test-1.uc" --output-retval 22 20
	do_test "run/cli-test-2" run "$SUITES_DIR/run/cli-test-2.uc" --input 41
	do_test "run/cli-test-2-ascii" run "$SUITES_DIR/run/cli-test-2.uc" --input 41 --ascii

	test_file "$SUITES_DIR/run/record-1.uc" run
	test_file "$SUITES_DIR/run/helloworld.uc" run --ascii
	test_file "$SUITES_DIR/run/record-1.uc" run
	test_file "$SUITES_DIR/run/record-2.uc" run
	test_file "$SUITES_DIR/run/record-3.uc" run
	test_file "$SUITES_DIR/run/record-4.uc" run
	test_file "$SUITES_DIR/run/err-cmpfunc-1.uc" run
	test_file "$SUITES_DIR/run/err-cmpfunc-2.uc" run
	test_file "$SUITES_DIR/run/err-doubledecl-1.uc" run
	test_file "$SUITES_DIR/run/err-doubledecl-2.uc" run
	test_file "$SUITES_DIR/run/err-doubledecl-3.uc" run
	test_file "$SUITES_DIR/run/err-funass-1.uc" run
	test_file "$SUITES_DIR/run/err-funass-2.uc" run
	test_file "$SUITES_DIR/run/err-funass-3.uc" run
	test_file "$SUITES_DIR/run/err-notdecl.uc" run
	test_file "$SUITES_DIR/run/err-notlocal-1.uc" run
	test_file "$SUITES_DIR/run/err-notlocal-2.uc" run
	test_file "$SUITES_DIR/run/err-record-1.uc" run
	test_file "$SUITES_DIR/run/err-record-2.uc" run

	do_test "run/fac-iter-5" run "$SUITES_DIR/run/fac-iter.uc" --input 5
	do_test "run/fac-rec-5" run "$SUITES_DIR/run/fac-rec.uc" --input 5
	do_test "run/fac-iter-42" run "$SUITES_DIR/run/fib-iter.uc" --input 42
	do_test "run/fac-rec-42" run "$SUITES_DIR/run/fib-rec.uc" --input 42
	do_test "run/fib-rec-slow-10" run "$SUITES_DIR/run/fib-rec-slow.uc" --input 10
	do_test "run/bf-helloworld" run "$SUITES_DIR/run/bf.uc" --input-file "$RESOURCES_DIR/helloworld.bf" --ascii
	do_test "run/bf-sierpinski" run "$SUITES_DIR/run/bf.uc" --input-file "$RESOURCES_DIR/sierpinski.bf" --ascii
}

suite_type() {
	for f in $(find "$SUITES_DIR/type" -regex '.*\.uc$' | sort); do
		test_file "$f" type
	done
}

suite_pointsto() {
	for f in $(find "$SUITES_DIR/pointsto" -name 'test-*.uc' | sort); do
		do_test "pointsto/$(basename $f)-andersen" pointsto --andersen "$f"
		do_test "pointsto/$(basename $f)-steensgaard" pointsto --steensgaard "$f"
	done
}

suite() {
	case "$1" in
	all)
		suite_run
		suite_type
		suite_pointsto
		;;
	run)
		suite_run
		;;
	type)
		suite_type
		;;
	pointsto)
		suite_pointsto
		;;
	*)
		echo "Unknown suite"
		exit 1
		;;
	esac

	echo "-----"
	echo "OK: $OK, FAILED: $FAILED, SKIP: $SKIP"

	if [[ $FAILED -eq 0 ]]; then
		exit 0
	else
		exit 1
	fi
}

usage() {
	cat <<EOF
usage: $0 [options]

Options:
  -h | -help        Show this help
  --bootstrap       Bootstrap the output
  --debug           Enable test harness debugging
  --filter REGEX    Only test cases that matches REGEX
  --uc PATH         Which microc binary to use
  --suite NAME      Which suite to run (required)
EOF
}

DEBUG=""

AVAILABLE_SUITES="(available: run, type, pointsto or all which will execute all available tests)"

while (("$#")); do
	case "$1" in
	-h | --help)
		usage
		exit 0
		;;
	--bootstrap)
		BOOTSTRAP=1
		shift
		;;
	--debug)
		DEBUG=1
		shift
		;;
	--uc)
		UC="$2"
		if [[ -z "$UC" ]]; then
			echo "Missing uc executable"
			exit 1
		fi
		shift 2
		;;
	--filter)
		FILTER="$2"
		if [[ -z "$FILTER" ]]; then
			echo "Missing filter"
			exit 1
		fi
		shift 2
		;;
	--suite)
		SUITE="$2"
		if [[ -z "$SUITE" ]]; then
			echo "Missing suite name $AVAILABLE_SUITES"
			exit 1
		fi
		shift 2
		;;
	*)
		echo "Unknown option $1"
		exit 1
		;;
	esac
done

[[ -n "$DEBUG" ]] && set -x

if [[ -z "$UC" ]]; then
	echo "Missing path to uc executable, provide using --uc or using UC environment variable"
	exit 1
fi

if [[ -z "$SUITE" ]]; then
	echo "Missing --suite option $AVAILABLE_SUITES"
	exit 1
fi

if [[ "$UC" != /* ]]; then
	UC="$CURRENT_DIR/$UC"
fi

# how one will work on linux/osx
UC=$(readlink -f "$UC" || realpath "$UC")

if [[ ! -f "$UC" || ! -x "$UC" ]]; then
	echo "$UC: not a valid executable"
	exit 1
fi

echo "Using uc: $UC"

suite "$SUITE"
