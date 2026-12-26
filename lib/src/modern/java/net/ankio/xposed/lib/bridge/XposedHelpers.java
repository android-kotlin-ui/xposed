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

package net.ankio.xposed.lib.bridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.libxposed.api.XposedInterface.HookHandle;

/**
 * 旧版 XposedHelpers 中常用的反射函数。
 *
 * <p>新版框架禁止模块调用 {@code de.robv.android.xposed}，所以由库自带。
 * 重载选择规则、异常类型与旧版一致（算法来自 XposedBridge 及其内置的 commons-lang3，均为 Apache-2.0）。</p>
 */
public final class XposedHelpers {
    /** 基本类型按拓宽顺序排列，见 {@link #cost} */
    private static final List<Class<?>> PRIMITIVES =
            Arrays.asList(byte.class, short.class, char.class, int.class, long.class, float.class, double.class);

    private static final Map<Class<?>, Class<?>> UNBOXED = Map.of(
            Byte.class, byte.class, Short.class, short.class, Character.class, char.class,
            Integer.class, int.class, Long.class, long.class, Float.class, float.class,
            Double.class, double.class, Boolean.class, boolean.class);

    /** 键为「类、方法名、各实参类型」 */
    private static final Map<List<Object>, Method> METHODS = new ConcurrentHashMap<>();

    private XposedHelpers() {
    }

    // ---------- 类 ----------

