from pathlib import Path
import tempfile, zipfile, subprocess,os
r=Path(__file__).resolve().parents[2]
with tempfile.TemporaryDirectory(prefix='metadata-check-') as tmp:
 t=Path(tmp)
 with zipfile.ZipFile(r/'core/core-backend/target/CoreApplication.jar') as z:
  for n in z.namelist():
   if n.startswith(('BOOT-INF/classes/','BOOT-INF/lib/')):z.extract(n,t)
 jars=list((t/'BOOT-INF/lib').glob('*.jar'))+list((Path.home()/'.m2/repository/org/projectlombok/lombok').glob('*/*.jar'))
 jars += list((Path.home()/'.m2/repository/com/h2database/h2').glob('*/*.jar'))
 cp=os.pathsep.join(map(str,[t/'classes',t/'BOOT-INF/classes',*jars]))
 names = {"CoreDatasourceTableSemantic.java", "CoreDatasourceFieldSemantic.java", "CoreDatasourceRelation.java", "CoreDatasourceFieldSemanticRepository.java", "DatasourceSemanticManage.java", "DatasourceRelationManage.java", "DatasourceSemanticServer.java", "DatasourceRelationServer.java", "DatasourceSemanticApi.java", "DatasourceRelationApi.java", "DatasourceMetadataUpdateTimeInit.java"}
 sources = [str(p) for folder in (r/'core/core-backend/src/main/java', r/'sdk/api/api-base/src/main/java') for p in folder.rglob('*.java') if p.name in names]
 sources += [str(r/'tests/datasource-semantic-refresh/SemanticRefreshRegression.java')]
 subprocess.run(['javac','-parameters','-encoding','UTF-8','-processor','lombok.launch.AnnotationProcessorHider$AnnotationProcessor','-cp',cp,'-d',str(t/'classes'),*sources],check=True)
 subprocess.run(['java','-cp',cp,'io.dataease.datasource.manage.SemanticRefreshRegression'],check=True)
