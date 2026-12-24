"""Compile and exercise the datasource edit serialisation without starting the application."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

parser = argparse.ArgumentParser()
parser.add_argument('--classpath-file', type=Path, required=True,
                    help='Test classpath produced by dependency:build-classpath')
args = parser.parse_args()

root = Path(__file__).resolve().parents[2]
entries = [str(path) for path in sorted((root / 'sdk').glob('**/target/classes'))]
entries.append(args.classpath_file.read_text().strip())
classpath = os.pathsep.join(entry for entry in entries if entry)
missing = [entry for entry in entries[:-1] if not Path(entry).is_dir()]
if missing:
    raise SystemExit('Missing prerequisite: {0}; run "mvn -B install -DskipTests" first'
                     .format(', '.join(missing)))

sources = [
    root / 'core/core-backend/src/main/java/io/dataease/datasource/security/JdbcUrlSecurityPolicy.java',
    root / 'core/core-backend/src/main/java/io/dataease/datasource/type/Mysql.java',
    Path(__file__).with_name('Regression.java'),
]
with tempfile.TemporaryDirectory(prefix='jdbc-autodeserialize-') as output:
    subprocess.run([
        'javac', '-nowarn', '-encoding', 'UTF-8', '-cp', classpath,
        '-sourcepath', str(root / 'core/core-backend/src/main/java'),
        '-d', output, *map(str, sources),
    ], check=True)
    subprocess.run([
        'java', '-Dfile.encoding=UTF-8', '-cp', output + os.pathsep + classpath, 'Regression',
    ], check=True)