    public static Class<?> findClass(String className, ClassLoader classLoader) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException e) {
            throw new ClassNotFoundError(e);
        }
    }

    // ---------- 方法 ----------

    /** 最后一个参数是 {@link MethodHook}，前面是参数类型 */
    public static HookHandle findAndHookMethod(Class<?> clazz, String methodName, Object... parameterTypesAndCallback) {
        int count = parameterTypesAndCallback.length - 1;
        Class<?>[] types = Arrays.copyOf(parameterTypesAndCallback, count, Class[].class);
        try {
            return XposedBridge.hookMethod(
                    clazz.getDeclaredMethod(methodName, types), (MethodHook) parameterTypesAndCallback[count]);
        } catch (NoSuchMethodException e) {
            throw noSuchMethod(clazz, methodName, types);
        }
    }

    public static Object callMethod(Object obj, String methodName, Object... args) {
        return invoke(findMethodBestMatch(obj.getClass(), methodName, args), obj, args);
    }

    public static Object callStaticMethod(Class<?> clazz, String methodName, Object... args) {
        return invoke(findMethodBestMatch(clazz, methodName, args), null, args);
    }

    private static Object invoke(Method method, Object obj, Object[] args) {
        try {
            return method.invoke(obj, args);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        } catch (InvocationTargetException e) {
            throw new InvocationTargetError(e.getCause());
        }
    }

    public static Object newInstance(Class<?> clazz, Object... args) {
        Constructor<?> best = null;
        for (Constructor<?> constructor : clazz.getDeclaredConstructors()) {
            if (isBetter(constructor, best, args)) best = constructor;
        }
        if (best == null) throw noSuchMethod(clazz, "<init>", typesOf(args));
        best.setAccessible(true);
        try {
            return best.newInstance(args);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        } catch (InvocationTargetException e) {
            throw new InvocationTargetError(e.getCause());
        } catch (InstantiationException e) {
            throw new InstantiationError(e.getMessage());
        }
    }

    private static Method findMethodBestMatch(Class<?> clazz, String methodName, Object[] args) {
        Class<?>[] types = typesOf(args);
        List<Object> key = new ArrayList<>(types.length + 2);
        key.add(clazz);
        key.add(methodName);
        key.addAll(Arrays.asList(types));

        Method cached = METHODS.get(key);
        if (cached != null) return cached;

        Method best = null;
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                // 父类的私有方法不可见
                if (c != clazz && Modifier.isPrivate(method.getModifiers())) continue;
                if (method.getName().equals(methodName) && isBetter(method, best, args)) best = method;
            }
        }
        if (best == null) throw noSuchMethod(clazz, methodName, types);
        best.setAccessible(true);
        METHODS.put(key, best);
        return best;
    }

    // ---------- 重载选择 ----------

    /** candidate 能接收 args，且比 best 更贴近实参类型；相同时保留先找到的，即子类优先 */
    private static boolean isBetter(Executable candidate, Executable best, Object[] args) {
        Class<?>[] types = candidate.getParameterTypes();
        if (types.length != args.length) return false;
        for (int i = 0; i < args.length; i++) {
            if (!accepts(types[i], args[i])) return false;
        }
        return best == null || cost(types, args) < cost(best.getParameterTypes(), args);
    }

    private static boolean accepts(Class<?> type, Object arg) {
        if (!type.isPrimitive()) return arg == null || type.isInstance(arg);
        if (arg == null) return false;
        Class<?> from = UNBOXED.get(arg.getClass());
        if (from == type) return true;
        // char 不能由 byte、short 拓宽得到
        return from != null && from != boolean.class && type != boolean.class && type != char.class
                && PRIMITIVES.indexOf(from) < PRIMITIVES.indexOf(type);
    }

    private static float cost(Class<?>[] types, Object[] args) {
        float total = 0;
        for (int i = 0; i < args.length; i++) total += cost(types[i], args[i]);
        return total;
    }

    /** 拆箱和每级拓宽 0.1，每上溯一级父类 1，转为接口 0.25，null 转为引用类型 1.5 */
    private static float cost(Class<?> type, Object arg) {
        if (arg == null) return 1.5f;
        if (type.isPrimitive()) {
            Class<?> from = UNBOXED.get(arg.getClass());
            return 0.1f * (1 + PRIMITIVES.indexOf(type) - PRIMITIVES.indexOf(from));
        }
        float cost = 0;
        for (Class<?> c = arg.getClass(); c != type; c = c.getSuperclass()) {
            // 数组协变（Integer[] 传给 Object[]）不在父类链上
            if (c == null) return cost + 1.5f;
            if (type.isInterface()) return cost + 0.25f;
            cost++;
        }
        return cost;
    }

    private static Class<?>[] typesOf(Object[] args) {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) types[i] = args[i] == null ? null : args[i].getClass();
        return types;
    }

    // ---------- 字段 ----------

    public static Object getObjectField(Object obj, String fieldName) {
        return get(obj.getClass(), obj, fieldName);
    }

    public static Object getStaticObjectField(Class<?> clazz, String fieldName) {
        return get(clazz, null, fieldName);
    }

    public static double getDoubleField(Object obj, String fieldName) {
        try {
            return findField(obj.getClass(), fieldName).getDouble(obj);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        }
    }

    public static void setObjectField(Object obj, String fieldName, Object value) {
        try {
            findField(obj.getClass(), fieldName).set(obj, value);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        }
    }

    public static void setDoubleField(Object obj, String fieldName, double value) {
        try {
            findField(obj.getClass(), fieldName).setDouble(obj, value);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        }
    }

    private static Object get(Class<?> clazz, Object obj, String fieldName) {
        try {
            return findField(clazz, fieldName).get(obj);
        } catch (IllegalAccessException e) {
            throw illegalAccess(e);
        }
    }

    private static Field findField(Class<?> clazz, String fieldName) {
        for (Class<?> c = clazz; c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException ignored) {
                // 继续找父类
            }
        }
        throw new NoSuchFieldError(clazz.getName() + "#" + fieldName);
    }

    // ---------- 异常 ----------

    private static NoSuchMethodError noSuchMethod(Class<?> clazz, String methodName, Class<?>[] types) {
        return new NoSuchMethodError(clazz.getName() + "#" + methodName + Arrays.toString(types));
    }

    private static IllegalAccessError illegalAccess(IllegalAccessException e) {
        return new IllegalAccessError(e.getMessage());
    }

    public static final class ClassNotFoundError extends Error {
        ClassNotFoundError(Throwable cause) {
            super(cause);
        }
    }

    /** 被调用的方法自身抛出的异常，原异常在 cause */
    public static final class InvocationTargetError extends Error {
        InvocationTargetError(Throwable cause) {
            super(cause);
        }
    }
}
