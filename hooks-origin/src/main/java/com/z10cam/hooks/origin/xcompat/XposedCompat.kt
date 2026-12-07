package com.z10cam.hooks.origin.xcompat

import android.app.Application
import android.util.Log
import com.z10cam.hooks.origin.OriginLiveConfig
import io.github.libxposed.api.XposedInterface
import io.github.libxposed.api.XposedModule
import java.lang.reflect.Constructor
import java.lang.reflect.Executable
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Member
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap

/**
 * Lightweight, zero-overhead classic-Xposed -> LibXposed API 102 compatibility layer
 * allowing exact 1:1 original Java hook classes to run natively under LSPosed API 102
 * with PROTECTIVE exception isolation, real `deoptimize()`, and real `ORIGIN` invokers.
 */
object AndroidAppHelper {
    @JvmStatic
    fun currentApplication(): Application? = runCatching {
        val at = Class.forName("android.app.ActivityThread")
        val m = at.getDeclaredMethod("currentApplication").apply { isAccessible = true }
        m.invoke(null) as? Application
    }.getOrNull()
}

object XC_LoadPackage {
    class LoadPackageParam(
        @JvmField val packageName: String,
        @JvmField val processName: String,
        @JvmField val classLoader: ClassLoader,
    )
}

abstract class XC_MethodHook {
    class MethodHookParam(
        @JvmField val method: Member,
        @JvmField val thisObject: Any?,
        @JvmField val args: Array<Any?>,
    ) {
        private var result: Any? = null
        private var throwable: Throwable? = null
        internal var returnEarly: Boolean = false
        private var extras: MutableMap<String, Any?>? = null

        fun getResult(): Any? = result

        fun setResult(result: Any?) {
            this.result = result
            this.throwable = null
            this.returnEarly = true
        }

        internal fun setResultFromOriginal(result: Any?) {
            this.result = result
            this.throwable = null
        }

        fun hasThrowable(): Boolean = throwable != null

        fun getThrowable(): Throwable? = throwable

        fun setThrowable(throwable: Throwable) {
            this.throwable = throwable
            this.result = null
            this.returnEarly = true
        }

        internal fun setThrowableFromOriginal(throwable: Throwable) {
            this.throwable = throwable
            this.result = null
        }

        @Throws(Throwable::class)
        fun getResultOrThrowable(): Any? {
            val t = throwable
            if (t != null) throw t
            return result
        }

        fun getObjectExtra(key: String): Any? = extras?.get(key)

        fun setObjectExtra(key: String, value: Any?) {
            val map = extras ?: HashMap<String, Any?>().also { extras = it }
            map[key] = value
        }
    }

    @Throws(Throwable::class)
    protected open fun beforeHookedMethod(param: MethodHookParam) {
    }

    @Throws(Throwable::class)
    protected open fun afterHookedMethod(param: MethodHookParam) {
    }

    @Throws(Throwable::class)
    internal fun dispatchBefore(param: MethodHookParam) = beforeHookedMethod(param)

    @Throws(Throwable::class)
    internal fun dispatchAfter(param: MethodHookParam) = afterHookedMethod(param)
}

abstract class XC_MethodReplacement : XC_MethodHook() {
    override fun beforeHookedMethod(param: MethodHookParam) {
        try {
            val r = replaceHookedMethod(param)
            param.setResult(r)
        } catch (t: Throwable) {
            param.setThrowable(t)
        }
    }

    @Throws(Throwable::class)
    protected abstract fun replaceHookedMethod(param: MethodHookParam): Any?

    companion object {
        @JvmField
        val DO_NOTHING: XC_MethodReplacement = object : XC_MethodReplacement() {
            override fun replaceHookedMethod(param: MethodHookParam): Any? = null
        }

        @JvmStatic
        fun returnConstant(value: Any?): XC_MethodReplacement = object : XC_MethodReplacement() {
            override fun replaceHookedMethod(param: MethodHookParam): Any? = value
        }
    }
}

object XposedBridge {
    @Volatile
    private var moduleRef: XposedModule? = null

