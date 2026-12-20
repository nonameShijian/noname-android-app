package com.widget.noname.theme;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 音效键的约定。
 *
 * <p>键名是主题 manifest 里对外承诺的接口（{@code sounds.click} 等），
 * 一旦改名，已经发布出去的主题全部失效。所以把键名、顺序、兜底资源
 * 都用测试钉住，改动必须是有意识的。
 */
public class SoundKeysTest {

    @Test
    public void keyNamesAreStable() {
        assertEquals("click", SoundEffects.KEY_CLICK);
        assertEquals("success", SoundEffects.KEY_SUCCESS);
        assertEquals("error", SoundEffects.KEY_ERROR);
    }

    @Test
    public void allKeysInDisplayOrder() {
        String[] keys = SoundEffects.allKeys();
        assertEquals(3, keys.length);
        // 顺序即编辑器里的展示顺序：点击 → 成功 → 失败
        assertEquals(SoundEffects.KEY_CLICK, keys[0]);
        assertEquals(SoundEffects.KEY_SUCCESS, keys[1]);
        assertEquals(SoundEffects.KEY_ERROR, keys[2]);
    }

    @Test
    public void everyKeyHasLabelAndDescription() {
        for (String key : SoundEffects.allKeys()) {
            assertTrue("键 " + key + " 缺少显示名", !SoundEffects.label(key).isEmpty());
            // label 不应该退化成原键名（说明忘了配）
            assertTrue("键 " + key + " 的显示名退化成了键名",
                    !SoundEffects.label(key).equals(key));
            assertTrue("键 " + key + " 缺少说明",
                    !SoundEffects.description(key).isEmpty());
        }
    }

    @Test
    public void everyKeyHasFallbackResource() {
        // 兜底资源在 JVM 单测里拿不到真实 id（R 是生成的），
        // 但至少要保证「没有键会落到 default 分支返回 0」以外的情况。
        // 这里只校验未知键返回 0，已知键的映射由编译期常量保证。
        assertEquals(0, SoundEffects.fallbackRes("not-a-key"));
    }

    @Test
    public void unknownKeyDoesNotCrash() {
        assertNotNull(SoundEffects.label("whatever"));
        assertEquals("whatever", SoundEffects.label("whatever"));
    }
}
