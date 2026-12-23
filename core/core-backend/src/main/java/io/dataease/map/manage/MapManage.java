package io.dataease.map.manage;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.api.map.dto.GeometryNodeCreator;
import io.dataease.api.permissions.auth.api.InteractiveAuthApi;
import io.dataease.api.map.vo.AreaNode;
import io.dataease.api.map.vo.CustomGeoArea;
import io.dataease.api.map.vo.CustomGeoSubArea;
import io.dataease.constant.AuthResourceEnum;
import io.dataease.constant.StaticResourceConstants;
import io.dataease.exception.DEException;
import io.dataease.i18n.Translator;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.map.bo.AreaBO;
import io.dataease.map.dao.auto.entity.Area;
import io.dataease.map.dao.auto.entity.CoreCustomGeoArea;
import io.dataease.map.dao.auto.entity.CoreCustomGeoSubArea;
import io.dataease.map.dao.auto.mapper.AreaRepository;
import io.dataease.map.dao.auto.mapper.CoreCustomGeoAreaRepository;
import io.dataease.map.dao.auto.mapper.CoreCustomGeoSubAreaRepository;
import io.dataease.map.dao.ext.entity.CoreAreaCustom;
import io.dataease.map.dao.ext.mapper.CoreAreaCustomRepository;
import io.dataease.utils.*;
import jakarta.annotation.Resource;
import jakarta.persistence.criteria.Predicate;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static io.dataease.constant.CacheConstant.CommonCacheConstant.CUSTOM_GEO_CACHE;
import static io.dataease.constant.CacheConstant.CommonCacheConstant.WORLD_MAP_CACHE;

@Component
public class MapManage {
    private final static AreaNode WORLD;

    private static final String GEO_PREFIX = "geo_";
    private static final Pattern GEO_CODE_PATTERN = Pattern.compile("\\d{3}(\\d{6}|\\d{8})?");
    private static final String FEATURE_COLLECTION = "FeatureCollection";
    private static final String FEATURE = "Feature";
    private static final String GEOMETRY_COLLECTION = "GeometryCollection";
    private static final int MAX_MAPPING_KEY_LENGTH = 512;
    private static final int MAX_MAPPING_VALUE_LENGTH = 512;
    private static final long MAX_MAPPING_TOTAL_LENGTH = 2 * 1024 * 1024;
    private static final ConcurrentMap<String, Object> MAPPING_FILE_LOCKS = new ConcurrentHashMap<>();
    private static final Set<String> GEOJSON_GEOMETRY_TYPES = Set.of(
            "Point",
            "MultiPoint",
            "LineString",
            "MultiLineString",
            "Polygon",
            "MultiPolygon",
            GEOMETRY_COLLECTION
    );

    static {
        WORLD = AreaNode.builder()
                .id("000")
                .level("world")
                .name("世界村")
                .build();
    }

    @Resource
    private AreaRepository areaRepository;

    @Resource
    private CoreCustomGeoAreaRepository coreCustomGeoAreaRepository;

    @Resource
    private CoreCustomGeoSubAreaRepository coreCustomGeoSubAreaRepository;

    @Resource
    private CoreAreaCustomRepository coreAreaCustomRepository;

    public List<Area> defaultArea() {
        return areaRepository.findAll();
    }

    private MapManage proxy() {
        return CommonBeanFactory.getBean(MapManage.class);
    }

