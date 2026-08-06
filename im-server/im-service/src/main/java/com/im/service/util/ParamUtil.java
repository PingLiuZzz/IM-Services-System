package com.im.service.util;

/**
 * 从 Map 中安全提取 Long 值，兼容 String 和 Number 两种类型。
 * Jackson Long→String 序列化后，前端回传的 ID 是字符串。
 */
public final class ParamUtil {

    private ParamUtil() {}

    public static Long getLong(java.util.Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) return null;
        if (val instanceof Number num) return num.longValue();
        if (val instanceof String str) return Long.parseLong(str);
        throw new IllegalArgumentException("参数 " + key + " 无法转为 Long: " + val.getClass().getName());
    }

    public static Integer getInt(java.util.Map<String, Object> map, String key) {
        Object val = map.get(key);
        if (val == null) return null;
        if (val instanceof Number num) return num.intValue();
        if (val instanceof String str) return Integer.parseInt(str);
        throw new IllegalArgumentException("参数 " + key + " 无法转为 Integer: " + val.getClass().getName());
    }
}
