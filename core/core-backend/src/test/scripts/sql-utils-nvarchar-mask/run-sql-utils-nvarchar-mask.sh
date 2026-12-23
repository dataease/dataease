#!/usr/bin/env bash
# SQL Server N 字面量掩码回归。见 README.md。
set -euo pipefail
cd "$(dirname "$0")/../../../../../.."

mvn -N install -q
mvn -f sdk/pom.xml install -DskipTests -q
mvn -f core/core-backend/pom.xml compile -DskipTests -Dmaven.antrun.skip=true -q
mvn -f core/core-backend/pom.xml dependency:build-classpath -Pdesktop \
  -Dmdep.outputFile=/tmp/de-nvarchar-mask-cp.txt -DincludeScope=test -q

CP="$(cat /tmp/de-nvarchar-mask-cp.txt):core/core-backend/target/classes"
for d in $(find sdk -path '*/target/classes' -type d | sort); do
  CP="$CP:$d"
done

NVARCHAR_TEST_CLASSES=$(mktemp -d)
trap 'rm -rf "$NVARCHAR_TEST_CLASSES"' EXIT

javac -proc:none -encoding UTF-8 -cp "$CP" -d "$NVARCHAR_TEST_CLASSES" \
  core/core-backend/src/test/java/io/dataease/dataset/utils/SqlUtilsNvarcharMaskRegression.java

java -cp "$NVARCHAR_TEST_CLASSES:$CP" \
  io.dataease.dataset.utils.SqlUtilsNvarcharMaskRegression
