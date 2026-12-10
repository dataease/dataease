"""Run the core move writer on an isolated H2 database with the workspace's local build dependencies."""
from pathlib import Path
import argparse
import subprocess
import tempfile
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument('--resource-operations-only', action='store_true',
                    help='Run resource operations without the separate legacy Excel duplicate-key import fixture')
args = parser.parse_args()
root = Path(__file__).resolve().parents[3]
m2 = Path.home() / '.m2/repository'
java = Path.home() / '.sdkman/candidates/java/current/bin'
with tempfile.TemporaryDirectory(prefix='core-business-move-') as directory:
    dest = Path(directory)
    cp = [dest, root / 'core/core-backend/target/classes', *(root / 'sdk').glob('**/target/classes')]
    local = {jar.name: jar for jar in m2.rglob('*.jar')}
    with zipfile.ZipFile(root / 'core/core-backend/target/CoreApplication.jar') as boot:
        for name in boot.namelist():
            if name.startswith('BOOT-INF/lib/') and name.endswith('.jar'):
                jar = local.get(Path(name).name)
                if jar is None:
                    jar = dest / Path(name).name
                    jar.write_bytes(boot.read(name))
                cp.append(jar)
    cp.append(m2 / 'com/h2database/h2/2.3.232/h2-2.3.232.jar')
    mockito = m2 / 'org/mockito/mockito-core/5.17.0/mockito-core-5.17.0.jar'
    cp[1:1] = [mockito, *m2.glob('net/bytebuddy/*/1.17.8/*.jar'), *m2.glob('org/objenesis/objenesis/3.3/*.jar')]
    sources = [
        root / 'sdk/api/api-permissions/src/main/java/io/dataease/api/permissions/auth/api/InteractiveAuthApi.java',
        *(root / 'sdk/common/src/main/java/io/dataease/resource/move').glob('*.java'),
        root / 'sdk/api/api-base/src/main/java/io/dataease/api/visualization/request/DataVisualizationBaseRequest.java',
        root / 'core/core-backend/src/main/java/io/dataease/resource/CoreResourceMoveStore.java',
        root / 'core/core-backend/src/main/java/io/dataease/visualization/server/DataVisualizationServer.java',
        root / 'core/core-backend/src/main/java/io/dataease/visualization/manage/CoreVisualizationManage.java',
        root / 'core/core-backend/src/main/java/io/dataease/visualization/manage/VisualizationDraftManage.java',
        root / 'sdk/common/src/main/java/io/dataease/resource/ConsistentResourcePermissionRead.java',
        root / 'sdk/common/src/main/java/io/dataease/resource/DatabaseResourceMoveGuard.java',
        root / 'sdk/common/src/main/java/io/dataease/initSql/SqlIndexSupport.java',
        root / 'core/core-backend/src/main/java/io/dataease/listener/sql/ResourceMoveGuardInit.java',
        root / 'tests/resource-move/GuardRegression.java',
        root / 'tests/resource-move/ConcurrentMoveRegression.java',
        root / 'core/core-backend/src/main/java/io/dataease/resource/LocalResourceMoveCoordinator.java',
        Path(__file__).with_name('CoreBusinessMoveRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceServer.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSaveOrchestrator.java',
        root / 'sdk/api/api-base/src/main/java/io/dataease/api/ds/vo/BusiCreateFolderRequest.java',
        *[root / ('sdk/api/api-base/src/main/java/io/dataease/api/ds/vo/' + name + '.java')
          for name in ('RemoteExcelRequest', 'ExcelSheetAppendPreview', 'ExcelSheetAppendConfirm')],
        Path(__file__).with_name('CanvasFilingRegression.java'),
        Path(__file__).with_name('CanvasNameAdmissionRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/config/JpaUpdateNonNullAspect.java',
        Path(__file__).with_name('CanvasCopyTransactionRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/config/MaterialInheritanceAspect.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/manage/DataSourceManage.java',
        Path(__file__).with_name('DatasourceDeletionRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/NormalDbWriteStrategy.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/provider/CalciteProvider.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/dao/auto/repository/CoreDatasourceSaveExecutionRepository.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/DatasourceCreateReceipt.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/DatasourceWriteStrategy.java',
        Path(__file__).with_name('DatasourceCreationRegression.java'),
        Path(__file__).with_name('ExcelDuplicateKeyRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/datasource/manage/DatasourceSyncManage.java',
        root / 'core/core-backend/src/main/java/io/dataease/job/schedule/ExtractDataJob.java',
        root / 'core/core-backend/src/main/java/io/dataease/job/schedule/ScheduleManager.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/server/DatasourceTaskServer.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/ApiWriteStrategy.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/ExcelWriteStrategy.java',
        root / 'core/core-backend/src/main/java/io/dataease/datasource/strategy/ExcelRemoteWriteStrategy.java',
        Path(__file__).with_name('DatasourceOwnedEffectsTest.java'),
        Path(__file__).with_name('DatasourceUpdateRegression.java'),
    ]
    lombok = m2 / 'org/projectlombok/lombok/1.18.46/lombok-1.18.46.jar'
    classpath = ':'.join(map(str, cp))
    subprocess.run([java / 'javac', '-parameters', '-sourcepath', '', '-cp', classpath,
                    '-processorpath', lombok, '-d', dest, *sources], check=True)
    subprocess.run([java / 'java', '-cp', classpath, 'CoreBusinessMoveRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'CanvasNameAdmissionRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'CanvasFilingRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'CanvasCopyTransactionRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceDeletionRegression'], check=True)
    subprocess.run([java / 'java', '-cp', classpath, 'io.dataease.resource.GuardRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'io.dataease.resource.ConcurrentMoveRegression'], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceUpdateRegression',
                    *(['--resource-operations-only'] if args.resource_operations_only else [])], check=True)
    subprocess.run([java / 'java', '-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceOwnedEffectsTest'], check=True)
