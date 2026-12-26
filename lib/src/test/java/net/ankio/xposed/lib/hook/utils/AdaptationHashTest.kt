package net.ankio.xposed.lib.hook.utils

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** 规则任一字段或目标 APK 变化，都必须让适配缓存失效 */
class AdaptationHashTest {
    private val rule = Clazz("A", nameRule = "com.a.Old", methods = listOf(ClazzMethod(name = "x")))
    private fun hash(rule: Clazz, path: String = "/data/app/1/base.apk") =
        AdaptationUtils.computeRulesHash(listOf(rule), path)

    @Test fun changesWithEveryRuleFieldAndApk() {
        assertEquals(hash(rule), hash(rule.copy()))
        listOf(
            rule.copy(name = "B"),
            rule.copy(nameRule = "com.a.New"),
            rule.copy(type = "interface"),
            rule.copy(strings = listOf("s")),
            rule.copy(fields = listOf(ClazzField("f"))),
            rule.copy(methods = listOf(ClazzMethod(name = "x", regex = "r"))),
        ).forEach { assertNotEquals(it.toString(), hash(rule), hash(it)) }
        assertNotEquals(hash(rule), hash(rule, "/data/app/2/base.apk"))
    }
}
