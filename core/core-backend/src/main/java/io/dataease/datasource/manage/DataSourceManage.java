package io.dataease.datasource.manage;

import io.dataease.exception.ErrorCategory;
import com.querydsl.core.types.Projections;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.commons.constants.OptConstants;
import io.dataease.commons.constants.TaskStatus;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.CoreDatasource;
import io.dataease.dao.auto.entity.QCoreDatasource;
import io.dataease.datasource.dao.auto.repository.CoreDatasourceRepository;
import io.dataease.datasource.dao.ext.po.DataSourceNodePO;
import io.dataease.datasource.dto.DatasourceNodeBO;
import io.dataease.exception.DEException;
import io.dataease.extensions.datasource.api.PluginManageApi;
import io.dataease.extensions.datasource.dto.DatasourceDTO;
import io.dataease.extensions.datasource.vo.DatasourceConfiguration;
import io.dataease.extensions.datasource.vo.XpackPluginsDatasourceVO;
import io.dataease.i18n.Translator;
import io.dataease.license.config.XpackInteract;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.model.BusiNodeRequest;
import io.dataease.model.BusiNodeVO;
import io.dataease.operation.manage.CoreOptRecentManage;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.utils.*;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Component
public class DataSourceManage {
    @Resource
    private ResourceMoveGuard resourceMoveGuard;


    private final JPAQueryFactory queryFactory;

    @Autowired
    public DataSourceManage(JPAQueryFactory queryFactory) {
        this.queryFactory = queryFactory;
    }

    @Autowired
    private CoreDatasourceRepository coreDatasourceRepository;
    @Resource
    private CoreOptRecentManage coreOptRecentManage;

    @Resource
    private EngineConfigManage engineConfigManage;

    @Autowired(required = false)
    private PluginManageApi pluginManage;

    private DatasourceNodeBO rootNode() {
        return new DatasourceNodeBO(0L, "root", false, 7, -1L, 0, "mysql");
    }

    private Integer getFlag(String type) {
        Integer flag = null;
        for (DatasourceConfiguration.DatasourceType datasourceType : DatasourceConfiguration.DatasourceType.values()) {
            if (datasourceType.getType().equals(type)) {
                flag = datasourceType.getFlag();
            }
        }
        if(type.equalsIgnoreCase("dm")){
            return 23;
        }
        if (ObjectUtils.isEmpty(flag) && ObjectUtils.isNotEmpty(CommonBeanFactory.getBean(PluginManageApi.class))) {
            List<XpackPluginsDatasourceVO> xpackPluginsDatasourceVOS = pluginManage.queryPluginDs();
            List<XpackPluginsDatasourceVO> list = xpackPluginsDatasourceVOS.stream().filter(ele -> StringUtils.equals(ele.getType(), type)).toList();
            if (ObjectUtils.isNotEmpty(list)) {
                XpackPluginsDatasourceVO first = list.getFirst();
                flag = first.getFlag();
            }
        }
        if (ObjectUtils.isEmpty(flag)) {
            flag = 27;
        }
        return flag;
    }

    private DatasourceNodeBO convert(DataSourceNodePO po) {
        Integer flag = getFlag(po.getType());
        int extraFlag = StringUtils.equalsIgnoreCase("error", po.getStatus()) ? Math.negateExact(flag) : flag;
        return new DatasourceNodeBO(po.getId(), po.getName(), !StringUtils.equals(po.getType(), "folder"), 9, po.getPid(), extraFlag, po.getType());
    }

