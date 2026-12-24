package io.dataease.system.server;

import io.dataease.api.system.SysParameterApi;
import io.dataease.api.system.request.OnlineMapEditor;
import io.dataease.api.system.request.SQLBotConfigCreator;
import io.dataease.api.system.vo.SQLBotConfigVO;
import io.dataease.api.system.vo.SettingItemVO;
import io.dataease.api.system.vo.ShareBaseVO;
import io.dataease.constant.XpackSettingConstants;
import io.dataease.i18n.LanguageUtils;
import io.dataease.system.dao.auto.entity.CoreSysSetting;
import io.dataease.system.manage.SysParameterManage;
import io.dataease.utils.ImageContentGuard;
import jakarta.annotation.Resource;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/sysParameter")
public class SysParameterServer implements SysParameterApi {

    @Resource
    private SysParameterManage sysParameterManage;

    @Override
    public String singleVal(String key) {
        return sysParameterManage.singleVal(key);
    }

    @Override
    public void saveOnlineMap(OnlineMapEditor editor) {
        sysParameterManage.saveOnlineMap(editor);
    }

    @Override
    public OnlineMapEditor queryOnlineMap() {
        return sysParameterManage.queryOnlineMap(null);
    }

    @Override
    public OnlineMapEditor queryOnlineMapByMapType(String type) {
        return sysParameterManage.queryOnlineMap(type);
    }

    @Override
    public List<SettingItemVO> queryBasicSetting() {
        String key = "basic.";
        List<CoreSysSetting> coreSysSettings = sysParameterManage.groupList(key);
        return sysParameterManage.convert(coreSysSettings);
    }

    @Override
    public void saveBasicSetting(List<SettingItemVO> settingItemVOS) {
        sysParameterManage.saveBasic(settingItemVOS);
    }

    @Override
    public Integer RequestTimeOut() {
        int frontTimeOut = 60;
        List<SettingItemVO> settingItemVOS = queryBasicSetting();
        for (SettingItemVO settingItemVO : settingItemVOS) {
            if (StringUtils.isNotBlank(settingItemVO.getPkey()) && settingItemVO.getPkey().equalsIgnoreCase(XpackSettingConstants.Front_Time_Out) && StringUtils.isNotBlank(settingItemVO.getPval())) {
                frontTimeOut = Integer.parseInt(settingItemVO.getPval());
            }
        }
        return frontTimeOut;
    }

    @Override
    public Map<String, Object> defaultSettings() {
        Map<String, Object> map = new HashMap<>();
        map.put(XpackSettingConstants.DEFAULT_SORT, "1");
        map.put(XpackSettingConstants.EMBEDDED_EXPORT_MODE, "sync");
        map.put("image.maxFileSizeMb", ImageContentGuard.maxFileSizeMb());

        List<SettingItemVO> settingItemVOS = queryBasicSetting();
        for (SettingItemVO settingItemVO : settingItemVOS) {
            if (StringUtils.isNotBlank(settingItemVO.getPkey()) && settingItemVO.getPkey().equalsIgnoreCase(XpackSettingConstants.DEFAULT_SORT) && StringUtils.isNotBlank(settingItemVO.getPval())) {
                map.put(XpackSettingConstants.DEFAULT_SORT, settingItemVO.getPval());
            }
            if (StringUtils.isNotBlank(settingItemVO.getPkey()) && settingItemVO.getPkey().equalsIgnoreCase(XpackSettingConstants.DEFAULT_OPEN) && StringUtils.isNotBlank(settingItemVO.getPval())) {
                // Older installs seeded this setting with boolean strings.
                String defaultOpen = switch (settingItemVO.getPval()) {
                    case "true" -> "1";
                    case "false" -> "0";
                    default -> settingItemVO.getPval();
                };
                map.put(XpackSettingConstants.DEFAULT_OPEN, defaultOpen);
            }
            if (StringUtils.isNotBlank(settingItemVO.getPkey()) && settingItemVO.getPkey().equalsIgnoreCase(XpackSettingConstants.EMBEDDED_EXPORT_MODE) && StringUtils.isNotBlank(settingItemVO.getPval())) {
                map.put(XpackSettingConstants.EMBEDDED_EXPORT_MODE, settingItemVO.getPval());
            }
        }
        return map;
    }

    @Override
    public List<Object> ui() {
        return sysParameterManage.getUiList();
    }

    @Override
    public Integer defaultLogin() {
        return sysParameterManage.defaultLogin();
    }

    @Override
    public ShareBaseVO shareBase() {
        return sysParameterManage.shareBase();
    }

    @Override
    public Map<String, String> i18nOptions() {
        return LanguageUtils.customOptions();
    }

    @Override
    public SQLBotConfigVO sqlBotConfig() {
        String key = "sqlbot.";
        List<CoreSysSetting> coreSysSettings = sysParameterManage.groupList(key);
        if (CollectionUtils.isNotEmpty(coreSysSettings)) {
            SQLBotConfigVO vo = new SQLBotConfigVO();
            coreSysSettings.forEach(sysSetting -> {
                if (sysSetting.getPkey().equalsIgnoreCase(key + "domain")) {
                    vo.setDomain(sysSetting.getPval());
                } else if (sysSetting.getPkey().equalsIgnoreCase(key + "id")) {
                    vo.setId(sysSetting.getPval());
                } else if (sysSetting.getPkey().equalsIgnoreCase(key + "enabled")) {
                    vo.setEnabled(StringUtils.isNotBlank(sysSetting.getPval()) && StringUtils.equalsIgnoreCase(sysSetting.getPval(), "true"));
                } else if (sysSetting.getPkey().equalsIgnoreCase(key + "valid")) {
                    vo.setValid(StringUtils.isNotBlank(sysSetting.getPval()) && StringUtils.equalsIgnoreCase(sysSetting.getPval(), "true"));
                }
            });
            return vo;
        }
        return null;
    }

    @Override
    public void saveSqlBotConfig(SQLBotConfigCreator creator) {
        sysParameterManage.saveSqlBotConfig(creator);
    }

}
