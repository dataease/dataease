"""Compile and run configuration serialization and security regression tests."""
import argparse, os, subprocess, tempfile
from pathlib import Path

p = argparse.ArgumentParser()
p.add_argument('--classpath-file', type=Path, required=True)
args = p.parse_args()
root = Path(__file__).resolve().parents[2]
sdk = [str(x) for x in sorted((root / 'sdk').glob('**/target/classes'))]
if any(not Path(x).is_dir() for x in sdk): raise SystemExit('Missing sdk target/classes; run mvn compile first')
entries = sdk + ([str(root / 'core/core-backend/target/classes')] if (root / 'core/core-backend/target/classes').is_dir() else []) + [args.classpath_file.read_text().strip()]
cp = os.pathsep.join(e for e in entries if e)
sp = os.pathsep.join(str(x) for x in [root / 'core/core-backend/src/main/java', root / 'core/core-backend/target/generated-sources/java'] if x.is_dir())
lombok = [e for e in cp.split(os.pathsep) if Path(e).name.startswith('lombok-') and e.endswith('.jar')]
proc = ['-proc:full', '-processorpath', os.pathsep.join(lombok)] if lombok else []
srcs = [root / s for s in [
    'sdk/common/src/main/java/io/dataease/utils/JsonUtil.java',
    'core/core-backend/src/main/java/io/dataease/datasource/security/JdbcConfigurationSupport.java',
    'core/core-backend/src/main/java/io/dataease/datasource/security/JdbcUrlSecurityPolicy.java',
    'core/core-backend/src/main/java/io/dataease/datasource/type/Mysql.java',
    'core/core-backend/src/main/java/io/dataease/datasource/type/CK.java',
    'core/core-backend/src/main/java/io/dataease/datasource/manage/EngineManage.java',
    'core/core-backend/src/main/java/io/dataease/datasource/provider/CalciteProvider.java',
    'core/core-backend/src/main/java/io/dataease/datasource/provider/EsProvider.java',
    'core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java',
    'core/core-backend/src/main/java/io/dataease/datasource/server/EngineServer.java',
]] + [Path(__file__).with_name('Regression.java')]
q = lambda s: '"' + s.replace('\\', '\\\\').replace('"', '\\"') + '"'
with tempfile.TemporaryDirectory(prefix='readable-edit-configuration-') as out:
    jf, rf = Path(out) / 'j.args', Path(out) / 'r.args'
    jf.write_text('\n'.join(q(a) for a in ['-nowarn', '-encoding', 'UTF-8', '-parameters', *proc, '-cp', cp, '-sourcepath', sp, '-d', out, *map(str, srcs)]), 'utf-8')
    subprocess.run(['javac', f'@{jf}'], check=True)
    rf.write_text('\n'.join(q(a) for a in ['-Dfile.encoding=UTF-8', '-cp', out + os.pathsep + cp, 'Regression']), 'utf-8')
    subprocess.run(['java', f'@{rf}'], check=True)