    fun attach(module: XposedModule) {
        moduleRef = module
    }

    fun requireModule(): XposedModule? = moduleRef

    @JvmStatic
    fun log(text: String) {
        val m = moduleRef
        if (m != null) {
            runCatching { m.log(Log.INFO, OriginLiveConfig.TAG, text) }
        } else {
            Log.i(OriginLiveConfig.TAG, text)
        }
    }

    @JvmStatic
    fun log(t: Throwable) {
        val m = moduleRef
        if (m != null) {
            runCatching { m.log(Log.WARN, OriginLiveConfig.TAG, t.message ?: t.toString(), t) }
        } else {
            Log.w(OriginLiveConfig.TAG, t.message ?: t.toString(), t)
        }
    }

    @JvmStatic
    fun deoptimizeMethod(member: Member?): Boolean {
        val exec = member as? Executable ?: return false
        val m = moduleRef ?: return false
        return runCatching { m.deoptimize(exec) }.getOrDefault(false)
    }

    @JvmStatic
    @Throws(Throwable::class)
    fun invokeOriginalMethod(method: Member, thisObject: Any?, args: Array<Any?>?): Any? {
        val m = moduleRef ?: throw IllegalStateException("XposedModule not initialized")
        val a = args ?: emptyArray()
        return try {
            when (method) {
                is Method -> m.getInvoker(method)
                    .setType(XposedInterface.Invoker.Type.ORIGIN)
                    .invoke(thisObject, *a)
                is Constructor<*> -> m.getInvoker(method)
                    .setType(XposedInterface.Invoker.Type.ORIGIN)
                    .newInstance(*a)
                else -> throw IllegalArgumentException("Unsupported member: $method")
            }
        } catch (ite: InvocationTargetException) {
            throw ite.targetException ?: ite
        }
    }

    @JvmStatic
    fun hookMethod(member: Member, callback: XC_MethodHook): XposedInterface.HookHandle? {
        val exec = member as? Executable ?: return null
        val m = moduleRef ?: return null
        if (Modifier.isAbstract(exec.modifiers)) return null
        return m.hook(exec)
            .setExceptionMode(XposedInterface.ExceptionMode.PROTECTIVE)
            .intercept { chain ->
                val rawArgs = chain.args
                val argsArr = if (rawArgs.isEmpty()) EMPTY_ARGS else Array<Any?>(rawArgs.size) { idx -> rawArgs[idx] }
                val param = XC_MethodHook.MethodHookParam(exec, chain.thisObject, argsArr)

                try {
                    callback.dispatchBefore(param)
                } catch (t: Throwable) {
                    log(t)
                    param.setResultFromOriginal(null)
                    param.returnEarly = false
                }

                if (!param.returnEarly) {
                    try {
                        val orig = if (param.args.isEmpty()) {
                            chain.proceed()
                        } else {
                            chain.proceed(param.args)
                        }
                        param.setResultFromOriginal(orig)
                    } catch (t: Throwable) {
                        param.setThrowableFromOriginal(t)
                    }
                }

                val prevResult = param.getResult()
                val prevThrowable = param.getThrowable()
                try {
                    callback.dispatchAfter(param)
                } catch (t: Throwable) {
                    log(t)
                    if (prevThrowable != null) {
                        param.setThrowableFromOriginal(prevThrowable)
                    } else {
                        param.setResultFromOriginal(prevResult)
                    }
                }

                if (param.hasThrowable()) {
                    throw param.getThrowable()!!
                }
                param.getResult()
            }
    }

    @JvmStatic
    fun hookAllMethods(
        clazz: Class<*>,
        methodName: String,
        callback: XC_MethodHook,
    ): Set<XposedInterface.HookHandle> {
        val out = LinkedHashSet<XposedInterface.HookHandle>()
        for (m in clazz.declaredMethods) {
            if (m.name == methodName && !Modifier.isAbstract(m.modifiers)) {
                runCatching { hookMethod(m, callback) }.getOrNull()?.let { out.add(it) }
            }
        }
        return out
    }

