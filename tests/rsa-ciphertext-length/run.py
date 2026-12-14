"""Compile the production RSA utility and check historical keys without services."""
import os
from pathlib import Path
import subprocess
import tempfile

root = Path(__file__).resolve().parents[2]
common = root / 'sdk/common'
with tempfile.TemporaryDirectory(prefix='rsa-ciphertext-length-') as output:
    dependencies = Path(output) / 'classpath'
    subprocess.run(['mvn', '-o', '-q', '-f', str(common / 'pom.xml'),
                    'dependency:build-classpath', f'-Dmdep.outputFile={dependencies}'], check=True)
    classpath = os.pathsep.join([str(common / 'target/classes'), dependencies.read_text().strip()])
    subprocess.run(['javac', '-proc:none', '-cp', classpath, '-d', output,
                    str(common / 'src/main/java/io/dataease/utils/RsaUtils.java'),
                    str(Path(__file__).with_name('Regression.java'))], check=True)
    result = subprocess.run(['java', '-cp', output + os.pathsep + classpath, 'Regression'],
                            capture_output=True, text=True)
    if result.returncode:
        raise SystemExit(result.stdout + result.stderr)
    print(result.stdout.strip().splitlines()[-1])
