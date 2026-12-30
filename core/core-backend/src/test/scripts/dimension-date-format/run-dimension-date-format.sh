#!/usr/bin/env bash
# 跨源日期维度格式化回归。见 README.md。
set -euo pipefail
cd "$(dirname "$0")/../../../../../.."

mvn -N install -q
mvn -f sdk/pom.xml install -DskipTests -q
mvn -f core/core-backend/pom.xml compile -DskipTests -Dmaven.antrun.skip=true -q
mvn -f core/core-backend/pom.xml dependency:build-classpath -Pdesktop \
  -Dmdep.outputFile=/tmp/de-dimension-date-cp.txt -DincludeScope=test -q

CP="$(cat /tmp/de-dimension-date-cp.txt):core/core-backend/target/classes"
for d in $(find sdk -path '*/target/classes' -type d | sort); do
  CP="$CP:$d"
done

DIM_DATE_TEST_CLASSES=$(mktemp -d)
trap 'rm -rf "$DIM_DATE_TEST_CLASSES"' EXIT

javac -proc:none -encoding UTF-8 -cp "$CP" -d "$DIM_DATE_TEST_CLASSES" \
  core/core-backend/src/test/java/io/dataease/engine/trans/Dimension2SQLObjDateRegression.java

java -cp "$DIM_DATE_TEST_CLASSES:$CP" \
  io.dataease.engine.trans.Dimension2SQLObjDateRegression
