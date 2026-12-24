package io.dataease.share.manage;

import com.querydsl.core.types.Projections;
import com.querydsl.core.types.dsl.CaseBuilder;
import com.querydsl.jpa.impl.JPAQuery;
import com.querydsl.jpa.impl.JPAQueryFactory;
import io.dataease.api.system.vo.ShareBaseVO;
import io.dataease.api.visualization.request.VisualizationWorkbranchQueryRequest;
import io.dataease.api.xpack.share.request.XpackShareProxyRequest;
import io.dataease.api.xpack.share.request.XpackSharePwdValidator;
import io.dataease.api.xpack.share.request.XpackShareUuidEditor;
import io.dataease.api.xpack.share.vo.TicketValidVO;
import io.dataease.api.xpack.share.vo.XpackShareGridVO;
import io.dataease.api.xpack.share.vo.XpackShareProxyVO;
import io.dataease.api.xpack.share.vo.XpackShareSubVO;
import io.dataease.constant.AuthConstant;
import io.dataease.constant.BusiResourceEnum;
import io.dataease.dao.auto.entity.QDataVisualizationInfo;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.license.config.XpackInteract;
import io.dataease.result.PageResult;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.share.dao.auto.entity.QXpackShare;
import io.dataease.share.dao.auto.entity.XpackShare;
import io.dataease.share.dao.auto.mapper.XpackShareRepository;
import io.dataease.share.dao.ext.po.XpackSharePO;
import io.dataease.share.util.LinkTokenUtil;
import io.dataease.system.manage.SysParameterManage;
import io.dataease.utils.CommonBeanFactory;
import io.dataease.utils.CommunityUtils;
import io.dataease.utils.IDUtils;
import io.dataease.utils.RsaUtils;
import io.dataease.utils.ServletUtils;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.RandomStringUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component("xpackShareManage")
@Profile("!desktop")
public class XpackShareManage {

    @Resource
    private JPAQueryFactory queryFactory;

    @Resource
    private XpackShareRepository xpackShareRepository;

    @Resource
    private ShareTicketManage shareTicketManage;

    @Resource
    private ShareSecretManage shareSecretManage;

    @Resource
    private SysParameterManage sysParameterManage;

    @Resource
    private ShareAuthorizationManage shareAuthorizationManage;

    public XpackShare queryByResource(Long resourceId) {
        Long userId = V3UserUtil.getUid();
        QXpackShare qXpackShare = QXpackShare.xpackShare;
        return queryFactory.selectFrom(qXpackShare)
                .where(qXpackShare.creator.eq(userId).and(qXpackShare.resourceId.eq(resourceId)))
                .orderBy(qXpackShare.time.asc(), qXpackShare.id.asc())
                .fetchFirst();
    }

    /**
     * 按资源 ID 集合批量删除分享及其凭证（用于组织删除级联清理）
     */
    @Transactional
    public void deleteBatchByResourceIds(Collection<Long> resourceIds) {
        if (CollectionUtils.isEmpty(resourceIds)) return;
        QXpackShare qXpackShare = QXpackShare.xpackShare;
        List<XpackShare> shares = queryFactory.selectFrom(qXpackShare)
                .where(qXpackShare.resourceId.in(resourceIds))
                .fetch();
        if (CollectionUtils.isEmpty(shares)) return;
        queryFactory.delete(qXpackShare)
                .where(qXpackShare.resourceId.in(resourceIds))
                .execute();
        shares.stream().map(XpackShare::getUuid).distinct().forEach(uuid -> shareTicketManage.deleteByShare(uuid));
    }

    public String queryPwd(Long resourceId, Long userId) {
        QXpackShare qXpackShare = QXpackShare.xpackShare;
        XpackShare xpackShare = queryFactory.selectFrom(qXpackShare)
                .where(qXpackShare.creator.eq(userId).and(qXpackShare.resourceId.eq(resourceId)))
                .orderBy(qXpackShare.time.asc(), qXpackShare.id.asc())
                .fetchFirst();
        if (ObjectUtils.isEmpty(xpackShare)) return null;
        return xpackShare.getPwd();
    }