    @JvmStatic
    fun hookAllConstructors(
        clazz: Class<*>,
        callback: XC_MethodHook,
    ): Set<XposedInterface.HookHandle> {
        val out = LinkedHashSet<XposedInterface.HookHandle>()
        for (c in clazz.declaredConstructors) {
            runCatching { hookMethod(c, callback) }.getOrNull()?.let { out.add(it) }
        }
        return out
    }
    private val EMPTY_ARGS = emptyArray<Any?>()
}

object XposedHelpers {
    private val fieldCache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Field>>()
    private val methodCache = ConcurrentHashMap<Class<*>, ConcurrentHashMap<String, Method>>()
    private val additionalFields = Collections.synchronizedMap(
        WeakHashMap<Any, ConcurrentHashMap<String, Any>>(),
    )

    class ClassNotFoundError(cause: Throwable) : Error(cause)

    @JvmStatic
    fun findClass(className: String, classLoader: ClassLoader?): Class<*> {
        val cl = classLoader ?: XposedHelpers::class.java.classLoader
        return try {
            Class.forName(className, false, cl)
        } catch (e: ClassNotFoundException) {
            throw ClassNotFoundError(e)
        }
    }

    @JvmStatic
    fun findClassIfExists(className: String, classLoader: ClassLoader?): Class<*>? = runCatching {
        findClass(className, classLoader)
    }.getOrNull()

    @JvmStatic
    fun findAndHookMethod(
        className: String,
        classLoader: ClassLoader?,
        methodName: String,
        vararg parameterTypesAndCallback: Any,
    ): XposedInterface.HookHandle? {
        val cls = findClass(className, classLoader)
        return findAndHookMethod(cls, methodName, *parameterTypesAndCallback)
    }

    @JvmStatic
    fun findAndHookMethod(
        clazz: Class<*>,
        methodName: String,
        vararg parameterTypesAndCallback: Any,
    ): XposedInterface.HookHandle? {
        if (parameterTypesAndCallback.isEmpty() || parameterTypesAndCallback.last() !is XC_MethodHook) {
            throw IllegalArgumentException("no callback defined")
        }
        val callback = parameterTypesAndCallback.last() as XC_MethodHook
        val paramTypes = resolveParamTypes(clazz.classLoader, parameterTypesAndCallback, parameterTypesAndCallback.size - 1)
        val method = findMethodExact(clazz, methodName, paramTypes)
        return XposedBridge.hookMethod(method, callback)
    }

    @JvmStatic
    fun findAndHookConstructor(
        clazz: Class<*>,
        vararg parameterTypesAndCallback: Any,
    ): XposedInterface.HookHandle? {
        if (parameterTypesAndCallback.isEmpty() || parameterTypesAndCallback.last() !is XC_MethodHook) {
            throw IllegalArgumentException("no callback defined")
        }
        val callback = parameterTypesAndCallback.last() as XC_MethodHook
        val paramTypes = resolveParamTypes(clazz.classLoader, parameterTypesAndCallback, parameterTypesAndCallback.size - 1)
        val ctor = clazz.getDeclaredConstructor(*paramTypes).apply { isAccessible = true }
        return XposedBridge.hookMethod(ctor, callback)
    }

    private fun resolveParamTypes(cl: ClassLoader?, raw: Array<out Any>, count: Int): Array<Class<*>> {
        return Array(count) { i ->
            when (val item = raw[i]) {
                is Class<*> -> item
                is String -> findClass(item, cl)
                else -> throw IllegalArgumentException("Parameter type must be Class or String, got $item")
            }
        }
    }

    /**
     * Exact 1:1 semantics with classic `de.robv.android.xposed.XposedHelpers.findMethodExact`:
     * ONLY inspects methods declared directly on [clazz]. NEVER walks superclasses, because
     * hooking an inherited method on a base class (e.g. `ViewGroup.dispatchDraw` or `View.performClick`)
     * would hijack every view in the entire SystemUI process!
     */
    private fun findMethodExact(clazz: Class<*>, methodName: String, paramTypes: Array<Class<*>>): Method {
        val found = runCatching { clazz.getDeclaredMethod(methodName, *paramTypes) }.getOrNull()
        if (found != null) {
            found.isAccessible = true
            return found
        }
        throw NoSuchMethodError("${clazz.name}#$methodName(${paramTypes.joinToString { it.name }})")
    }