    @Cacheable(value = WORLD_MAP_CACHE, key = "'world_map'")
    public AreaNode getWorldTree() {
        List<Area> areas = proxy().defaultArea();
        List<AreaBO> areaBOS = areas.stream().map(item -> BeanUtils.copyBean(new AreaBO(), item)).collect(Collectors.toList());
        List<CoreAreaCustom> coreAreaCustoms = coreAreaCustomRepository.findAll();
        if (CollectionUtils.isNotEmpty(coreAreaCustoms)) {
            List<AreaBO> customBoList = coreAreaCustoms.stream().map(item -> {
                AreaBO areaBO = BeanUtils.copyBean(new AreaBO(), item);
                areaBO.setCustom(true);
                return areaBO;
            }).toList();
            areaBOS.addAll(customBoList);
        }
        WORLD.setChildren(new ArrayList<>());
        var areaNodeMap = new HashMap<String, AreaNode>();
        areaNodeMap.put(WORLD.getId(), WORLD);
        areaBOS.forEach(area -> {
            var node = areaNodeMap.get(area.getId());
            if (node == null) {
                node = AreaNode.builder().build();
                BeanUtils.copyBean(node, area);
                areaNodeMap.put(area.getId(), node);
            } else {
                BeanUtils.copyBean(node, area);
            }
            var pNode = areaNodeMap.get(area.getPid());
            if (pNode == null) {
                var child = new ArrayList<AreaNode>();
                child.add(node);
                pNode = AreaNode.builder()
                        .children(child)
                        .id(area.getPid())
                        .build();
                areaNodeMap.put(area.getPid(), pNode);
            } else {
                if (pNode.getChildren() == null) {
                    pNode.setChildren(new ArrayList<>());
                }
                pNode.getChildren().add(node);
            }
        });
        return WORLD;
    }

    @CacheEvict(cacheNames = WORLD_MAP_CACHE, key = "'world_map'")
    @Transactional
    public void saveMapGeo(GeometryNodeCreator request, MultipartFile file) {
        if (ObjectUtils.isEmpty(request)) {
            DEException.throwException("geometry request is require");
        }
        Long uid = V3UserUtil.getUid();
        boolean allowed;
        if (LicenseUtil.licenseValid()) {
            InteractiveAuthApi auth = CommonBeanFactory.getBean(InteractiveAuthApi.class);
            allowed = auth != null && auth.menuIds().contains(AuthResourceEnum.SYS_PARAM.getMenuId());
        } else {
            allowed = true; // Community identity is already enforced by license-sdk.
        }
        if (uid == null || V3UserUtil.getLink() != null || !allowed) {
            DEException.throwException(403, Translator.get("i18n_geo_write_forbidden"));
        }
        // 统一外部区域编码
        String code = normalizeGeoCode(request.getCode());
        validateGeoParent(request.getPid(), code);
        // 校验上传文件名和 JSON 后缀
        validateGeoUploadFile(file);
        // 校验 GeoJSON 内容结构
        JsonNode geoJson = parseGeoJson(file);
        List<Area> areas = proxy().defaultArea();

        AtomicReference<String> atomicReference = new AtomicReference<>();
        if (areas.stream().anyMatch(area -> {
            boolean exist = area.getId().equals(code);
            if (exist) {
                atomicReference.set(area.getName());
            }
            return exist;
        })) {
            DEException.throwException(String.format("Area code [%s] is already exists for [%s]", code, atomicReference.get()));
        }

        CoreAreaCustom originData = null;
        if (ObjectUtils.isNotEmpty(originData = coreAreaCustomRepository.findById(getDaoGeoCode(code)).orElse(null))) {
            DEException.throwException(String.format("Area code [%s] is already exists for [%s]", code, originData.getName()));
        }

        CoreAreaCustom coreAreaCustom = new CoreAreaCustom();
        coreAreaCustom.setId(getDaoGeoCode(code));
        coreAreaCustom.setPid(request.getPid());
        coreAreaCustom.setName(request.getName());
        coreAreaCustomRepository.saveAndFlush(coreAreaCustom);

        // 上传地图统一写入 geo，是否属于中国只影响 GeoJSON 内容处理
        File geoFile = buildCustomGeoFile(code);
        try {
            if (isChina(code)) {
                writeGeoJsonToFile(geoJson, geoFile);
            } else {
                addGeoJsonField(code, geoJson, geoFile);
            }
        } catch (IOException e) {
            LogUtil.error(e.getMessage());
            DEException.throwException(e);
        }
    }

