package de.robv.android.xposed;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 假 XposedBridge：hookMethod 只登记回调；测试通过 {@link #invoke} 模拟宿主调用被 Hook 的方法，
 * 依次执行 before → 原方法（除非提前返回）→ after。与真实框架一致：回调自身的异常只记日志；
 * after 倒序执行，且只执行到提前返回的那个回调为止。
 */
public final class XposedBridge {
    public static final Map<Member, List<XC_MethodHook>> HOOKS = new ConcurrentHashMap<>();
    public static final List<String> LOGS = new CopyOnWriteArrayList<>();

    /** 模拟「注册尚未返回，方法已被其他线程调用」 */
    public static java.util.function.Consumer<Member> onHooked;

    public static XC_MethodHook.Unhook hookMethod(Member m, XC_MethodHook cb) {
        HOOKS.computeIfAbsent(m, k -> new CopyOnWriteArrayList<>()).add(cb);
        if (onHooked != null) onHooked.accept(m);
        return cb.new Unhook(m);
    }
    public static void unhookMethod(Member m, XC_MethodHook cb) {
        List<XC_MethodHook> l = HOOKS.get(m);
        if (l != null) l.remove(cb);
    }
    public static void log(String s) { LOGS.add(s); }
    public static void log(Throwable t) { LOGS.add(String.valueOf(t)); }
    public static Object invokeOriginalMethod(Member m, Object thiz, Object[] args) throws Throwable {
        try {
            if (m instanceof Method) { ((Method) m).setAccessible(true); return ((Method) m).invoke(thiz, args); }
            ((Constructor<?>) m).setAccessible(true); return ((Constructor<?>) m).newInstance(args);
        } catch (InvocationTargetException e) { throw e.getCause(); }
    }
    public static void reset() { HOOKS.clear(); LOGS.clear(); }

    /** 模拟宿主调用 */
    public static Object invoke(Member m, Object thiz, Object... args) throws Throwable {
        List<XC_MethodHook> cbs = new ArrayList<>(HOOKS.getOrDefault(m, new ArrayList<>()));
        XC_MethodHook.MethodHookParam p = new XC_MethodHook.MethodHookParam();
        p.method = m; p.thisObject = thiz; p.args = args;
        int executed = 0;
        for (XC_MethodHook cb : cbs) {
            executed++;
            try { cb.beforeHookedMethod(p); } catch (Throwable t) { log(t); p.setResult(null); p.returnEarly = false; }
            if (p.returnEarly) break;
        }
        if (!p.returnEarly) {
            try { p.setResult(invokeOriginalMethod(m, thiz, p.args)); } catch (Throwable t) { p.setThrowable(t); }
        }
        for (int i = executed - 1; i >= 0; i--) {
            Object result = p.getResult();
            Throwable throwable = p.getThrowable();
            try { cbs.get(i).afterHookedMethod(p); } catch (Throwable t) {
                log(t);
                if (throwable == null) p.setResult(result); else p.setThrowable(throwable);
            }
        }
        return p.getResultOrThrowable();
    }
}
