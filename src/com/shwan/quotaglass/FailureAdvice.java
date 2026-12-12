package com.shwan.quotaglass;

import com.shwan.quotaglass.core.QuotaSnapshot;
import com.shwan.quotaglass.data.LegacyQuotaMapper;

public final class FailureAdvice {

    static String key(QuotaSnapshot.Error e) {
        return LegacyQuotaMapper.errorKey(e);
    }

    static String message(QuotaSnapshot.Error e) {
        switch (e) {
            case NONE:
                return "查询成功";
            case NETWORK:
                return "网络连接失败";
            case TIMEOUT:
                return "查询超时";
            case AUTHENTICATION:
                return "登录会话不可用，请重新连接";
            case ACCESS_BLOCKED:
                return "账号无权读取或网络验证阻止了查询";
            case RATE_LIMITED:
                return "查询被限流，下个周期再试";
            case SERVER:
                return "额度接口暂时不可用";
            case PAYLOAD:
                return "无法读取额度响应";
            case UNSUPPORTED:
                return "账号未返回可读取的 Work / Codex 额度";
            default:
                return "查询失败：网络、登录或接口不可用";
        }
    }

    static String hint(String k) {
        switch (k) {
            case "missing":
                return "请连接账号";
            case "auth":
            case "expired":
            case "unknown":
                return "请重新连接账号";
            case "network":
            case "timeout":
                return "检查网络后重试";
            case "blocked":
                return "检查账号权限或导出诊断";
            case "limited":
                return "请稍后重试";
            default:
                return "请导出诊断";
        }
    }

    static String action(String k) {
        return k.equals("missing")
                ? "连接账号"
                : (k.equals("auth") || k.equals("expired") || k.equals("unknown"))
                        ? "重新登录"
                        : k.equals("network") || k.equals("timeout") ? "重试" : "查看 / 导出诊断";
    }
}
