package io.dataease.datasource.manage;
import java.util.*;
import io.dataease.api.ds.DatasourceSemanticApi.*;
import io.dataease.datasource.dao.auto.entity.*;
import io.dataease.datasource.dao.auto.repository.*;
public class SemanticRefreshRegression {
 @SuppressWarnings("unchecked") static <T> T proxy(Class<T> type, java.util.function.Function<String,Object> result) {return (T)java.lang.reflect.Proxy.newProxyInstance(type.getClassLoader(),new Class[]{type},(p,m,a)->result.apply(m.getName()));}
 public static void main(String[] args) {
  var table=new CoreDatasourceTableSemantic();table.setId(1L);table.setTableName("orders");table.setActive(true);table.setAvailable(true);table.setDescription("old");
  var field=new CoreDatasourceFieldSemantic();field.setFieldName("status");field.setTableSemantic(table);field.setBusinessName("old");field.setConfirmed(true);
  var access=new DatasourceMetadataAccess(null,null,null,null){@Override io.dataease.dao.auto.entity.CoreDatasource lock(Long id){return null;}};
  var manage=new DatasourceSemanticManage(access,null,proxy(CoreDatasourceTableSemanticRepository.class,n->Optional.of(table)),proxy(CoreDatasourceFieldSemanticRepository.class,n->n.equals("findByTableSemantic_IdAndFieldName")?Optional.of(field):List.of(field)));
  var snapshot=new TableSemantic(1L,"orders",null,null,true,null,true,false,1,0);
  var suggestion=new DatasourceSemanticManage.SemanticSuggestion("new",null,List.of(new DatasourceSemanticManage.FieldSuggestion("status","new","new description","new aliases")));
  manage.applySuggestion(1L,snapshot,suggestion,Set.of("status"));
  if(!"new".equals(table.getDescription()) || !"old".equals(field.getBusinessName()) || field.getDescription()!=null)throw new AssertionError("unconfirmed refresh / confirmed empty protection");
  table.setConfirmed(true);table.setDescription(null);field.setConfirmed(false);
  manage.applySuggestion(1L,snapshot,suggestion,Set.of("status"));
  if(table.getDescription()!=null || !"new".equals(field.getBusinessName()) || field.isConfirmed())throw new AssertionError("confirmation gate");
  manage.saveTable(1L,new TableSemantic(1L,"orders","manual",null,true,null,true,false,1,0));
  if(!table.isConfirmed())throw new AssertionError("table save must confirm");
  manage.saveTable(1L,snapshot);
  if(!table.isConfirmed() || table.getDescription()!=null)throw new AssertionError("empty table save must confirm");
  manage.saveField(1L,new FieldSemantic("orders","status","manual",null,null,false,null,null,List.of()));
  if(!field.isConfirmed())throw new AssertionError("field save must confirm");
  manage.saveField(1L,new FieldSemantic("orders","status"," ",null,null,false,null,null,List.of()));
  if(!field.isConfirmed() || field.getDescription()!=null)throw new AssertionError("empty field save must confirm");
  manage.applySuggestion(1L,snapshot,suggestion,Set.of("status"));
  if(table.getDescription()!=null || field.getDescription()!=null || !" ".equals(field.getBusinessName()))throw new AssertionError("AI must preserve manually saved empty meanings");
  System.out.println("PASS AI refresh updates generated descriptions and preserves manually saved values, including blanks");
 }
}