    private final ConcurrentHashMap<String, Object> switcherLocks = new ConcurrentHashMap<>();

    /**
     * 开关切换入口：按 userId+resourceId 加 JVM 锁串行化并发请求，避免 check-then-act 竞态产生重复记录。
     * 锁必须在事务外，保证前一请求事务提交后才放行下一请求（否则 REPEATABLE READ 快照看不到未提交的插入）。
     */
    public void switcher(Long resourceId) {
        shareAuthorizationManage.requireManage(resourceId);
        Long userId = V3UserUtil.getUid();
        String key = userId + ":" + resourceId;
        Object lock = switcherLocks.computeIfAbsent(key, k -> new Object());
        synchronized (lock) {
            proxy().doSwitcher(resourceId);
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void doSwitcher(Long resourceId) {
        Long oid = shareAuthorizationManage.requireManage(resourceId);
        Long userId = V3UserUtil.getUid();
        QXpackShare qXpackShare = QXpackShare.xpackShare;
        List<XpackShare> exists = queryFactory.selectFrom(qXpackShare)
                .where(qXpackShare.creator.eq(userId).and(qXpackShare.resourceId.eq(resourceId)))
                .orderBy(qXpackShare.time.asc(), qXpackShare.id.asc())
                .fetch();
        if (CollectionUtils.isNotEmpty(exists)) {
            // 关闭：删除该用户+资源的全部记录（兼容存量重复数据，一次清干净）
            queryFactory.delete(qXpackShare)
                    .where(qXpackShare.creator.eq(userId).and(qXpackShare.resourceId.eq(resourceId)))
                    .execute();
            exists.forEach(item -> shareTicketManage.deleteByShare(item.getUuid()));
            return;
        }
        XpackShare xpackShare = new XpackShare();
        xpackShare.setId(IDUtils.snowID());
        xpackShare.setVisitorPermissions(0);
        xpackShare.setCreator(userId);
        xpackShare.setTime(System.currentTimeMillis());
        xpackShare.setResourceId(resourceId);
        xpackShare.setOid(oid);
        xpackShare.setUuid(RandomStringUtils.randomAlphanumeric(8));


        QDataVisualizationInfo qVisualization = QDataVisualizationInfo.dataVisualizationInfo;
        String dType = queryFactory
                .select(qVisualization.type)
                .from(qVisualization)
                .where(qVisualization.id.eq(resourceId))
                .fetchOne();
        xpackShare.setType(StringUtils.equalsIgnoreCase("dataV", dType) ? 2 : 1);
        xpackShareRepository.saveAndFlush(xpackShare);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public String editUuid(XpackShareUuidEditor editor) {
        Long resourceId = editor.getResourceId();
        shareAuthorizationManage.requireManage(resourceId);
        String uuid = editor.getUuid();
        XpackShare originData = queryByResource(resourceId);
        if (ObjectUtils.isEmpty(originData)) {
            return "公共链接不存在，请先创建！";
        }
        if (StringUtils.isBlank(uuid)) {
            return "不能为空！";
        }
        if (StringUtils.equals(uuid, originData.getUuid())) {
            return "";
        }

        Specification<XpackShare> xpackShareSpec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("uuid"), uuid));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        if (xpackShareRepository.count(xpackShareSpec) > 0) {
            return "已存在相同的链接，请重新输入！";
        }
        String regex = "^[a-zA-Z0-9]{8,16}$";
        Pattern pattern = Pattern.compile(regex);
        Matcher matcher = pattern.matcher(uuid);
        if (!matcher.matches()) {
            return "仅支持8-16位(字母数字)，请重新输入！";
        }
        shareTicketManage.updateByUuidChange(originData.getUuid(), uuid);
        originData.setUuid(uuid);
        xpackShareRepository.saveAndFlush(originData);
        return "";
    }

    public void editExp(Long resourceId, Long exp) {
        shareAuthorizationManage.requireManage(resourceId);
        XpackShare originData = queryByResource(resourceId);
        if (ObjectUtils.isEmpty(originData)) {
            DEException.throwException("share instance not exist");
        }
        originData.setExp(exp);
        if (ObjectUtils.isEmpty(exp)) {
            originData.setExp(0L);
        }
        xpackShareRepository.saveAndFlush(originData);
    }

    public void editPwd(Long resourceId, String pwd, Boolean autoPwd) {
        shareAuthorizationManage.requireManage(resourceId);
        XpackShare originData = queryByResource(resourceId);
        if (ObjectUtils.isEmpty(originData)) {
            DEException.throwException("share instance not exist");
        }
        originData.setPwd(pwd);
        originData.setAutoPwd(ObjectUtils.isEmpty(autoPwd) || autoPwd);
        xpackShareRepository.saveAndFlush(originData);
    }


    public Page<XpackSharePO> querySharePage(int goPage, int pageSize, VisualizationWorkbranchQueryRequest request) {
        Long uid = V3UserUtil.getUid();
        QXpackShare xpackShare = QXpackShare.xpackShare;
        QDataVisualizationInfo dataVisualizationInfo = QDataVisualizationInfo.dataVisualizationInfo;
        JPAQuery<XpackSharePO> query = queryFactory.select(
                        Projections.fields(XpackSharePO.class,
                                xpackShare.id.as("shareId"),
                                dataVisualizationInfo.id.as("resourceId"),
                                new CaseBuilder().when(dataVisualizationInfo.mobileLayout.isTrue()).then(1).otherwise(0).as("extFlag"),
                                dataVisualizationInfo.status.as("extFlag1"),
                                dataVisualizationInfo.type.as("type"),
                                xpackShare.creator.as("creator"),
                                xpackShare.time.as("time"),
                                xpackShare.exp.as("exp"),
                                dataVisualizationInfo.name.as("name")
                        )

                ).from(xpackShare)
                .join(dataVisualizationInfo).on(dataVisualizationInfo.id.eq(xpackShare.resourceId))
                .where(xpackShare.creator.eq(uid));
        if (StringUtils.isNotBlank(request.getType())) {
            BusiResourceEnum busiResourceEnum = BusiResourceEnum.valueOf(request.getType().toUpperCase());
            if (ObjectUtils.isEmpty(busiResourceEnum)) {
                DEException.throwException("type is invalid");
            }
            String resourceType = convertResourceType(request.getType());
            if (StringUtils.isNotBlank(resourceType)) {
                query.where(dataVisualizationInfo.type.eq(resourceType));
            }
        }

        if (StringUtils.isNotBlank(request.getKeyword())) {
            query.where(dataVisualizationInfo.name.like("%" + request.getKeyword() + "%"));
        }

        if (CommunityUtils.isCommunityMode()) {
            if (StringUtils.isNotBlank(request.getType())) {
                int rtId = BusiResourceEnum.valueOf(request.getType().toUpperCase()).getFlag();
                query.where(CommunityUtils.buildNotExistsCondition(dataVisualizationInfo, rtId));
            } else {
                query.where(
                        CommunityUtils.buildNotExistsCondition(dataVisualizationInfo, BusiResourceEnum.PANEL.getFlag())
                                .and(CommunityUtils.buildNotExistsCondition(dataVisualizationInfo, BusiResourceEnum.SCREEN.getFlag()))
                );
            }
        }
        query.orderBy(request.isAsc() ? xpackShare.time.asc() : xpackShare.time.desc());
        Pageable pageable = PageRequest.of(goPage - 1, pageSize);
        long total = query.fetchCount();
        return new PageImpl<>(query.offset(pageable.getOffset()).limit(pageable.getPageSize()).fetch(), pageable, total);
    }

    private String convertResourceType(String busiFlag) {
        return switch (busiFlag) {
            case "panel" -> "dashboard";
            case "screen" -> "dataV";
            default -> null;
        };
    }

    @XpackInteract(value = "perFilterShareManage", recursion = true, invalid = true)
    public PageResult<XpackShareGridVO> query(int pageNum, int pageSize, VisualizationWorkbranchQueryRequest request) {
        Page<XpackSharePO> poiPage = proxy().querySharePage(pageNum, pageSize, request);
        List<XpackShareGridVO> vos = proxy().formatResult(poiPage.getContent());
        if (!org.springframework.util.CollectionUtils.isEmpty(vos)) {
            vos.forEach(item -> {
                item.setCreator(StringUtils.equals(item.getCreator(), "1") ? Translator.get("i18n_sys_admin") : item.getCreator());
            });
        }
        return new PageResult<>(vos, poiPage.getTotalElements(), poiPage.getPageable());
    }

    public List<XpackShareGridVO> formatResult(List<XpackSharePO> pos) {
        if (CollectionUtils.isEmpty(pos)) return new ArrayList<>();
        return pos.stream().map(po ->
                new XpackShareGridVO(
                        po.getShareId(), po.getResourceId(), po.getName(), po.getCreator().toString(),
                        po.getTime(), po.getExp(), 9, po.getExtFlag(), po.getExtFlag1(), po.getType())).toList();
    }

    private XpackShareManage proxy() {
        return CommonBeanFactory.getBean(this.getClass());
    }

    private boolean peRequireValid(ShareBaseVO sharedBase, XpackShare share) {
        if (ObjectUtils.isEmpty(sharedBase) || !sharedBase.isPeRequire()) return true;
        Long exp = share.getExp();
        String pwd = share.getPwd();
        return StringUtils.isNotBlank(pwd) && ObjectUtils.isNotEmpty(exp) && exp > 0L;
    }

    public XpackShareProxyVO proxyInfo(XpackShareProxyRequest request) {
        ShareBaseVO sharedBase = sysParameterManage.shareBase();
        if (ObjectUtils.isNotEmpty(sharedBase) && sharedBase.isDisable()) {
            XpackShareProxyVO vo = new XpackShareProxyVO();
            vo.setShareDisable(true);
            return vo;
        }
        boolean inIframeError = request.isInIframe() && !LicenseUtil.licenseValid();
        if (inIframeError) {
            return new XpackShareProxyVO();
        }
        Specification<XpackShare> xpackShareSpec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("uuid"), request.getUuid()));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        XpackShare xpackShare = xpackShareRepository.findOne(xpackShareSpec).orElse(null);
        if (ObjectUtils.isEmpty(xpackShare))
            return null;
        shareAuthorizationManage.requireValidShare(xpackShare);
        if (!peRequireValid(sharedBase, xpackShare)) {
            XpackShareProxyVO vo = new XpackShareProxyVO();
            vo.setPeRequireValid(false);
            vo.setInIframeError(false);
            return vo;
        }
        Integer type = xpackShare.getType();
        String typeText = (ObjectUtils.isNotEmpty(type) && type == 1) ? "dashboard" : "dataV";
        TicketValidVO validVO = shareTicketManage.validateTicket(request.getTicket(), xpackShare);

