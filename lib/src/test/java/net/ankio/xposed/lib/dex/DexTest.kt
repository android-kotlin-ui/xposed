package net.ankio.xposed.lib.dex

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod
import net.ankio.xposed.lib.dex.result.ClazzResult
import org.jf.dexlib2.AccessFlags
import org.jf.dexlib2.Opcode
import org.jf.dexlib2.Opcodes
import org.jf.dexlib2.immutable.ImmutableClassDef
import org.jf.dexlib2.immutable.ImmutableField
import org.jf.dexlib2.immutable.ImmutableMethod
import org.jf.dexlib2.immutable.ImmutableMethodImplementation
import org.jf.dexlib2.immutable.ImmutableMethodParameter
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction10x
import org.jf.dexlib2.immutable.instruction.ImmutableInstruction21c
import org.jf.dexlib2.immutable.reference.ImmutableStringReference
import org.jf.dexlib2.writer.io.FileDataStore
import org.jf.dexlib2.writer.pool.DexPool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.Modifier
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 混淆后字段名与常量名不同，只能靠反射取常量名 */
enum class Color { RED, GREEN }

/** 用 dexlib2 现场生成 APK，验证每一种规则条件都真正参与匹配 */
class DexTest {
    @get:Rule val tmp = TemporaryFolder()
    private lateinit var apk: File

    private fun method(owner: String, name: String, params: List<String>, ret: String, vararg strings: String, flags: Int = AccessFlags.PUBLIC.value) =
        ImmutableMethod(
            owner, name, params.map { ImmutableMethodParameter(it, emptySet(), null) }, ret,
            flags, null, null,
            ImmutableMethodImplementation(
                params.size + 2,
                strings.map { ImmutableInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference(it)) } +
                    ImmutableInstruction10x(Opcode.RETURN_VOID),
                null, null,
            ),
        )

    private fun clazz(type: String, flags: Int, methods: List<ImmutableMethod>, vararg fields: String) =
        ImmutableClassDef(
            type, flags, "Ljava/lang/Object;", null, null, null,
            fields.map { ImmutableField(type, it, "Ljava/lang/String;", AccessFlags.PUBLIC.value, null, emptySet(), emptySet()) },
            methods,
        )

    private fun dex(vararg classes: ImmutableClassDef): ByteArray {
        val file = tmp.newFile()
        val pool = DexPool(Opcodes.getDefault())
        classes.forEach(pool::internClass)
        pool.writeTo(FileDataStore(file))
        return file.readBytes()
    }

    @Before fun buildApk() {
        val str = "Ljava/lang/String;"
        val a = "La/a;"
        val b = "La/b;"
        apk = tmp.newFile("test.apk")
        ZipOutputStream(apk.outputStream()).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name)); zip.write(bytes); zip.closeEntry()
            }
            put("classes.dex", dex(
                clazz(a, AccessFlags.PUBLIC.value, listOf(
                    method(a, "<init>", listOf("I", str), "V"),
                    method(a, "aa", listOf(str), "V", "first"),
                    method(a, "bbb", listOf(str), "V", "second"),
                    method(a, "arr", listOf("[I"), "V"),
                    method(
                        a, "sync", listOf("J"), "V",
                        flags = AccessFlags.PUBLIC.value or AccessFlags.STATIC.value or AccessFlags.DECLARED_SYNCHRONIZED.value,
                    ),
                ), "id"),
            ))
            put("resources.arsc", byteArrayOf(1))
            put("classes2.dex", dex(
                clazz(b, AccessFlags.PUBLIC.value or AccessFlags.INTERFACE.value or AccessFlags.ABSTRACT.value, listOf(), "name"),
                clazz("L${Color::class.java.name.replace('.', '/')};", AccessFlags.PUBLIC.value or AccessFlags.ENUM.value, listOf(), "x", "y"),
            ))
        }
    }

    private fun find(vararg rules: Clazz) = Dex.findClazz(apk.path, javaClass.classLoader!!, rules.toList())
    private fun findMethod(rule: ClazzMethod) =
        find(Clazz("r", nameRule = "a.a", methods = listOf(rule.copy(findName = "m"))))["r"]?.methodResults?.get("m")?.methodName

    @Test fun classConditions() {
        assertEquals("a.a", find(Clazz("r", nameRule = "a\\.\\w"))["r"]?.clazzName)
        assertEquals("a.b", find(Clazz("r", nameRule = "a\\.\\w", type = "interface"))["r"]?.clazzName)
        assertEquals("a.b", find(Clazz("r", fields = listOf(ClazzField("name", "java.lang.String"))))["r"]?.clazzName)
        assertEquals("a.a", find(Clazz("r", strings = listOf("first", "second")))["r"]?.clazzName)
        assertEquals(emptyMap<String, ClazzResult>(), find(Clazz("r", strings = listOf("first", "missing"))))
        assertEquals("类名是整串匹配", emptyMap<String, ClazzResult>(), find(Clazz("r", nameRule = "a")))
    }

    @Test fun methodConditions() {
        val str = listOf(ClazzField(type = "java.lang.String"))
        assertEquals("aa", findMethod(ClazzMethod(parameters = str)))
        assertEquals("bbb", findMethod(ClazzMethod(parameters = str, regex = "\\w{3}")))
        assertEquals("bbb", findMethod(ClazzMethod(parameters = str, strings = listOf("second"))))
        assertEquals("arr", findMethod(ClazzMethod(parameters = listOf(ClazzField(type = "int[]")))))
        assertEquals(null, findMethod(ClazzMethod(parameters = str, regex = "never")))
        assertEquals(null, findMethod(ClazzMethod(name = "aa", returnType = "int")))
        assertEquals("构造函数返回类名", "a.a", findMethod(ClazzMethod(name = "constructor", parameters = listOf(ClazzField(type = "int"), str[0]))))
    }

    @Test fun modifiersEqualReflectionValue() {
        val publicStaticSynchronized = Modifier.PUBLIC or Modifier.STATIC or Modifier.SYNCHRONIZED
        assertEquals("sync", findMethod(ClazzMethod(modifiers = publicStaticSynchronized.toString())))
        assertEquals("aa", findMethod(ClazzMethod(modifiers = "1", parameters = listOf(ClazzField(type = "java.lang.String")))))
        assertEquals(null, findMethod(ClazzMethod(modifiers = "2")))
    }

    @Test fun enumIsMatchedByConstantNames() {
        fun enum(vararg names: String) = find(Clazz("r", type = "enum", fields = names.map { ClazzField(it) }))["r"]?.clazzName
        assertEquals(Color::class.java.name, enum("RED", "GREEN"))
        assertEquals(null, enum("RED", "BLUE"))
        assertEquals(Color::class.java.name, enum())
    }

    @Test fun duplicateRuleNamesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { find(Clazz("r"), Clazz("r", nameRule = "a.b")) }
    }

    @Test fun reportsProgressAndOmitsMissingRules() {
        val progress = mutableListOf<String>()
        val result = Dex.findClazz(
            apk.path,
            javaClass.classLoader!!,
            listOf(Clazz("A", nameRule = "a.a"), Clazz("none", nameRule = "no.such"), Clazz("B", nameRule = "a.b")),
        ) { found, total, name -> progress += "$found/$total $name" }
        assertEquals(setOf("A", "B"), result.keys)
        assertEquals(listOf("1/3 A", "2/3 B"), progress)
    }
}
