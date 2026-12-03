package com.office.common.utils;

/**
 * 敏感信息脱敏工具。
 *
 * <p>日志、操作记录输出前必须调用，防止密码、手机号等敏感字段泄露，
 * 见《07-编码规范》第 2.6 节。</p>
 */
public final class DesensitizeUtils {

    private DesensitizeUtils() {
    }

    /**
     * 手机号脱敏：138****1234。
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return "";
        }
        return phone.replaceAll("(\\d{3})\\d{4}(\\d{4})", "$1****$2");
    }

    /**
     * 邮箱脱敏：zh***@example.com。
     */
    public static String maskEmail(String email) {
        if (email == null || !email.contains("@")) {
            return "";
        }
        int atIndex = email.indexOf('@');
        String prefix = email.substring(0, atIndex);
        String masked = prefix.length() <= 2
                ? (prefix.isEmpty() ? "*" : prefix.charAt(0) + "*")
                : prefix.substring(0, 2) + "***";
        return masked + email.substring(atIndex);
    }

    /**
     * 姓名脱敏：张*三。
     */
    public static String maskName(String name) {
        if (name == null || name.isEmpty()) {
            return "";
        }
        if (name.length() == 1) {
            return "*";
        }
        if (name.length() == 2) {
            return name.charAt(0) + "*";
        }
        return name.charAt(0) + "*".repeat(name.length() - 2) + name.charAt(name.length() - 1);
    }

    /**
     * 身份证号脱敏：110***********1234。
     */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.length() < 8) {
            return "";
        }
        return idCard.replaceAll("(\\d{3})\\d+(\\d{4})", "$1***********$2");
    }

    /**
     * 银行卡号脱敏：6222********1234。
     */
    public static String maskBankCard(String cardNo) {
        if (cardNo == null || cardNo.length() < 8) {
            return "";
        }
        return cardNo.replaceAll("(\\d{4})\\d+(\\d{4})", "$1********$2");
    }
}
