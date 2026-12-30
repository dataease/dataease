#!/usr/bin/env bash
# 多表批量换表失败补偿回归。见 README.md。
set -euo pipefail
cd "$(dirname "$0")/../../../../../.."

mvn -N install -q
mvn -f sdk/pom.xml install -DskipTests -q
mvn -f core/core-backend/pom.xml compile -DskipTests -Dmaven.antrun.skip=true -q
mvn -f core/core-backend/pom.xml dependency:build-classpath -Pdesktop \
  -Dmdep.outputFile=/tmp/de-switch-tables-cp.txt -DincludeScope=test -q

CP="$(cat /tmp/de-switch-tables-cp.txt):core/core-backend/target/classes"
for d in $(find sdk -path '*/target/classes' -type d | sort); do
  CP="$CP:$d"
done

SWITCH_TEST_CLASSES=$(mktemp -d)
trap 'rm -rf "$SWITCH_TEST_CLASSES"' EXIT

javac -proc:none -encoding UTF-8 -cp "$CP" -d "$SWITCH_TEST_CLASSES" \
  core/core-backend/src/test/java/io/dataease/datasource/manage/SwitchTablesCompensationRegression.java

java -cp "$SWITCH_TEST_CLASSES:$CP" \
  io.dataease.datasource.manage.SwitchTablesCompensationRegression