    @CacheEvict(cacheNames = WORLD_MAP_CACHE, key = "'world_map'")
    @Transactional
    public void deleteGeo(String code) {
        validateCode(code);
        if (!StringUtils.startsWith(code, GEO_PREFIX)) {
            DEException.throwException("内置Geometry，禁止删除");
        }
        CoreAreaCustom coreAreaCustom = coreAreaCustomRepository.findById(code).orElse(null);
        if (ObjectUtils.isEmpty(coreAreaCustom)) {
            DEException.throwException("Geometry code 不存在！");
        }
        List<String> codeResultList = new ArrayList<>();
        codeResultList.add(code);
        childTreeIdList(List.of(code), codeResultList);
        coreAreaCustomRepository.deleteBatchIds(codeResultList);
        codeResultList.forEach(id -> {
            // 删除上传文件时同时清理历史版本遗留在 map 中的中国地图文件
            deleteGeoFile(resolveCustomGeoFilePath(id));
            deleteGeoFile(resolveLegacyCustomGeoFilePath(id));
        });
    }

    @Cacheable(value = CUSTOM_GEO_CACHE, key = "'custom_geo_area'")
    public List<CustomGeoArea> listCustomGeoArea() {
        return coreCustomGeoAreaRepository.findAll().stream().map(o -> BeanUtils.copyBean(new CustomGeoArea(), o)).toList();
    }

