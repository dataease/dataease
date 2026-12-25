"""Run the core move writer on an isolated H2 database with the workspace's local build dependencies."""
from pathlib import Path
import argparse
import os
import shutil
import subprocess
import tempfile
import zipfile

parser = argparse.ArgumentParser()
parser.add_argument('--resource-operations-only', action='store_true',
                    help='Run resource operations without the separate legacy Excel duplicate-key import fixture')
parser.add_argument('--core-move-only', action='store_true',
                    help='Run the core move writer and transaction regressions on isolated H2')
parser.add_argument('--canvas-copy-only', action='store_true', help='Run the isolated canvas copy regressions')
args = parser.parse_args()
root = Path(__file__).resolve().parents[3]
m2 = Path.home() / '.m2/repository'
java = Path.home() / '.sdkman/candidates/java/current/bin'
if not (java / 'javac').exists():
    java = Path(shutil.which('javac')).parent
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
    h2 = m2 / 'com/h2database/h2/2.3.232/h2-2.3.232.jar'
    if not h2.is_file():
        h2 = next((m2 / 'com/h2database/h2').glob('*/h2-*.jar'), None)
    if h2 is None:
        raise FileNotFoundError('H2 is not available in the local Maven repository')
    cp.append(h2)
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
        Path(__file__).with_name('CanvasCopyBindingsRegression.java'),
        root / 'core/core-backend/src/main/java/io/dataease/visualization/manage/VisualizationResourceStore.java',
        root / 'core/core-backend/src/main/java/io/dataease/visualization/manage/VisualizationCopyIds.java',
        root / 'core/core-backend/src/main/java/io/dataease/visualization/utils/VisualizationUtils.java',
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
    classpath = os.pathsep.join(map(str, cp))
    copy_test = 'io.dataease.visualization.manage.CanvasCopyBindingsRegression'
    if args.core_move_only:
        names = {'CoreResourceMoveStore.java', 'CoreBusinessMoveRegression.java', 'ConcurrentMoveRegression.java',
                 'LocalResourceMoveCoordinator.java', 'GuardRegression.java', 'DatabaseResourceMoveGuard.java',
                 'ResourceMoveGuardInit.java', 'SqlIndexSupport.java'}
        sources = [source for source in sources if source.name in names or source.parent.name == 'move']
    elif args.canvas_copy_only:
        names = {'DataVisualizationServer.java', 'CoreVisualizationManage.java', 'VisualizationResourceStore.java',
                 'VisualizationDraftManage.java', 'VisualizationCopyIds.java', 'VisualizationUtils.java',
                 'CanvasCopyBindingsRegression.java', 'CanvasCopyTransactionRegression.java',
                 'CanvasFilingRegression.java', 'CoreBusinessMoveRegression.java'}
        sources = [source for source in sources if source.name in names]

    def launch(tool, arguments):
        # A full Spring Boot classpath exceeds the Windows command-line size limit.
        argfile = dest / (tool + '.args')
        argfile.write_text('\n'.join('"' + str(arg).replace('\\', '/').replace('"', '\\"') + '"' for arg in arguments),
                           encoding='utf-8')
        subprocess.run([java / tool, '@' + str(argfile)], check=True)

    launch('javac', ['-encoding', 'UTF-8', '-parameters', '-sourcepath', '', '-cp', classpath,
                     '-processorpath', lombok, '-d', dest, *sources])
    if args.core_move_only:
        launch('java', ['-cp', classpath, 'CoreBusinessMoveRegression'])
        launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'io.dataease.resource.ConcurrentMoveRegression'])
        raise SystemExit(0)
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, copy_test])
    if args.canvas_copy_only:
        launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'CanvasCopyTransactionRegression'])
        raise SystemExit(0)
    launch('java', ['-cp', classpath, 'CoreBusinessMoveRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'CanvasNameAdmissionRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'CanvasFilingRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'CanvasCopyTransactionRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceDeletionRegression'])
    launch('java', ['-cp', classpath, 'io.dataease.resource.GuardRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'io.dataease.resource.ConcurrentMoveRegression'])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceUpdateRegression',
                    *(['--resource-operations-only'] if args.resource_operations_only else [])])
    launch('java', ['-javaagent:' + str(mockito), '-cp', classpath, 'DatasourceOwnedEffectsTest'])
