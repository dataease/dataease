package io.dataease.utils;

import io.dataease.constant.XpackSettingConstants;

import java.util.List;

public class SystemSettingUtils {

    public static boolean xpackSetting(String pkey) {

        List<String> xpackSettingList = List.of(XpackSettingConstants.AUTO_CREATE_USER,
                XpackSettingConstants.LOG_LIVE_TIME,
                XpackSettingConstants.PLATFORM_OID,
                XpackSettingConstants.DIP,
                XpackSettingConstants.PVP,
                XpackSettingConstants.ALLOW_SELF_MODIFY_PWD,
                XpackSettingConstants.PLATFORM_RID,
                XpackSettingConstants.DEFAULT_LOGIN,
                XpackSettingConstants.LOCAL_LOGIN_SCOPE,
                XpackSettingConstants.THRESHOLD_LOG_LIVE_TIME,
                XpackSettingConstants.DATA_FILLING_LOG_LIVE_TIME,
                XpackSettingConstants.EMBEDDED_EXPORT_MODE,
                XpackSettingConstants.LOGIN_LIMIT,
                XpackSettingConstants.LOGIN_LIMIT_RATE,
                XpackSettingConstants.LOGIN_LIMIT_TIME,
                XpackSettingConstants.THRESHOLD_LIMIT,
                XpackSettingConstants.SPREADSHEET_QUERY_LIMIT);
        return xpackSettingList.contains(pkey);
    }
}
