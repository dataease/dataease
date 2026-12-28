"""Compile production threshold rendering and exercise synthetic charts without sending notifications."""
import os
from pathlib import Path
import subprocess  # nosec B404 - invokes local build tools with argument lists and no shell.
import tempfile

root = Path(__file__).resolve().parents[2]
backend = root / 'core/core-backend'
with tempfile.TemporaryDirectory(prefix='threshold-template-') as output:
    dependencies = Path(output) / 'classpath'
    subprocess.run(['mvn', '-o', '-q', '-f', str(backend / 'pom.xml'),  # nosec B603 - fixed local build command.
                    'dependency:build-classpath', f'-Dmdep.outputFile={dependencies}'], check=True)
    classpath = os.pathsep.join([str(backend / 'target/classes'), dependencies.read_text().strip()])
    subprocess.run(['javac', '-proc:none', '-cp', classpath, '-d', output,  # nosec B603 - local source/dependencies only.
                    str(backend / 'src/main/java/io/dataease/chart/manage/ChartViewThresholdManage.java'),
                    str(backend / 'src/test/java/io/dataease/chart/manage/ThresholdTemplateRegression.java')],
                   check=True)
    result = subprocess.run(['java', '-cp', output + os.pathsep + classpath,  # nosec B603 - fixed regression entry point.
                             'io.dataease.chart.manage.ThresholdTemplateRegression'])
    raise SystemExit(result.returncode)