    @XpackInteract(value = "datasourceResourceTree", replace = true, invalid = true)
    public List<BusiNodeVO> tree(BusiNodeRequest request) {
        QCoreDatasource coreDatasource = QCoreDatasource.coreDatasource;
        JPAQuery<DataSourceNodePO> jpaQuery = queryFactory.select(
                        Projections.fields(DataSourceNodePO.class,
                                coreDatasource.id,
                                coreDatasource.pid,
                                coreDatasource.name,
                                coreDatasource.type,
                                coreDatasource.status,
                                coreDatasource.createTime
                        )
                )
                .from(coreDatasource);
        if (ObjectUtils.isNotEmpty(request.getLeaf()) && !request.getLeaf()) {
            jpaQuery.where(coreDatasource.type.eq("folder"));
        }

        if (CommunityUtils.isCommunityMode()) {
            jpaQuery.where(CommunityUtils.buildNotExistsCondition(coreDatasource, BusiResourceEnum.DATASOURCE.getFlag()));
        }

        List<DatasourceNodeBO> nodes = new ArrayList<>();
        List<DataSourceNodePO> pos = jpaQuery.fetch();
        if (ObjectUtils.isEmpty(request.getLeaf()) || !request.getLeaf()) nodes.add(rootNode());
        if (CollectionUtils.isNotEmpty(pos)) {
            nodes.addAll(pos.stream().map(this::convert).toList());
        }
        return TreeUtils.mergeTree(nodes, BusiNodeVO.class, false);
    }


    @XpackInteract(value = "datasourceResourceTree", before = false)
    public void innerSave(DatasourceDTO dataSourceDTO) {
        resourceMoveGuard.lockForChange();
        CoreDatasource coreDatasource = new CoreDatasource();
        coreDatasource.setTaskStatus(TaskStatus.WaitingForExecution.name());
        BeanUtils.copyBean(coreDatasource, dataSourceDTO);
        checkName(dataSourceDTO);
        coreDatasourceRepository.saveAndFlush(coreDatasource);
        coreOptRecentManage.saveOpt(coreDatasource.getId(), OptConstants.OPT_RESOURCE_TYPE.DATASOURCE, OptConstants.OPT_TYPE.NEW);
    }

    public void checkName(DatasourceDTO dto) {
        if (StringUtils.isEmpty(dto.getName()) || StringUtils.isEmpty(dto.getName().trim())) {
            DEException.throwException(Translator.get("i18n_df_name_can_not_empty"));
        }
        Specification<CoreDatasource> spec = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (ObjectUtils.isNotEmpty(dto.getPid())) {
                if (LicenseUtil.licenseValid() && dto.getPid().equals(0L)) {
                    predicates.add(criteriaBuilder.equal(root.get("pid"), -100L));
                } else {
                    predicates.add(criteriaBuilder.equal(root.get("pid"), dto.getPid()));
                }
            }
            if (StringUtils.isNotEmpty(dto.getName())) {
                predicates.add(criteriaBuilder.equal(root.get("name"), dto.getName()));
            }
            if (ObjectUtils.isNotEmpty(dto.getId())) {
                predicates.add(criteriaBuilder.notEqual(root.get("id"), dto.getId()));
            }
            if (ObjectUtils.isNotEmpty(dto.getNodeType())) {
                if (dto.getNodeType().equalsIgnoreCase("folder")) {
                    predicates.add(criteriaBuilder.equal(root.get("type"), dto.getType()));
                } else {
                    predicates.add(criteriaBuilder.notEqual(root.get("type"), "folder"));
                }
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };

        if (coreDatasourceRepository.exists(spec)) {
            DEException.throwException(Translator.get("i18n_ds_name_exists"));
        }
    }

    @XpackInteract(value = "larkManage", replace = true)
    public String getTenantAccessToken() {
        return null;
    }


    void checkEditForCommit(CoreDatasource coreDatasource, String nodeType) {
        checkEditForCommit(coreDatasource, nodeType, null);
    }