    private fun findField(clazz: Class<*>, fieldName: String): Field {
        val perClass = fieldCache.getOrPut(clazz) { ConcurrentHashMap() }
        perClass[fieldName]?.let { return it }
        var cur: Class<*>? = clazz
        while (cur != null) {
            val f = runCatching { cur.getDeclaredField(fieldName) }.getOrNull()
            if (f != null) {
                f.isAccessible = true
                perClass[fieldName] = f
                return f
            }
            cur = cur.superclass
        }
        throw NoSuchFieldError("${clazz.name}#$fieldName")
    }

    @JvmStatic
    fun getObjectField(obj: Any, fieldName: String): Any? = findField(obj.javaClass, fieldName).get(obj)

    @JvmStatic
    fun setObjectField(obj: Any, fieldName: String, value: Any?) {
        findField(obj.javaClass, fieldName).set(obj, value)
    }

    @JvmStatic
    fun getBooleanField(obj: Any, fieldName: String): Boolean = findField(obj.javaClass, fieldName).getBoolean(obj)

    @JvmStatic
    fun setBooleanField(obj: Any, fieldName: String, value: Boolean) {
        findField(obj.javaClass, fieldName).setBoolean(obj, value)
    }

    @JvmStatic
    fun getIntField(obj: Any, fieldName: String): Int = findField(obj.javaClass, fieldName).getInt(obj)

    @JvmStatic
    fun setIntField(obj: Any, fieldName: String, value: Int) {
        findField(obj.javaClass, fieldName).setInt(obj, value)
    }

    @JvmStatic
    fun getFloatField(obj: Any, fieldName: String): Float = findField(obj.javaClass, fieldName).getFloat(obj)

    @JvmStatic
    fun setFloatField(obj: Any, fieldName: String, value: Float) {
        findField(obj.javaClass, fieldName).setFloat(obj, value)
    }

    @JvmStatic
    fun getLongField(obj: Any, fieldName: String): Long = findField(obj.javaClass, fieldName).getLong(obj)

    @JvmStatic
    fun setLongField(obj: Any, fieldName: String, value: Long) {
        findField(obj.javaClass, fieldName).setLong(obj, value)
    }

    @JvmStatic
    fun getStaticObjectField(clazz: Class<*>, fieldName: String): Any? = findField(clazz, fieldName).get(null)

    @JvmStatic
    fun setStaticObjectField(clazz: Class<*>, fieldName: String, value: Any?) {
        findField(clazz, fieldName).set(null, value)
    }

    @JvmStatic
    fun getStaticBooleanField(clazz: Class<*>, fieldName: String): Boolean = findField(clazz, fieldName).getBoolean(null)

    @JvmStatic
    fun setStaticBooleanField(clazz: Class<*>, fieldName: String, value: Boolean) {
        findField(clazz, fieldName).setBoolean(null, value)
    }

    @JvmStatic
    fun getStaticIntField(clazz: Class<*>, fieldName: String): Int = findField(clazz, fieldName).getInt(null)

    @JvmStatic
    fun callMethod(obj: Any, methodName: String, vararg args: Any?): Any? {
        val m = findMethodBestMatch(obj.javaClass, methodName, args)
        return try {
            m.invoke(obj, *args)
        } catch (ite: InvocationTargetException) {
            throw ite.targetException ?: ite
        }
    }

    @JvmStatic
    fun callStaticMethod(clazz: Class<*>, methodName: String, vararg args: Any?): Any? {
        val m = findMethodBestMatch(clazz, methodName, args)
        return try {
            m.invoke(null, *args)
        } catch (ite: InvocationTargetException) {
            throw ite.targetException ?: ite
        }
    }

    @JvmStatic
    fun newInstance(clazz: Class<*>, vararg args: Any?): Any {
        val ctor = findConstructorBestMatch(clazz, args)
        return try {
            ctor.newInstance(*args)
        } catch (ite: InvocationTargetException) {
            throw ite.targetException ?: ite
        }
    }