        boolean linkExp = linkExp(xpackShare);
        boolean pwdValid = pwdValid(xpackShare, request.getCiphertext());

        boolean authorized = !linkExp && pwdValid && validVO.isTicketValid() && !validVO.isTicketExp();
        if (authorized) {
            generateLinkToken(xpackShare, request.getTicket());
        } else {
            // Challenge responses must not disclose resource/owner identifiers or Ticket arguments.
            TicketValidVO challenge = new TicketValidVO();
            challenge.setTicketValid(validVO.isTicketValid());
            challenge.setTicketExp(validVO.isTicketExp());
            return new XpackShareProxyVO(null, null, linkExp, pwdValid, null, inIframeError, false, true, challenge);
        }
        return new XpackShareProxyVO(xpackShare.getResourceId(), xpackShare.getCreator(), linkExp, pwdValid, typeText, inIframeError, false, true, validVO);
    }

    private boolean linkExp(XpackShare xpackShare) {
        if (ObjectUtils.isEmpty(xpackShare.getExp()) || xpackShare.getExp().equals(0L)) return false;
        return System.currentTimeMillis() > xpackShare.getExp();
    }

    private record SharePassword(String uuid, String pwd) {}

    private SharePassword readPassword(String ciphertext) {
        if (StringUtils.isBlank(ciphertext)) return null;
        String text;
        try {
            text = RsaUtils.decryptStr(ciphertext);
        } catch (RsaUtils.InvalidTransportException e) {
            return null;
        }
        int separator = text.indexOf(',');
        // Older links used an eight-character UUID without a separator.
        if (separator < 0) {
            return text.length() > 8 ? new SharePassword(text.substring(0, 8), text.substring(8)) : null;
        }
        if (separator == 0 || separator == text.length() - 1) return null;
        return new SharePassword(text.substring(0, separator), text.substring(separator + 1));
    }

    private boolean pwdValid(XpackShare xpackShare, String ciphertext) {
        if (StringUtils.isBlank(xpackShare.getPwd())) return true;
        SharePassword password = readPassword(ciphertext);
        return password != null && StringUtils.equals(xpackShare.getUuid(), password.uuid())
                && StringUtils.equals(xpackShare.getPwd(), password.pwd());
    }

    public boolean validatePwd(XpackSharePwdValidator validator) {
        SharePassword password = readPassword(validator.getCiphertext());
        if (password == null) return false;
        String uuid = password.uuid();
        Specification<XpackShare> xpackShareSpec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("uuid"), uuid));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        XpackShare xpackShare = xpackShareRepository.findOne(xpackShareSpec).orElse(null);
        if (xpackShare == null) return false;
        shareAuthorizationManage.requireValidShare(xpackShare);
        // Password verification is not share authorization. After reloading, the client
        // obtains its token from proxyInfo only after every share policy has passed.
        return StringUtils.equals(xpackShare.getUuid(), uuid) && StringUtils.equals(xpackShare.getPwd(), password.pwd());
    }

    private void generateLinkToken(XpackShare xpackShare, String ticket) {
        var grant = shareTicketManage.tokenTicket(ticket, xpackShare);
        String linkToken = LinkTokenUtil.generate(xpackShare, shareSecretManage.getDefaultPwd(),
                grant.id(), grant.expiresAt());
        HttpServletResponse response = ServletUtils.response();
        assert response != null;
        response.addHeader(AuthConstant.LINK_TOKEN_KEY, linkToken);
    }

    /**
     * 公共链接场景：查询子资源（tab 内嵌画布）是否已开启分享。
     * 前端据此决定：无分享则在 tab 内提示；有分享则用 /de-link/{uuid} 加载
     * 子 iframe，由子页面在其独立上下文中完成公共链接鉴权（密码/过期等）。
     * 注意：此处不生成 linkToken，避免写入响应头后被父页面响应拦截器
     * 采集，覆盖掉父资源自身的 linkToken。
     */
    public XpackShareSubVO subShareInfo(Long resourceId) {
        XpackShare xpackShare = queryByResource(resourceId);
        if (ObjectUtils.isEmpty(xpackShare)) {
            return new XpackShareSubVO(false, null, false, false);
        }
        boolean expired = linkExp(xpackShare);
        boolean pwdRequired = StringUtils.isNotBlank(xpackShare.getPwd());
        return new XpackShareSubVO(true, xpackShare.getUuid(), expired, pwdRequired);
    }

    public Map<String, String> queryRelationByUserId(Long uid) {
        Long currentUid = V3UserUtil.getUid();
        if (V3UserUtil.getLink() != null || currentUid == null || !Objects.equals(uid, currentUid)) {
            DEException.throwException(io.dataease.result.ResultCode.PERMISSION_NO_ACCESS.code(),
                    Translator.get("i18n_share_operation_denied"));
        }
        Long currentOid = V3UserUtil.getUser().getOid();
        Specification<XpackShare> xpackShareSpec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("creator"), currentUid));
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<XpackShare> result = xpackShareRepository.findAll(xpackShareSpec);
        Map<String, String> relations = new HashMap<>();
        for (XpackShare share : result) {
            // Validate legacy links through their resource rather than trusting a nullable stored oid.
            try {
                Long resourceOid = shareAuthorizationManage.requireManage(share.getResourceId());
                if (Objects.equals(currentOid, resourceOid)) {
                    relations.putIfAbsent(String.valueOf(share.getResourceId()), share.getUuid());
                }
            } catch (DEException e) {
                // A resource the caller can no longer manage is excluded from the relation list.
            }
        }
        return relations;
    }
}