    void checkEditForCommit(CoreDatasource coreDatasource, String nodeType, DatasourceSaveOrchestrator.EditSource expected) {
        resourceMoveGuard.lockForChange();
        var stored = lockEditSource(coreDatasource.getId());
        if (stored == null) throw DEException.of(ErrorCategory.NOT_FOUND, "i18n_error_not_found");
        if ((expected != null && !expected.sameConfiguration(stored))
                || (coreDatasource.getPid() != null && !Objects.equals(stored.pid(), coreDatasource.getPid()))) {
            throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
        }
        coreDatasource.setPid(stored.pid());
        if (coreDatasource.getName() == null) coreDatasource.setName(stored.name());
        if (coreDatasource.getType() == null) coreDatasource.setType(stored.type());
        DatasourceDTO candidate = new DatasourceDTO();
        candidate.setId(coreDatasource.getId());
        candidate.setPid(coreDatasource.getPid());
        candidate.setName(coreDatasource.getName());
        candidate.setType(coreDatasource.getType());
        candidate.setNodeType(nodeType);
        checkName(candidate);
    }

    DatasourceSaveOrchestrator.EditSource lockEditSource(Long id) {
        var ds = QCoreDatasource.coreDatasource;
        // Scalar values stay current even if the preflight loaded a managed entity before the move.
        var stored = queryFactory.select(ds.id, ds.pid, ds.name, ds.type, ds.updateTime, ds.configuration, ds.status).from(ds)
                .where(ds.id.eq(id))
                .setLockMode(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE).fetchOne();
        return stored == null ? null : new DatasourceSaveOrchestrator.EditSource(stored.get(ds.id), stored.get(ds.pid),
                stored.get(ds.name), stored.get(ds.type), stored.get(ds.updateTime),
                DatasourceSaveOrchestrator.EditSource.digest((String) EncryptUtils.aesDecrypt(stored.get(ds.configuration))),
                stored.get(ds.status));
    }

    @XpackInteract(value = "datasourceResourceTree", before = false)
    public void innerEdit(CoreDatasource coreDatasource) {
        resourceMoveGuard.lockForChange();
        coreDatasource.setUpdateTime(System.currentTimeMillis());
        coreDatasource.setUpdateBy(V3UserUtil.getUid());
        coreDatasource.setTaskStatus(TaskStatus.WaitingForExecution.name());
        coreDatasourceRepository.saveAndFlush(coreDatasource);
        coreOptRecentManage.saveOpt(coreDatasource.getId(), OptConstants.OPT_RESOURCE_TYPE.DATASOURCE, OptConstants.OPT_TYPE.UPDATE);
    }


    @XpackInteract(value = "datasourceResourceTree", before = false)
    public void innerEditName(CoreDatasource coreDatasource) {
        resourceMoveGuard.lockForChange();
        coreDatasourceRepository.rename(coreDatasource.getId(), System.currentTimeMillis(),
                coreDatasource.getName(), V3UserUtil.getUid());
        coreOptRecentManage.saveOpt(coreDatasource.getId(), OptConstants.OPT_RESOURCE_TYPE.DATASOURCE, OptConstants.OPT_TYPE.UPDATE);
    }

    @XpackInteract(value = "datasourceResourceTree", before = false)
    public void innerEditStatus(CoreDatasource coreDatasource) {
        coreDatasourceRepository.updateStatusById(coreDatasource.getStatus(), coreDatasource.getId());
    }


    @XpackInteract(value = "datasourceResourceTree", before = false)
    public CoreDatasource getCoreDatasource(Long id) {
        CoreDatasource coreDatasource = new CoreDatasource();
        if (id == -1L) {
            coreDatasource = engineConfigManage.getDeEngine();
        } else {
            coreDatasource = coreDatasourceRepository.findById(id).orElse(null);
        }
        if (coreDatasource == null) {
            return null;
        }
        coreDatasource.setConfiguration((String) EncryptUtils.aesDecrypt(coreDatasource.getConfiguration()));
        return coreDatasource;

    }


    public CoreDatasource getDatasource(Long id) {
        return getCoreDatasource(id);
    }

    public DatasourceDTO getDs(Long id) {
        CoreDatasource coreDatasource = getCoreDatasource(id);
        DatasourceDTO dto = new DatasourceDTO();
        BeanUtils.copyBean(dto, coreDatasource);
        return dto;
    }
}