    public List<CustomGeoSubArea> getCustomGeoArea(String areaId) {
        Specification<CoreCustomGeoSubArea> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("geoAreaId"), areaId));
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        return coreCustomGeoSubAreaRepository.findAll(spec).stream().map(o -> BeanUtils.copyBean(new CustomGeoSubArea(), o)).toList();
    }

    @CacheEvict(cacheNames = CUSTOM_GEO_CACHE, key = "'custom_geo_area'")
    @Transactional
    public void deleteCustomGeoArea(String areaId) {
        coreCustomGeoAreaRepository.deleteById(areaId);
        coreCustomGeoSubAreaRepository.deleteByGeoAreaId(areaId);
    }

    @CacheEvict(cacheNames = CUSTOM_GEO_CACHE, key = "'custom_geo_area'")
    @Transactional
    public void saveCustomGeoArea(CustomGeoArea geoArea) {
        var coreCustomGeoArea = new CoreCustomGeoArea();
        BeanUtils.copyBean(coreCustomGeoArea, geoArea);
        coreCustomGeoArea.setName(normalizeGeoAreaName(coreCustomGeoArea.getName()));
        Specification<CoreCustomGeoArea> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("name"), coreCustomGeoArea.getName()));
            if (geoArea.getId() != null && !geoArea.getId().isEmpty()) {
                predicates.add(cb.notEqual(root.get("id"), geoArea.getId()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        List<CoreCustomGeoArea> list = coreCustomGeoAreaRepository.findAll(spec);
        if (CollectionUtils.isNotEmpty(list)) {
            DEException.throwException(Translator.get("i18n_geo_exists"));
            return;
        }
        if (ObjectUtils.isEmpty(coreCustomGeoArea.getId())) {
            coreCustomGeoArea.setId("custom_" + IDUtils.snowID());
            coreCustomGeoAreaRepository.saveAndFlush(coreCustomGeoArea);
        } else {
            coreCustomGeoAreaRepository.saveAndFlush(coreCustomGeoArea);
        }
    }

    @Transactional
    public void deleteCustomGeoSubArea(long areaId) {
        coreCustomGeoSubAreaRepository.deleteById(areaId);
    }

    @Transactional
    public void saveCustomGeoSubArea(CustomGeoSubArea customGeoSubArea) {
        var geoSubArea = new CoreCustomGeoSubArea();
        BeanUtils.copyBean(geoSubArea, customGeoSubArea);
        geoSubArea.setName(normalizeGeoAreaName(geoSubArea.getName()));
        Specification<CoreCustomGeoSubArea> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("name"), geoSubArea.getName()));
            predicates.add(cb.equal(root.get("geoAreaId"), customGeoSubArea.getGeoAreaId()));
            if (customGeoSubArea.getId() != null) {
                predicates.add(cb.notEqual(root.get("id"), customGeoSubArea.getId()));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        var list = coreCustomGeoSubAreaRepository.findAll(spec);
        if (CollectionUtils.isNotEmpty(list)) {
            DEException.throwException(Translator.get("i18n_geo_sub_exists"));
            return;
        }
        if (ObjectUtils.isEmpty(geoSubArea.getId())) {
            geoSubArea.setId(IDUtils.snowID());
            coreCustomGeoSubAreaRepository.saveAndFlush(geoSubArea);
        } else {
            coreCustomGeoSubAreaRepository.saveAndFlush(geoSubArea);
        }
    }

    private String normalizeGeoAreaName(String name) {
        // Manage 层兜底校验，避免绕过前端校验写入空白名称
        if (StringUtils.isBlank(name)) {
            DEException.throwException(Translator.get("i18n_geo_name_can_not_empty"));
        }
        return StringUtils.trim(name);
    }

    public List<AreaNode> getCustomGeoSubAreaOptions() {
        Specification<Area> spec = (root, query, cb) ->
                cb.equal(root.get("pid"), "156");
        return areaRepository.findAll(spec).stream().map(a -> BeanUtils.copyBean(AreaNode.builder().build(), a)).toList();
    }

    public void childTreeIdList(List<String> pidList, List<String> resultList) {
        List<CoreAreaCustom> coreAreaCustoms = coreAreaCustomRepository.findAll((root, query, cb) -> root.get("pid").in(pidList));
        if (CollectionUtils.isNotEmpty(coreAreaCustoms)) {
            List<String> codeList = coreAreaCustoms.stream().map(CoreAreaCustom::getId).toList();
            resultList.addAll(codeList);
            childTreeIdList(codeList, resultList);
        }
    }

    /**
     * 父级保留真实内部 ID，中国编码按行政层级校验，不能依赖末尾零判断区县
     */
    private void validateGeoParent(String pid, String code) {
        List<AreaNode> path = findGeoPath(proxy().getWorldTree(), pid);
        if (path == null) {
            DEException.throwException(Translator.get("i18n_geo_parent_missing"));
        }
        if (StringUtils.equals(pid, WORLD.getId())) {
            if (code.length() != 3) {
                DEException.throwException(Translator.get("i18n_geo_country_code"));
            }
            return;
        }
        String parentCode = getBusiGeoCode(pid);
        if (isChina(parentCode)) {
            int level = -2;
            List<String> levels = List.of("world", "country", "province", "city", "district");
            for (AreaNode node : path) {
                int knownLevel = levels.indexOf(StringUtils.defaultString(node.getLevel()));
                level = knownLevel >= 0 ? knownLevel - 1 : level + 1;
            }
            if (level < 0 || level > 3) {
                DEException.throwException(Translator.get("i18n_geo_parent_unsupported"));
            }
            int prefixLength = 3 + level * 2;
            int codeLength = level == 3 ? 11 : 9;
            if (parentCode.length() < prefixLength || code.length() != codeLength
                    || !code.startsWith(parentCode.substring(0, prefixLength))) {
                DEException.throwException(Translator.get("i18n_geo_parent_mismatch"));
            }
        } else {
            // 非中国区域沿用前端按父码和树深度自动生成的编码
            String prefix = parentCode.replaceAll("(\\d{3})(0+)$", "$1") + (path.size() - 1);
            if (prefix.length() >= 9) {
                DEException.throwException(Translator.get("i18n_geo_parent_unsupported"));
            }
            if (!StringUtils.equals(code, StringUtils.rightPad(prefix, 9, '0'))) {
                DEException.throwException(Translator.get("i18n_geo_parent_mismatch"));
            }
        }
    }

    /**
     * 查找真实树路径，同时确认内置区域和自定义区域的父级存在
     */
    private List<AreaNode> findGeoPath(AreaNode node, String pid) {
        if (StringUtils.equals(node.getId(), pid)) {
            return new ArrayList<>(List.of(node));
        }
        if (node.getChildren() != null) {
            for (AreaNode child : node.getChildren()) {
                List<AreaNode> path = findGeoPath(child, pid);
                if (path != null) {
                    path.add(0, node);
                    return path;
                }
            }
        }
        return null;
    }

    private String getDaoGeoCode(String code) {
        return StringUtils.startsWith(code, GEO_PREFIX) ? code : (GEO_PREFIX + code);
    }

    private String getBusiGeoCode(String code) {
        return StringUtils.startsWith(code, GEO_PREFIX) ? code.substring(GEO_PREFIX.length()) : code;
    }

    private File buildCustomGeoFile(String code) {
        return resolveCustomGeoFilePath(code).toFile();
    }

    public void validateCode(String code) {
        normalizeGeoCode(code);
    }

    public boolean isNumeric(String str) {
        for (int i = str.length(); --i >= 0; ) {
            int chr = str.charAt(i);
            if (chr < 48 || chr > 57)
                return false;
        }
        return true;
    }

    /**
     * 将GeoJSON文件中的每个feature的properties添加adcode字段，值为根据父级code生成的子级code，并将修改后的GeoJSON写入指定文件。
     * @param code    当前行政区划编码
     * @param geoJson 上传的GeoJSON内容
     * @param geoFile 目标文件，修改后的GeoJSON将写入此文件
     * @throws IOException 如果读取或写入文件时发生错误
     */
    private void addGeoJsonField(String code, JsonNode geoJson, File geoFile) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        ArrayNode features = (ArrayNode) geoJson.get("features");
        for (JsonNode feature : features) {
            ObjectNode featureObj = (ObjectNode) feature;
            JsonNode propertiesNode = featureObj.get("properties");
            ObjectNode properties;
            if (propertiesNode instanceof ObjectNode) {
                properties = (ObjectNode) propertiesNode;
            } else {
                properties = mapper.createObjectNode();
                featureObj.set("properties", properties);
            }
            properties.put("adcode", setChildAdcode(code));
        }
        writeJsonAtomically(mapper, geoJson, geoFile.toPath());
    }

    private String setChildAdcode(String code) {
        if (code.length() == 3) {
            return StringUtils.rightPad(code + "1", 9, '0');
        }
        String noTrailingZeros = StringUtils.stripEnd(code, "0");
        if (StringUtils.isBlank(noTrailingZeros)) {
            return StringUtils.rightPad("1", code.length(), '0');
        }
        if (noTrailingZeros.length() == 3) {
            return StringUtils.rightPad(noTrailingZeros + "1", 9, '0');
        }
        int lastDigit = noTrailingZeros.charAt(noTrailingZeros.length() - 1) - '0';
        if (lastDigit == 9) {
            throw new IllegalArgumentException("Hierarchy too deep");
        }
        String incremented = noTrailingZeros + (lastDigit + 1);
        return StringUtils.rightPad(incremented, 9, '0');
    }

    public boolean isChina(String code) {
        return StringUtils.startsWith(getBusiGeoCode(code), "156");
    }

    /**
     * 将前端提交的地名映射写入对应 GeoJSON 文件根节点 deMapping 字段。
     */
    public void placeNameMapping(String id, Map<String, String> req) {
        boolean customGeo = isCustomGeoCode(id);
        // 仅内置世界地图允许 000，上传地图仍遵循普通区域编码规则
        String normalizedId = normalizeGeoCode(id, !customGeo);
        validateMappingTarget(customGeo, normalizedId);

        // 同一地图的复制和修改串行执行，避免并发请求产生不完整文件
        Object fileLock = MAPPING_FILE_LOCKS.computeIfAbsent(
                mappingLockKey(customGeo, normalizedId), key -> new Object());
        synchronized (fileLock) {
            Path targetFile = customGeo
                    ? resolveCustomGeoFilePath(normalizedId)
                    : resolveBuiltinMapFilePath(normalizedId, true);
            Path sourceFile = resolveMappingSourceFile(customGeo, normalizedId, targetFile);
            if (!Files.isRegularFile(sourceFile, LinkOption.NOFOLLOW_LINKS)) {
                DEException.throwException("GeoJSON 文件不存在: " + id);
            }
            writeDeMappingToFile(sourceFile, targetFile, req);
        }
    }

    private void writeDeMappingToFile(Path sourceFile, Path targetFile, Map<String, String> req) {
        ObjectMapper mapper = new ObjectMapper();
        try {
            JsonNode root = mapper.readTree(sourceFile.toFile());
            validateGeoJson(root);
            validatePlaceNameMapping(root, req);
            ObjectNode objectNode = (ObjectNode) root;

            ObjectNode deMappingNode = mapper.createObjectNode();
            if (req != null && !req.isEmpty()) {
                req.forEach(deMappingNode::put);
            }
            objectNode.set("deMapping", deMappingNode);
            writeJsonAtomically(mapper, objectNode, targetFile);
        } catch (Exception e) {
            LogUtil.error(e.getMessage());
            DEException.throwException(e);
        }
    }

    /**
     * 内置地图从 map-origin 回退，历史上传地图从旧 map 目录回退
     */
    private Path resolveMappingSourceFile(boolean customGeo, String id, Path targetFile) {
        if (Files.isRegularFile(targetFile, LinkOption.NOFOLLOW_LINKS)) {
            return targetFile;
        }
        if (customGeo) {
            return resolveLegacyCustomGeoFilePath(id);
        }
        return resolveMapOriginFilePath(id);
    }

    private void validateMappingTarget(boolean customGeo, String id) {
        if (customGeo) {
            if (!coreAreaCustomRepository.existsById(getDaoGeoCode(id))) {
                DEException.throwException("上传地图不存在: " + id);
            }
            return;
        }
        if (!isWorld(id) && !areaRepository.existsById(id)) {
            DEException.throwException("内置地图不存在: " + id);
        }
    }

    private void validatePlaceNameMapping(JsonNode root, Map<String, String> req) {
        if (req == null || req.isEmpty()) {
            return;
        }
        int featureCount = root.path("features").size();
        if (req.size() > featureCount) {
            DEException.throwException("地名映射数量不能超过地图要素数量");
        }
        long totalLength = 0;
        for (Map.Entry<String, String> entry : req.entrySet()) {
            String key = entry.getKey();
            String value = entry.getValue();
            if (StringUtils.isBlank(key) || StringUtils.isBlank(value)
                    || key.length() > MAX_MAPPING_KEY_LENGTH
                    || value.length() > MAX_MAPPING_VALUE_LENGTH) {
                DEException.throwException("地名映射名称为空或长度超出限制");
            }
            totalLength += key.length() + value.length();
            if (totalLength > MAX_MAPPING_TOTAL_LENGTH) {
                DEException.throwException("地名映射内容超出限制");
            }
        }
    }

    private void writeJsonAtomically(ObjectMapper mapper, JsonNode root, Path targetFile) throws IOException {
        Path tempFile = Files.createTempFile(targetFile.getParent(), "." + targetFile.getFileName(), ".tmp");
        try {
            // 使用紧凑格式避免地名映射导致大体积 GeoJSON 显著膨胀
            mapper.writeValue(tempFile.toFile(), root);
            try {
                Files.move(tempFile, targetFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                // 同目录不支持原子移动时仍使用单次替换，避免直接截断原文件
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    private String mappingLockKey(boolean customGeo, String id) {
        return (customGeo ? "geo:" : "map:") + id;
    }

    /**
     * 拒绝危险文件名并限制上传后缀为 JSON
     */
    private void validateGeoUploadFile(MultipartFile file) {
        if (ObjectUtils.isEmpty(file) || file.isEmpty()) {
            DEException.throwException("geometry file is require");
        }

        String filename = file.getOriginalFilename();
        FileUtils.validateUploadFilename(filename);
        String suffix = FileUtils.getExtensionName(filename);
        if (!StringUtils.equalsIgnoreCase("json", suffix)) {
            DEException.throwException("仅支持json格式文件");
        }
    }

    /**
     * 上传的地图文件内容必须是可解析的 GeoJSON
     */
    private JsonNode parseGeoJson(MultipartFile file) {
        ObjectMapper mapper = new ObjectMapper();
        try {
            JsonNode geoJson = mapper.readTree(file.getInputStream());
            validateGeoJson(geoJson);
            return geoJson;
        } catch (IOException e) {
            LogUtil.error(e.getMessage());
            DEException.throwException("GeoJSON 文件内容无效");
            return null;
        }
    }

    private void writeGeoJsonToFile(JsonNode geoJson, File geoFile) throws IOException {
        ObjectMapper mapper = new ObjectMapper();
        writeJsonAtomically(mapper, geoJson, geoFile.toPath());
    }

    /**
     * GeoJSON 内容写入风险 仅允许标准 FeatureCollection 结构
     */
    private void validateGeoJson(JsonNode geoJson) {
        if (!(geoJson instanceof ObjectNode)) {
            DEException.throwException("GeoJSON 根节点不是对象");
        }
        JsonNode type = geoJson.get("type");
        if (type == null || !type.isTextual() || !StringUtils.equals(FEATURE_COLLECTION, type.asText())) {
            DEException.throwException("仅支持 FeatureCollection 格式 GeoJSON");
        }
        JsonNode features = geoJson.get("features");
        if (!(features instanceof ArrayNode)) {
            DEException.throwException("GeoJSON features 必须是数组");
        }
        for (JsonNode feature : features) {
            validateGeoJsonFeature(feature);
        }
    }

    /**
     * 校验地图文件内容 GeoJSON 做 FeatureCollection 校验
     */
    private void validateGeoJsonFeature(JsonNode feature) {
        if (!(feature instanceof ObjectNode)) {
            DEException.throwException("GeoJSON feature 必须是对象");
        }
        JsonNode type = feature.get("type");
        if (type == null || !type.isTextual() || !StringUtils.equals(FEATURE, type.asText())) {
            DEException.throwException("GeoJSON feature 类型无效");
        }
        JsonNode geometry = feature.get("geometry");
        validateGeoJsonGeometry(geometry);
        JsonNode properties = feature.get("properties");
        if (properties != null && !properties.isNull() && !(properties instanceof ObjectNode)) {
            DEException.throwException("GeoJSON properties 必须是对象");
        }
    }

    /**
     * 校验 GeoJSON 里每个 Feature.geometry 是否合法
     */
    private void validateGeoJsonGeometry(JsonNode geometry) {
        if (!(geometry instanceof ObjectNode)) {
            DEException.throwException("GeoJSON geometry 必须是对象");
        }
        JsonNode type = geometry.get("type");
        if (type == null || !type.isTextual() || !GEOJSON_GEOMETRY_TYPES.contains(type.asText())) {
            DEException.throwException("GeoJSON geometry 类型无效");
        }
        if (StringUtils.equals(GEOMETRY_COLLECTION, type.asText())) {
            JsonNode geometries = geometry.get("geometries");
            if (!(geometries instanceof ArrayNode)) {
                DEException.throwException("GeoJSON geometries 必须是数组");
            }
            for (JsonNode item : geometries) {
                validateGeoJsonGeometry(item);
            }
            return;
        }
        JsonNode coordinates = geometry.get("coordinates");
        if (!(coordinates instanceof ArrayNode)) {
            DEException.throwException("GeoJSON coordinates 必须是数组");
        }
    }

    /**
     * 区域编码只允许 geo_ 前缀加受控长度数字或纯受控长度数字
     */
    private String normalizeGeoCode(String code) {
        return normalizeGeoCode(code, false);
    }

    private String normalizeGeoCode(String code, boolean allowWorld) {
        if (StringUtils.isBlank(code)) {
            DEException.throwException("区域编码不能为空");
        }
        String busiGeoCode = getBusiGeoCode(code);
        if (!GEO_CODE_PATTERN.matcher(busiGeoCode).matches()
                || (!allowWorld && StringUtils.equals(countryCodeOfValidated(busiGeoCode), WORLD.getId()))) {
            DEException.throwException("有效区域编码只能是3位、9位或11位数字");
        }
        return busiGeoCode;
    }

    private String countryCodeOfValidated(String code) {
        return code.substring(0, 3);
    }

    /**
     * 规范化目标路径并确认文件始终位于地图目录内
     */
    private Path resolveCustomGeoFilePath(String code) {
        String id = normalizeGeoCode(code);
        return resolveWritableGeoFilePath(StaticResourceConstants.CUSTOM_MAP_DIR, id);
    }

    private Path resolveBuiltinMapFilePath(String code, boolean allowWorld) {
        String id = normalizeGeoCode(code, allowWorld);
        return resolveWritableGeoFilePath(StaticResourceConstants.MAP_DIR, id);
    }

    private Path resolveWritableGeoFilePath(String baseDir, String id) {
        Path basePath = Paths.get(baseDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(basePath);
            Path realBasePath = basePath.toRealPath();
            Path countryPath = realBasePath.resolve(countryCodeOfValidated(id)).normalize();
            if (!countryPath.startsWith(realBasePath)) {
                DEException.throwException("非法地图文件路径");
            }
            Files.createDirectories(countryPath);
            Path realCountryPath = countryPath.toRealPath();
            if (!realCountryPath.startsWith(realBasePath)) {
                DEException.throwException("非法地图文件路径");
            }
            Path targetPath = realCountryPath.resolve(id + ".json").normalize();
            if (!targetPath.startsWith(realCountryPath) || Files.isSymbolicLink(targetPath)) {
                DEException.throwException("非法地图文件路径");
            }
            return targetPath;
        } catch (IOException e) {
            LogUtil.error(e.getMessage());
            DEException.throwException(e);
            return null;
        }
    }

    private Path resolveMapOriginFilePath(String code) {
        String id = normalizeGeoCode(code, true);
        return resolveReadableGeoFilePath(StaticResourceConstants.MAP_ORIGIN_DIR, id);
    }

    private Path resolveLegacyCustomGeoFilePath(String code) {
        String id = normalizeGeoCode(code);
        return resolveReadableGeoFilePath(StaticResourceConstants.MAP_DIR, id);
    }

    private Path resolveReadableGeoFilePath(String baseDir, String id) {
        Path basePath = Paths.get(baseDir).toAbsolutePath().normalize();
        Path targetPath = basePath.resolve(countryCodeOfValidated(id)).resolve(id + ".json").normalize();
        if (!targetPath.startsWith(basePath) || Files.isSymbolicLink(targetPath)) {
            DEException.throwException("非法地图文件路径");
        }
        if (!Files.exists(targetPath, LinkOption.NOFOLLOW_LINKS)) {
            return targetPath;
        }
        try {
            // 读取源文件时解析真实路径，阻止中间目录符号链接跳出地图目录
            Path realBasePath = basePath.toRealPath();
            Path realTargetPath = targetPath.toRealPath();
            if (!realTargetPath.startsWith(realBasePath)
                    || !Files.isRegularFile(realTargetPath, LinkOption.NOFOLLOW_LINKS)) {
                DEException.throwException("非法地图文件路径");
            }
            return realTargetPath;
        } catch (IOException e) {
            LogUtil.error(e.getMessage());
            DEException.throwException(e);
            return null;
        }
    }

    private void deleteGeoFile(Path file) {
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            LogUtil.error(e.getMessage());
            // 文件删除失败时终止事务，避免接口静默返回成功
            DEException.throwException("删除地图文件失败: " + file.getFileName());
        }
    }

    private boolean isCustomGeoCode(String code) {
        return StringUtils.startsWith(code, GEO_PREFIX);
    }

    private boolean isWorld(String code) {
        return StringUtils.equals(getBusiGeoCode(code), WORLD.getId());
    }
}
