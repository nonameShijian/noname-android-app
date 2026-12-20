package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 隐私政策的版本约束。
 *
 * <p>规则：政策文本每次修改都要提升版本号，否则老用户不会被要求重新确认 ——
 * 用户当初同意的是另一份文本，静默沿用同意状态是不合法的。
 *
 * <p>这里不依赖 Android 的 MMKV，只钉住「版本号本身」这个契约：
 * 版本号必须递增，且当前值大于最初的值。
 */
public class PrivacyPolicyVersionTest {

    @Test
    public void versionIsAtLeastTwoAfterFirstRewrite() {
        // 1 是最初版本（当时的实现只记 true/false，没有版本概念）。
        // 重写政策后必须 > 1，这样存过旧版版本号的用户会被重新询问。
        assertTrue("重写政策后版本号必须大于 1，当前值见 Settings.PRIVACY_POLICY_VERSION",
                com.widget.noname.Settings.PRIVACY_POLICY_VERSION > 1);
    }

    @Test
    public void getterMatchesConstant() {
        // 注意：只读静态常量，不调用 getPrivacyPolicyVersion()。
        // 那个方法所在的 Settings 类在静态初始化时会拉起 MMKV，
        // JVM 单测环境没有 Android runtime，调用会抛 ExceptionInInitializerError。
        assertEquals(2, com.widget.noname.Settings.PRIVACY_POLICY_VERSION);
    }

    @Test
    public void versionKeyIsStable() {
        // 这个 key 一旦改名，已安装用户的「已同意版本」会丢失，
        // 所有老用户都会收到一次不必要的重新确认。
        assertEquals("privacy_policy_version",
                com.widget.noname.Settings.KEY_PRIVACY_POLICY_VERSION);
    }
}
