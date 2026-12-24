#!/usr/bin/env bash
# 自定义 SQL Schema 回归。见 README.md。
set -euo pipefail
cd "$(dirname "$0")/../../../../../.."

NVARCHAR_TEST_CLASSES=$(mktemp -d)
trap 'rm -rf "$NVARCHAR_TEST_CLASSES"' EXIT

mvn -N install -q
mvn -f sdk/pom.xml install -DskipTests -q
mvn -f core/core-backend/pom.xml compile -Pstandalone -DskipTests -Dmaven.antrun.skip=true -q
mvn -f core/core-backend/pom.xml dependency:build-classpath -Pstandalone \
  -Dmdep.outputFile="$NVARCHAR_TEST_CLASSES/classpath.txt" -DincludeScope=test -q

CP="$(cat "$NVARCHAR_TEST_CLASSES/classpath.txt"):core/core-backend/target/classes"
for d in $(find sdk -path '*/target/classes' -type d | sort); do
  CP="$CP:$d"
done

javac -proc:none -encoding UTF-8 -cp "$CP" -d "$NVARCHAR_TEST_CLASSES" \
  core/core-backend/src/test/java/io/dataease/dataset/utils/SqlUtilsNvarcharMaskRegression.java

java -cp "$NVARCHAR_TEST_CLASSES:$CP" \
  io.dataease.dataset.utils.SqlUtilsNvarcharMaskRegression