    @JvmStatic
    fun getAdditionalInstanceField(obj: Any, key: String): Any? {
        return synchronized(additionalFields) { additionalFields[obj]?.get(key) }
    }

    @JvmStatic
    fun setAdditionalInstanceField(obj: Any, key: String, value: Any?): Any? {
        val map = synchronized(additionalFields) {
            additionalFields.getOrPut(obj) { ConcurrentHashMap() }
        }
        return if (value == null) map.remove(key) else map.put(key, value)
    }

    private fun findMethodBestMatch(clazz: Class<*>, methodName: String, args: Array<out Any?>): Method {
        val perClass = methodCache.getOrPut(clazz) { ConcurrentHashMap() }
        val cacheKey = if (args.isEmpty()) methodName else buildMethodCacheKey(methodName, args)
        perClass[cacheKey]?.let { return it }

        var cur: Class<*>? = clazz
        var fallback: Method? = null
        while (cur != null) {
            for (m in cur.declaredMethods) {
                if (m.name != methodName) continue
                val pts = m.parameterTypes
                if (pts.size != args.size) continue
                if (argsMatchExactly(pts, args)) {
                    m.isAccessible = true
                    perClass[cacheKey] = m
                    return m
                }
                if (fallback == null && argsAssignable(pts, args)) {
                    m.isAccessible = true
                    fallback = m
                }
            }
            cur = cur.superclass
        }
        if (fallback != null) {
            perClass[cacheKey] = fallback
            return fallback
        }
        throw NoSuchMethodError("${clazz.name}#$methodName(${args.size} args)")
    }

    private fun buildMethodCacheKey(methodName: String, args: Array<out Any?>): String {
        val sb = StringBuilder(methodName.length + args.size * 12)
        sb.append(methodName).append('#').append(args.size)
        for (a in args) {
            sb.append(':').append(a?.javaClass?.name ?: "null")
        }
        return sb.toString()
    }

    private fun findConstructorBestMatch(clazz: Class<*>, args: Array<out Any?>): Constructor<*> {
        var fallback: Constructor<*>? = null
        for (c in clazz.declaredConstructors) {
            val pts = c.parameterTypes
            if (pts.size != args.size) continue
            if (argsMatchExactly(pts, args)) {
                c.isAccessible = true
                return c
            }
            if (fallback == null && argsAssignable(pts, args)) {
                c.isAccessible = true
                fallback = c
            }
        }
        return fallback ?: throw NoSuchMethodError("${clazz.name}.<init>(${args.size} args)")
    }

    private fun argsMatchExactly(pts: Array<Class<*>>, args: Array<out Any?>): Boolean {
        for (i in pts.indices) {
            val a = args[i] ?: continue
            val pt = wrapPrimitive(pts[i])
            if (pt != a.javaClass) return false
        }
        return true
    }

    private fun argsAssignable(pts: Array<Class<*>>, args: Array<out Any?>): Boolean {
        for (i in pts.indices) {
            val a = args[i]
            if (a == null) {
                if (pts[i].isPrimitive) return false
            } else {
                val pt = wrapPrimitive(pts[i])
                if (!pt.isAssignableFrom(a.javaClass)) return false
            }
        }
        return true
    }

    private fun wrapPrimitive(cls: Class<*>): Class<*> = when (cls) {
        Boolean::class.javaPrimitiveType -> Boolean::class.javaObjectType
        Byte::class.javaPrimitiveType -> Byte::class.javaObjectType
        Short::class.javaPrimitiveType -> Short::class.javaObjectType
        Char::class.javaPrimitiveType -> Char::class.javaObjectType
        Int::class.javaPrimitiveType -> Int::class.javaObjectType
        Long::class.javaPrimitiveType -> Long::class.javaObjectType
        Float::class.javaPrimitiveType -> Float::class.javaObjectType
        Double::class.javaPrimitiveType -> Double::class.javaObjectType
        else -> cls
    }
}
