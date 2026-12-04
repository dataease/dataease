package io.dataease.dataset.manage;


import com.fasterxml.jackson.core.type.TypeReference;
import io.dataease.api.permissions.dataset.api.ColumnPermissionsApi;
import io.dataease.api.permissions.dataset.api.RowPermissionsApi;
import io.dataease.api.permissions.dataset.dto.DataSetColumnPermissionsDTO;
import io.dataease.api.permissions.dataset.dto.DataSetRowPermissionsTreeDTO;
import io.dataease.api.permissions.dataset.dto.DatasetRowPermissionsTreeRequest;
import io.dataease.api.permissions.dataset.dto.Item;
import io.dataease.api.permissions.user.vo.UserFormVO;
import io.dataease.api.permissions.variable.dto.SysVariableValueDto;
import io.dataease.api.permissions.variable.dto.SysVariableValueItem;
import io.dataease.constant.ColumnPermissionConstants;
import io.dataease.dao.auto.entity.CoreDatasetTableField;
import io.dataease.dao.auto.repo.CoreDatasetTableFieldRepository;
import io.dataease.engine.constant.ExtFieldConstant;
import io.dataease.engine.trans.WhereTree2Str;
import io.dataease.engine.utils.Utils;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.CalParam;
import io.dataease.extensions.datasource.dto.DatasetTableFieldDTO;
import io.dataease.extensions.datasource.dto.DatasourceSchemaDTO;
import io.dataease.extensions.datasource.dto.FieldGroupDTO;
import io.dataease.extensions.datasource.model.SQLMeta;
import io.dataease.extensions.view.dto.ColumnPermissionItem;
import io.dataease.extensions.view.dto.ColumnPermissions;
import io.dataease.extensions.view.dto.DatasetRowPermissionsTreeItem;
import io.dataease.extensions.view.dto.DatasetRowPermissionsTreeObj;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.BeanUtils;
import io.dataease.utils.JsonUtil;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class PermissionManage {

    private static final Pattern COPIED_FIELD_REFERENCE = Pattern.compile("^\\[(-?\\d+)]$");

    @Autowired(required = false)
    private RowPermissionsApi rowPermissionsApi;

    @Autowired(required = false)
    private ColumnPermissionsApi columnPermissionsApi = null;
    @Resource
    private CoreDatasetTableFieldRepository coreDatasetTableFieldRepository;

    private RowPermissionsApi getRowPermissionsApi() {

        return rowPermissionsApi;
    }

    private ColumnPermissionsApi getColumnPermissionsApi() {

        return columnPermissionsApi;
    }

    public List<DatasetTableFieldDTO> filterColumnPermissions(List<DatasetTableFieldDTO> fields, Map<String, ColumnPermissionItem> desensitizationList, Long datasetTableId, Long user) {
        List<DatasetTableFieldDTO> result = new ArrayList<>();

        List<ColumnPermissionItem> userColumnPermissionItems = new ArrayList<>();
        List<ColumnPermissionItem> roleColumnPermissionItems = new ArrayList<>();

        for (DataSetColumnPermissionsDTO dataSetColumnPermissionsDTO : columnPermissions(datasetTableId, user)) {
            ColumnPermissions columnPermissions = JsonUtil.parseObject(dataSetColumnPermissionsDTO.getPermissions(), ColumnPermissions.class);
            if (!columnPermissions.getEnable()) {
                continue;
            }
            if (dataSetColumnPermissionsDTO.getAuthTargetType().equalsIgnoreCase("user")) {
                userColumnPermissionItems.addAll(columnPermissions.getColumns().stream().filter(columnPermissionItem -> columnPermissionItem.getSelected()).collect(Collectors.toList()));
            }
            if (dataSetColumnPermissionsDTO.getAuthTargetType().equalsIgnoreCase("role")) {
                roleColumnPermissionItems.addAll(columnPermissions.getColumns().stream().filter(columnPermissionItem -> columnPermissionItem.getSelected()).collect(Collectors.toList()));
            }
        }

        fields.forEach(field -> {
            List<ColumnPermissionItem> fieldUserColumnPermissionItems = userColumnPermissionItems.stream().filter(columnPermissionItem -> columnPermissionItem.getId().equals(field.getId())).collect(Collectors.toList());
            List<ColumnPermissionItem> fieldRoleColumnPermissionItems = roleColumnPermissionItems.stream().filter(columnPermissionItem -> columnPermissionItem.getId().equals(field.getId())).collect(Collectors.toList());

            if (CollectionUtils.isNotEmpty(fieldUserColumnPermissionItems)) {
                if (fieldUserColumnPermissionItems.stream().map(ColumnPermissionItem::getOpt).collect(Collectors.toList()).contains(ColumnPermissionConstants.Desensitization)) {
                    desensitizationList.put(field.getDataeaseName(), fieldUserColumnPermissionItems.get(0));
                    result.add(field);
                }
                return;
            }
            if (CollectionUtils.isNotEmpty(fieldRoleColumnPermissionItems)) {
                if (fieldRoleColumnPermissionItems.stream().map(ColumnPermissionItem::getOpt).collect(Collectors.toList()).contains(ColumnPermissionConstants.Desensitization)) {
                    desensitizationList.put(field.getDataeaseName(), fieldRoleColumnPermissionItems.get(0));
                    result.add(field);
                }
                return;
            }
            result.add(field);
        });
        Map<String, DatasetTableFieldDTO> readableFields = new HashMap<>();
        result.forEach(field -> readableFields.put(String.valueOf(field.getId()), field));
        // 单字段引用副本沿来源继承权限，防止新字段 ID 绕过禁用或脱敏。
        result.removeIf(field -> !inheritCopiedFieldPermissions(field, readableFields,
                desensitizationList, new HashSet<>()));
        return result;
    }

    private boolean inheritCopiedFieldPermissions(DatasetTableFieldDTO field,
                                                  Map<String, DatasetTableFieldDTO> readableFields,
                                                  Map<String, ColumnPermissionItem> desensitizationList,
                                                  Set<Long> visiting) {
        // 普通计算字段保持既有语义；复制接口创建的字段保留数据集归属。
        if (field.getChartId() == null || field.getDatasetGroupId() == null
                || !Objects.equals(field.getExtField(), ExtFieldConstant.EXT_CALC)) {
            return true;
        }
        Matcher matcher = COPIED_FIELD_REFERENCE.matcher(StringUtils.defaultString(field.getOriginName()));
        if (!matcher.matches()) {
            return true;
        }
        if (visiting.size() >= 100 || !visiting.add(field.getId())) {
            return false;
        }
        DatasetTableFieldDTO source = readableFields.get(matcher.group(1));
        boolean readable = source != null
                && Objects.equals(source.getDatasetGroupId(), field.getDatasetGroupId())
                && (source.getChartId() == null || Objects.equals(source.getChartId(), field.getChartId()))
                && inheritCopiedFieldPermissions(source, readableFields, desensitizationList, visiting);
        visiting.remove(field.getId());
        if (!readable) {
            return false;
        }
        ColumnPermissionItem permission = desensitizationList.get(source.getDataeaseName());
        if (permission != null) {
            desensitizationList.put(field.getDataeaseName(), permission);
        }
        return true;
    }

    private List<DataSetColumnPermissionsDTO> columnPermissions(Long datasetId, Long userId) {
        if (!io.dataease.license.utils.LicenseUtil.licenseValid()) return new ArrayList<>();
        List<DataSetColumnPermissionsDTO> datasetColumnPermissions = new ArrayList<>();
        userId = userId != null ? userId : V3UserUtil.getUid();

        if (getRowPermissionsApi() == null || getColumnPermissionsApi() == null) {
            return new ArrayList<>();
        }
        if (V3UserUtil.isSysAdmin(userId)) {
            return new ArrayList<>();
        }

        DataSetColumnPermissionsDTO dataSetColumnPermissionsDTO = new DataSetColumnPermissionsDTO();
        dataSetColumnPermissionsDTO.setDatasetId(datasetId);
        dataSetColumnPermissionsDTO.setAuthTargetIds(Collections.singletonList(userId));
        dataSetColumnPermissionsDTO.setAuthTargetType("user");
        List<DataSetColumnPermissionsDTO> dataSetColumnPermissionsDTOS = getColumnPermissionsApi().list(dataSetColumnPermissionsDTO);
        if (dataSetColumnPermissionsDTOS != null && CollectionUtils.isNotEmpty(dataSetColumnPermissionsDTOS)) {
            datasetColumnPermissions.addAll(dataSetColumnPermissionsDTOS);
        }

        List<Long> roleIds = getRowPermissionsApi().getUserById(userId).getRoleIds().stream().map(x -> Long.valueOf(x)).collect(Collectors.toList());
        if (CollectionUtils.isNotEmpty(roleIds)) {
            List<Item> items = (List<Item>) getRowPermissionsApi().authObjs(datasetId, "role");
            roleIds = roleIds.stream().filter(id -> {
                return items.stream().map(Item::getId).collect(Collectors.toList()).contains(id);
            }).collect(Collectors.toList());
            if (CollectionUtils.isNotEmpty(roleIds)) {
                dataSetColumnPermissionsDTO.setAuthTargetIds(roleIds);
                dataSetColumnPermissionsDTO.setAuthTargetType("role");
                List<DataSetColumnPermissionsDTO> roleColumnPermissionsDTOS = new ArrayList<>();
                for (DataSetColumnPermissionsDTO columnPermissionsDTO : getColumnPermissionsApi().list(dataSetColumnPermissionsDTO)) {
                    TypeReference<List<Long>> listTypeReference = new TypeReference<List<Long>>() {
                    };
                    List<Long> userIdList = JsonUtil.parseList(columnPermissionsDTO.getWhiteListUser(), listTypeReference);
                    if (CollectionUtils.isEmpty(userIdList) || !userIdList.contains(userId)) {
                        roleColumnPermissionsDTOS.add(columnPermissionsDTO);
                    }
                }
                datasetColumnPermissions.addAll(roleColumnPermissionsDTOS);
            }
        }
        return datasetColumnPermissions;
    }

    public List<DataSetRowPermissionsTreeDTO> getRowPermissionsTree(Long datasetId, Long user) {
        // 获取当前数据集下，当前用户、角色、组织所有的行权限（非白名单，非禁用）
        List<DataSetRowPermissionsTreeDTO> records = rowPermissionsTree(datasetId, user);
        // 构建权限tree中的field，如果field不存在，置为null
        for (DataSetRowPermissionsTreeDTO record : records) {
            getField(record.getTree());
        }
        return records;
    }

    public void applyRowPermissions(SQLMeta sqlMeta, Long datasetId, List<DatasetTableFieldDTO> fields, boolean crossDs, Map<Long, DatasourceSchemaDTO> dsMap, PluginManageApi pluginManage) {
        // 扩展查询复用当前用户的行权限，全量字段用于解析权限中的计算字段。
        List<DataSetRowPermissionsTreeDTO> rowPermissionsTree = getRowPermissionsTree(datasetId, null);
        WhereTree2Str.transFilterTrees(sqlMeta, rowPermissionsTree, fields, crossDs, dsMap, Utils.getParams(fields), null, pluginManage);
    }

    public List<DataSetRowPermissionsTreeDTO> getRowPermissionsTreeByRoles(Long datasetId, List<Long> roleIds) {
        if (!io.dataease.license.utils.LicenseUtil.licenseValid()) return new ArrayList<>();
        // 按角色获取行权限（代理管理员场景：仅代理组织的内置管理员角色，用户个人不参与匹配，不查 sysParams 级）
        List<DataSetRowPermissionsTreeDTO> records = new ArrayList<>();
        DatasetRowPermissionsTreeRequest dataSetRowPermissionsDTO = new DatasetRowPermissionsTreeRequest();
        dataSetRowPermissionsDTO.setDatasetId(datasetId);
        dataSetRowPermissionsDTO.setEnable(true);

        if (CollectionUtils.isNotEmpty(roleIds)) {
            dataSetRowPermissionsDTO.setAuthTargetIds(roleIds);
            dataSetRowPermissionsDTO.setAuthTargetType("role");
            records.addAll(getRowPermissionsApi().list(dataSetRowPermissionsDTO));
        }

        // 白名单过滤：仅按角色白名单剔除（不按用户、部门）
        List<DataSetRowPermissionsTreeDTO> result = new ArrayList<>();
        TypeReference<List<Long>> listTypeReference = new TypeReference<>() {
        };
        for (DataSetRowPermissionsTreeDTO record : records) {
            List<Long> roleIdList = JsonUtil.parseList(record.getWhiteListRole(), listTypeReference);
            if (CollectionUtils.isNotEmpty(roleIds) && CollectionUtils.isNotEmpty(roleIdList) && CollectionUtils.isNotEmpty(intersectionForList(roleIds, roleIdList))) {
                continue;
            }
            getField(record.getTree());
            result.add(record);
        }
        return result;
    }

    private List<DataSetRowPermissionsTreeDTO> rowPermissionsTree(Long datasetId, Long userId) {
        if (!io.dataease.license.utils.LicenseUtil.licenseValid()) return new ArrayList<>();
        List<DataSetRowPermissionsTreeDTO> datasetRowPermissions = new ArrayList<>();
        userId = userId != null ? userId : V3UserUtil.getUid();

        if (V3UserUtil.isSysAdmin(userId)) {
            return datasetRowPermissions;
        }
        UserFormVO userEntity = getRowPermissionsApi().getUserById(userId);
        List<Long> roleIds = userEntity.getRoleIds().stream().map(x -> Long.valueOf(x)).collect(Collectors.toList());
        DatasetRowPermissionsTreeRequest dataSetRowPermissionsDTO = new DatasetRowPermissionsTreeRequest();
        dataSetRowPermissionsDTO.setDatasetId(datasetId);
        dataSetRowPermissionsDTO.setEnable(true);

        if (ObjectUtils.isNotEmpty(userId)) {
            dataSetRowPermissionsDTO.setAuthTargetIds(Collections.singletonList(userId));
            dataSetRowPermissionsDTO.setAuthTargetType("user");
            datasetRowPermissions.addAll(getRowPermissionsApi().list(dataSetRowPermissionsDTO));
        }

        if (ObjectUtils.isNotEmpty(roleIds)) {
            dataSetRowPermissionsDTO.setAuthTargetIds(roleIds);
            dataSetRowPermissionsDTO.setAuthTargetType("role");
            datasetRowPermissions.addAll(getRowPermissionsApi().list(dataSetRowPermissionsDTO));
        }

        dataSetRowPermissionsDTO.setAuthTargetIds(null);
        dataSetRowPermissionsDTO.setAuthTargetType("sysParams");
        datasetRowPermissions.addAll(getRowPermissionsApi().list(dataSetRowPermissionsDTO));

        // 若当前用户是白名单中的，则忽略permission tree
        // 若当前规则是系统变量，则替换变量
        List<DataSetRowPermissionsTreeDTO> result = new ArrayList<>();
        TypeReference<List<Long>> listTypeReference = new TypeReference<List<Long>>() {
        };
        for (DataSetRowPermissionsTreeDTO record : datasetRowPermissions) {
            List<Long> userIdList = JsonUtil.parseList(record.getWhiteListUser(), listTypeReference);
            List<Long> roleIdList = JsonUtil.parseList(record.getWhiteListRole(), listTypeReference);
            List<Long> deptIdList = JsonUtil.parseList(record.getWhiteListDept(), listTypeReference);
            if (ObjectUtils.isNotEmpty(userId) && ObjectUtils.isNotEmpty(userIdList) && userIdList.contains(userId)) {
                continue;
            }
            if (ObjectUtils.isNotEmpty(roleIds) && ObjectUtils.isNotEmpty(roleIdList) && ObjectUtils.isNotEmpty(intersectionForList(roleIds, roleIdList))) {
                continue;
            }
            // 替换系统变量
            if (StringUtils.equalsIgnoreCase(record.getAuthTargetType(), "sysParams")) {
                DatasetRowPermissionsTreeObj tree = JsonUtil.parseObject(record.getExpressionTree(), DatasetRowPermissionsTreeObj.class);
                replaceSysVariables(tree, userEntity);
                record.setTree(tree);
            }
            result.add(record);
        }
        return result;
    }

    private void replaceSysVariables(DatasetRowPermissionsTreeObj tree, UserFormVO userEntity) {
        if (ObjectUtils.isEmpty(tree) || CollectionUtils.isEmpty(tree.getItems())) {
            return;
        }
        List<DatasetRowPermissionsTreeItem> items = new ArrayList<>();
        for (DatasetRowPermissionsTreeItem item : tree.getItems()) {
            if (ObjectUtils.isEmpty(item)) {
                continue;
            }
            if (StringUtils.equalsIgnoreCase(item.getType(), "tree") && ObjectUtils.isNotEmpty(item.getSubTree())) {
                replaceSysVariables(item.getSubTree(), userEntity);
                if (CollectionUtils.isNotEmpty(item.getSubTree().getItems())) {
                    items.add(item);
                }
                continue;
            }
            if (replaceSysVariableValue(userEntity, item)) {
                items.add(item);
            }
        }
        tree.setItems(items);
    }

    private boolean replaceSysVariableValue(UserFormVO userEntity, DatasetRowPermissionsTreeItem item) {
        String itemValue = item.getValue();
        if (StringUtils.isNotEmpty(userEntity.getAccount()) && StringUtils.equalsIgnoreCase(itemValue, "${sysParams.userId}")) {
            item.setValue(userEntity.getAccount());
            return true;
        }
        if (StringUtils.isNotEmpty(userEntity.getEmail()) && StringUtils.equalsIgnoreCase(itemValue, "${sysParams.userEmail}")) {
            item.setValue(userEntity.getEmail());
            return true;
        }
        if (StringUtils.isNotEmpty(userEntity.getName()) && StringUtils.equalsIgnoreCase(itemValue, "${sysParams.userName}")) {
            item.setValue(userEntity.getName());
            return true;
        }
        if (StringUtils.isNotEmpty(userEntity.getPhone()) && StringUtils.equalsIgnoreCase(itemValue, "${sysParams.userPhone}")) {
            item.setValue(userEntity.getPhone());
            return true;
        }
        if (StringUtils.isNotEmpty(userEntity.getOrgName()) && StringUtils.equalsIgnoreCase(itemValue, "${sysParams.orgName}")) {
            item.setValue(userEntity.getOrgName());
            return true;
        }
        String value = handleSysVariable(userEntity, item);
        if (value == null) {
            return false;
        }
        item.setValue(value);
        return true;
    }

    private String handleSysVariable(UserFormVO userEntity, DatasetRowPermissionsTreeItem datasetRowPermissionsTreeItem) {
        String value = null;
        String sysVariable = datasetRowPermissionsTreeItem.getValue();
        if (StringUtils.isEmpty(sysVariable) || !(sysVariable.startsWith("${") && sysVariable.endsWith("}"))) {
            return value;
        }
        if (CollectionUtils.isEmpty(userEntity.getVariables())) {
            return value;
        }
        String variableId = sysVariable.substring(2, sysVariable.length() - 1);
        for (SysVariableValueItem variable : userEntity.getVariables()) {
            if (!variable.isValid()) {
                continue;
            }
            if (!variableId.equalsIgnoreCase(variable.getVariableId().toString())) {
                continue;
            }
            if (variable.getSysVariableDto().getType().equalsIgnoreCase("text")) {
                if (Arrays.asList("in", "not in").contains(datasetRowPermissionsTreeItem.getTerm())) {
                    value = String.join(",", variable.getValueList().stream().filter(sysVariableValueDto -> variable.getVariableValueIds().contains(sysVariableValueDto.getId().toString())).map(SysVariableValueDto::getValue).collect(Collectors.toList()));
                } else {
                    for (SysVariableValueDto sysVariableValueDto : variable.getValueList()) {
                        if (sysVariableValueDto.getId().equals(variable.getVariableValueId())) {
                            value = sysVariableValueDto.getValue();
                            break;
                        }
                    }
                }
            } else {
                value = variable.getVariableValue();
            }
        }

        return value;
    }

    private List<Long> intersectionForList(List<Long> list1, List<Long> list2) {
        List<Long> result = new ArrayList<>();
        for (Long id : list1) {
            if (list2.contains(id)) {
                result.add(id);
            }
        }
        return result;
    }

    public void getField(DatasetRowPermissionsTreeObj tree) {
        if (ObjectUtils.isNotEmpty(tree)) {
            if (ObjectUtils.isNotEmpty(tree.getItems())) {
                for (DatasetRowPermissionsTreeItem item : tree.getItems()) {
                    if (ObjectUtils.isNotEmpty(item)) {
                        if (StringUtils.equalsIgnoreCase(item.getType(), "item") || ObjectUtils.isEmpty(item.getSubTree())) {
                            item.setField(selectFieldById(item.getFieldId()));
                        } else if (StringUtils.equalsIgnoreCase(item.getType(), "tree") || (ObjectUtils.isNotEmpty(item.getSubTree()) && StringUtils.isNotEmpty(item.getSubTree().getLogic()))) {
                            getField(item.getSubTree());
                        }
                    }
                }
            }
        }
    }

    private DatasetTableFieldDTO selectFieldById(Long id) {
        CoreDatasetTableField ele = coreDatasetTableFieldRepository.findById(id).orElse(null);
        if (ele == null) {
            return null;
        }
        DatasetTableFieldDTO dto = new DatasetTableFieldDTO();
        BeanUtils.copyBean(dto, ele);
        if (StringUtils.isNotEmpty(ele.getParams())) {
            TypeReference<List<CalParam>> tokenType = new TypeReference<>() {
            };
            dto.setParams(JsonUtil.parseList(ele.getParams(), tokenType));
        }
        if (StringUtils.isNotEmpty(ele.getGroupList())) {
            TypeReference<List<FieldGroupDTO>> groupTokenType = new TypeReference<>() {
            };
            dto.setGroupList(JsonUtil.parseList(ele.getGroupList(), groupTokenType));
        }
        return dto;
    }
}
