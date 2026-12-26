package net.ankio.xposed.lib.bridge;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** 与旧版 XposedHelpers 对齐的重载选择、可见性和异常语义 */
public class XposedHelpersTest {
    static class Base {
        private double money = 1.5;
        static Object shared = "s";

        private String secret() { return "base-secret"; }
        protected String inherited(String s) { return "base:" + s; }
        String over() { return "base"; }
    }

    static class Target extends Base {
        final String made;

        private Target() { made = "none"; }
        private Target(String s) { made = "s:" + s; }
        private Target(String s, long n) { made = s + n; }

        String over() { return "target"; }

        String num(int v) { return "int"; }
        String num(long v) { return "long"; }
        String num(double v) { return "double"; }
        String num(Object v) { return "object"; }

        String only(long v) { return "long" + v; }
        String ch(char v) { return "char"; }
        String flag(boolean v) { return "bool" + v; }

        String seq(CharSequence v) { return "seq"; }
        String seq(Object v) { return "object"; }

        String col(Collection<?> v) { return "collection"; }
        String col(ArrayList<?> v) { return "arraylist"; }

        String arr(Object[] v) { return "array" + v.length; }

        static String join(String a, Object b) { return a + b; }
        void fail() { throw new IllegalStateException("inner"); }
    }

    private final Target target = new Target();

    private Object call(String name, Object... args) {
        return XposedHelpers.callMethod(target, name, args);
    }

    @Test public void picksTheClosestOverload() {
        assertEquals("int", call("num", 1));
        assertEquals("long", call("num", 1L));
        assertEquals("float widens to double", "double", call("num", 1f));
        assertEquals("object", call("num", "x"));
        assertEquals("seq", call("seq", "x"));
        assertEquals("object", call("seq", 1));
        assertEquals("arraylist", call("col", new ArrayList<>()));
        assertEquals("collection", call("col", List.of()));
        assertEquals("array2", call("arr", (Object) new Integer[]{1, 2}));
    }

    @Test public void widensPrimitivesButNeverNarrows() {
        assertEquals("long3", call("only", 3));
        assertEquals("booltrue", call("flag", true));
        assertThrows(NoSuchMethodError.class, () -> call("only", 3.0));
        assertThrows(NoSuchMethodError.class, () -> call("only", true));
        assertThrows(NoSuchMethodError.class, () -> call("ch", (short) 1));
        assertThrows("null is not a primitive", NoSuchMethodError.class, () -> call("only", (Object) null));
    }

    @Test public void nullMatchesReferenceTypes() {
        assertEquals("anull", XposedHelpers.callStaticMethod(Target.class, "join", "a", null));
        assertEquals("base:null", call("inherited", (Object) null));
    }

    @Test public void searchesSuperclassesButNotTheirPrivateMethods() {
        assertEquals("base:x", call("inherited", "x"));
        assertEquals("target", call("over"));
        assertEquals("base-secret", XposedHelpers.callMethod(new Base(), "secret"));
        assertThrows(NoSuchMethodError.class, () -> call("secret"));
    }

    @Test public void createsInstancesThroughPrivateConstructors() {
        assertEquals("none", ((Target) XposedHelpers.newInstance(Target.class)).made);
        assertEquals("s:a", ((Target) XposedHelpers.newInstance(Target.class, "a")).made);
        assertEquals("a7", ((Target) XposedHelpers.newInstance(Target.class, "a", 7)).made);
        assertThrows(NoSuchMethodError.class, () -> XposedHelpers.newInstance(Target.class, 1, 2, 3));
    }

    @Test public void readsAndWritesInheritedFields() {
        assertEquals(1.5, XposedHelpers.getDoubleField(target, "money"), 0);
        XposedHelpers.setDoubleField(target, "money", 2.5);
        assertEquals(2.5, XposedHelpers.getObjectField(target, "money"));
        XposedHelpers.setObjectField(target, "money", 3.5);
        assertEquals(3.5, XposedHelpers.getDoubleField(target, "money"), 0);
        assertEquals("s", XposedHelpers.getStaticObjectField(Target.class, "shared"));
        assertThrows(NoSuchFieldError.class, () -> XposedHelpers.getObjectField(target, "nope"));
    }

    @Test public void reportsErrorsLikeTheLegacyApi() {
        Throwable e = assertThrows(XposedHelpers.InvocationTargetError.class, () -> call("fail"));
        assertEquals("inner", e.getCause().getMessage());
        ClassLoader loader = getClass().getClassLoader();
        assertSame(String.class, XposedHelpers.findClass("java.lang.String", loader));
        assertThrows(XposedHelpers.ClassNotFoundError.class, () -> XposedHelpers.findClass("no.such.Clazz", loader));
    }
}
