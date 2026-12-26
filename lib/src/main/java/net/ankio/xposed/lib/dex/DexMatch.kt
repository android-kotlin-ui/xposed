/*
 * Copyright (c) 2026 ankio(ankio@ankio.net)
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.ankio.xposed.lib.dex

import net.ankio.xposed.lib.dex.model.Clazz
import net.ankio.xposed.lib.dex.model.ClazzField
import net.ankio.xposed.lib.dex.model.ClazzMethod
import net.ankio.xposed.lib.dex.result.MethodResult
import org.jf.dexlib2.AccessFlags
import org.jf.dexlib2.dexbacked.DexBackedClassDef
import org.jf.dexlib2.dexbacked.DexBackedMethod
import java.lang.reflect.Modifier

/**
 * Dex 匹配与类型转换的内部扩展函数集合。
 *
 * 供 [Dex] 在扫描 APK 时匹配类、字段、方法，不对外直接使用。
 */

/** dex 访问标志：接口 */
private const val ACC_INTERFACE = 0x200

/** dex 访问标志：抽象 */
private const val ACC_ABSTRACT = 0x400

/** dex 访问标志：枚举 */
private const val ACC_ENUM = 0x4000

/**
 * 将 dex 类定义转换为 Java 全限定类名。
 *
 * @param classDef dex 类定义
 * @return 例如 `com.example.Foo`
 */
internal fun dexClassName(classDef: DexBackedClassDef): String =
    classDef.type.substring(1, classDef.type.length - 1).replace('/', '.')

/**
 * 将 dex 类型描述符转换为 Java 类型名。
 *
 * @param descriptor dex 类型描述符，例如 `Ljava/lang/String;`、`I`、`[I`
 * @return Java 类型全名，例如 `java.lang.String`、`int`、`int[]`
 */
internal fun dexTypeToJava(descriptor: String): String =
    when (descriptor.firstOrNull()) {
        'Z' -> "boolean"
        'B' -> "byte"
        'S' -> "short"
        'C' -> "char"
        'I' -> "int"
        'J' -> "long"
        'F' -> "float"
        'D' -> "double"
        'V' -> "void"
        '[' -> dexTypeToJava(descriptor.substring(1)) + "[]"
        'L' -> descriptor.substring(1, descriptor.length - 1).replace('/', '.')
        else -> descriptor
    }

/**
 * 判断当前规则是否需要匹配枚举常量名。
 *
 * 混淆后 dex 字段名与枚举常量名不同，常量名只能加载类之后读取，是唯一需要反射的条件。
 */
internal fun Clazz.matchesEnumConstants(): Boolean = type == "enum" && fields.isNotEmpty()

/**
 * 换算成 [java.lang.reflect.Method.getModifiers] 的值。
 *
 * dex 用独立标志位表示 `synchronized` 方法，反射会把它折算回 [Modifier.SYNCHRONIZED] 并去掉高 16 位。
 */
private fun DexBackedMethod.javaModifiers(): Int {
    val synchronized =
        if (AccessFlags.DECLARED_SYNCHRONIZED.isSet(accessFlags)) Modifier.SYNCHRONIZED else 0
    return (accessFlags or synchronized) and 0xffff
}

/**
 * 根据 dex 访问标志判断类是否满足 [type] 约束。
 *
 * @param type 类种类，见 [Clazz.type]
 * @return 是否匹配
 */
internal fun DexBackedClassDef.matchesDexClassType(type: String): Boolean {
    if (type.isEmpty()) return true
    val flags = accessFlags
    return when (type) {
        "interface" -> flags and ACC_INTERFACE != 0
        "abstract" -> flags and ACC_ABSTRACT != 0
        "enum" -> flags and ACC_ENUM != 0
        else -> true
    }
}

/**
 * 判断 dex 中是否存在满足 [field] 规则的字段。
 *
 * @param field 字段匹配规则
 * @return 是否存在匹配字段
 */
internal fun DexBackedClassDef.matchesDexField(field: ClazzField): Boolean {
    if (field.name.isEmpty() && field.type.isEmpty()) return false
    return fields.any { f ->
        val matchName = field.name.isEmpty() || f.name == field.name
        val matchType = field.type.isEmpty() || dexTypeToJava(f.type) == field.type
        matchName && matchType
    }
}

/**
 * 判断 dex 方法是否满足 [rule] 规则。
 *
 * @param rule 方法匹配规则
 * @return 是否匹配
 */
internal fun DexBackedMethod.matchesDexMethodRule(rule: ClazzMethod): Boolean {
    val dexName = if (rule.name == "constructor") "<init>" else rule.name
    if (rule.name.isNotEmpty() && name != dexName) return false
    if (rule.regex.isNotEmpty() && !Regex(rule.regex).matches(name)) return false
    if (rule.modifiers.isNotEmpty() && javaModifiers().toString() != rule.modifiers) return false
    if (rule.returnType.isNotEmpty() && rule.name != "constructor") {
        if (dexTypeToJava(returnType) != rule.returnType) return false
    }
    if (rule.parameters.isNotEmpty()) {
        if (parameterTypes.size != rule.parameters.size) return false
        if (!parameterTypes.mapIndexed { index, param ->
                dexTypeToJava(param) == rule.parameters[index].type
            }.all { it }) {
            return false
        }
    }
    if (rule.strings.isNotEmpty()) {
        val strings = getStrings()
        if (!rule.strings.all { required -> strings.any { it == required } }) return false
    }
    return true
}

/**
 * 用 dex 元数据检查 [rule] 的类级条件（种类、字段、字符串），方法由 [buildMethodResultsFromDex] 匹配。
 *
 * @param rule 类查找规则
 * @return 是否通过 dex 层预检
 */
internal fun DexBackedClassDef.passesDexPreCheck(rule: Clazz): Boolean {
    if (!matchesDexClassType(rule.type)) return false
    if (!rule.matchesEnumConstants() && !rule.fields.all { matchesDexField(it) }) return false
    if (rule.strings.isNotEmpty()) {
        val strings = getStrings()
        if (!rule.strings.all { required -> strings.any { it == required } }) return false
    }
    return true
}

/**
 * 在 dex 中查找满足 [rule] 的方法并返回结果。
 *
 * @param rule 方法匹配规则
 * @return 匹配成功时返回 [MethodResult]，否则返回 `null`
 */
internal fun DexBackedClassDef.findMethodOnDex(rule: ClazzMethod): MethodResult? {
    val className = dexClassName(this)
    for (method in methods) {
        if (!method.matchesDexMethodRule(rule)) continue
        val methodName = if (rule.name == "constructor") className else method.name
        return MethodResult(methodName)
    }
    return null
}

/**
 * 为规则中所有方法规则构建 dex 层查找结果。
 *
 * @param rule 类查找规则
 * @return 全部方法命中时返回结果映射；任一方法未命中返回 `null`
 */
internal fun DexBackedClassDef.buildMethodResultsFromDex(rule: Clazz): HashMap<String, MethodResult>? {
    if (rule.methods.isEmpty()) return hashMapOf()
    val results = HashMap<String, MethodResult>()
    for (methodRule in rule.methods) {
        val found = findMethodOnDex(methodRule) ?: return null
        if (methodRule.findName.isNotEmpty()) {
            results[methodRule.findName] = found
        }
    }
    return results
}
