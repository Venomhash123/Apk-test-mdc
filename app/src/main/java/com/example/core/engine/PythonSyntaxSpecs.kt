package com.example.core.engine

/**
 * Builtin, substation-helper, method-signature, and static-type specification tables
 * for [PythonSyntaxChecker]. Kept in sync with `PythonMiniScriptRuntime.kt`.
 */
internal enum class PyStaticType(val displayName: String) {
    STR("str"),
    INT("int"),
    FLOAT("float"),
    BOOL("bool"),
    NONE("NoneType"),
    LIST("list"),
    TUPLE("tuple"),
    DICT("dict"),
    SET("set"),
    FROZENSET("frozenset"),
    UNKNOWN("unknown")
}

internal data class CallSig(
    val minArgs: Int,
    val maxArgs: Int = Int.MAX_VALUE,
    val allowedKwargs: Set<String> = emptySet(),
    val anyKwargs: Boolean = false
)

internal data class UserDefSig(
    val minPosArgs: Int,
    val maxPosArgs: Int,
    val hasVarArg: Boolean,
    val hasKwArg: Boolean,
    val paramNames: Set<String>,
    val requiredKwOnly: Set<String>,
    val kwOnlyNames: Set<String>
) {
    companion object {
        fun fromParams(params: List<PyParam>): UserDefSig {
            var minPos = 0
            var maxPos = 0
            var hasVarArg = false
            var hasKwArg = false
            val names = HashSet<String>()
            val reqKw = HashSet<String>()
            val kwOnly = HashSet<String>()
            for (p in params) {
                when (p.kind) {
                    ParamKind.POSITIONAL -> {
                        maxPos++
                        if (p.defaultExpr == null) minPos++
                        names.add(p.name)
                    }
                    ParamKind.VARARG -> hasVarArg = true
                    ParamKind.KWONLY -> {
                        kwOnly.add(p.name)
                        names.add(p.name)
                        if (p.defaultExpr == null) reqKw.add(p.name)
                    }
                    ParamKind.KWARG -> hasKwArg = true
                }
            }
            return UserDefSig(minPos, maxPos, hasVarArg, hasKwArg, names, reqKw, kwOnly)
        }
    }
}

internal object PythonSyntaxSpecs {

    val KNOWN_SOURCES: Set<String> = PythonMiniScriptEngine.SOURCE_NAMES.map { it.first }.toSet()

    val SOURCE_TYPES: Map<String, PyStaticType> = mapOf(
        "register" to PyStaticType.LIST,
        "report33" to PyStaticType.LIST,
        "events" to PyStaticType.LIST,
        "feeders" to PyStaticType.LIST,
        "tabs" to PyStaticType.DICT,
        "tokens" to PyStaticType.DICT,
        "remarks" to PyStaticType.DICT,
        "meta" to PyStaticType.DICT
    )

    val FIXED_SCHEMA_KEYS: Map<String, Set<String>> = mapOf(
        "meta" to setOf("date", "mode", "totalRows", "validCount", "errorCount", "historyCount"),
        "remarks" to setOf("allRemarks", "kv132Remarks", "kv33Remarks", "otherKvRemarks")
    )

    val NON_ITERABLE_TYPES = setOf(
        PyStaticType.INT, PyStaticType.FLOAT, PyStaticType.BOOL, PyStaticType.NONE
    )

    val NON_SUBSCRIPTABLE_TYPES = setOf(
        PyStaticType.INT, PyStaticType.FLOAT, PyStaticType.BOOL, PyStaticType.NONE,
        PyStaticType.SET, PyStaticType.FROZENSET
    )

    val IMMUTABLE_SUBSCRIPT_TYPES = setOf(
        PyStaticType.TUPLE, PyStaticType.STR,
        PyStaticType.INT, PyStaticType.FLOAT, PyStaticType.BOOL, PyStaticType.NONE,
        PyStaticType.SET, PyStaticType.FROZENSET
    )

    val REGEX_HELPER_NAMES = setOf("re_find", "re_sub", "re_match")

    val BUILTIN_SIGNATURES: Map<String, CallSig> = mapOf(
        // Type constructors
        "int" to CallSig(0, 2),
        "float" to CallSig(0, 1),
        "str" to CallSig(0, 1),
        "bool" to CallSig(0, 1),
        "list" to CallSig(0, 1),
        "tuple" to CallSig(0, 1),
        "set" to CallSig(0, 1),
        "frozenset" to CallSig(0, 1),
        "dict" to CallSig(0, 1, anyKwargs = true),
        // Exception constructors
        "BaseException" to CallSig(0, 1),
        "Exception" to CallSig(0, 1),
        "ValueError" to CallSig(0, 1),
        "TypeError" to CallSig(0, 1),
        "KeyError" to CallSig(0, 1),
        "IndexError" to CallSig(0, 1),
        "AttributeError" to CallSig(0, 1),
        "ZeroDivisionError" to CallSig(0, 1),
        "NameError" to CallSig(0, 1),
        "AssertionError" to CallSig(0, 1),
        "RuntimeError" to CallSig(0, 1),
        "SyntaxError" to CallSig(0, 1),
        "IndentationError" to CallSig(0, 1),
        "RecursionError" to CallSig(0, 1),
        // Builtin functions
        "len" to CallSig(1, 1),
        "abs" to CallSig(1, 1),
        "round" to CallSig(1, 2),
        "pow" to CallSig(2, 3),
        "divmod" to CallSig(2, 2),
        "sum" to CallSig(1, 2),
        "min" to CallSig(1, allowedKwargs = setOf("key", "default")),
        "max" to CallSig(1, allowedKwargs = setOf("key", "default")),
        "sorted" to CallSig(1, 1, allowedKwargs = setOf("key", "reverse")),
        "reversed" to CallSig(1, 1),
        "enumerate" to CallSig(1, 2, allowedKwargs = setOf("start")),
        "zip" to CallSig(0),
        "range" to CallSig(1, 3),
        "any" to CallSig(1, 1),
        "all" to CallSig(1, 1),
        "map" to CallSig(2),
        "filter" to CallSig(2, 2),
        "isinstance" to CallSig(2, 2),
        "type" to CallSig(1, 1),
        "print" to CallSig(0, allowedKwargs = setOf("sep", "end")),
        "format" to CallSig(1, 2),
        "repr" to CallSig(1, 1),
        "ascii" to CallSig(1, 1),
        "ord" to CallSig(1, 1),
        "chr" to CallSig(1, 1),
        "bin" to CallSig(1, 1),
        "oct" to CallSig(1, 1),
        "hex" to CallSig(1, 1),
        "callable" to CallSig(1, 1),
        "id" to CallSig(1, 1),
        // Substation Toolkit helpers
        "re_find" to CallSig(2, 2),
        "re_sub" to CallSig(3, 3),
        "re_match" to CallSig(2, 2),
        "hhmm_to_min" to CallSig(1, 1),
        "minutes" to CallSig(1, 1),
        "min_to_hhmm" to CallSig(1, 1),
        "fmt_dur" to CallSig(1, 1),
        "hhmm" to CallSig(1, 1),
        "time_diff" to CallSig(2, 2),
        "dot_fmt" to CallSig(1, 1),
        "safe_int" to CallSig(1, 2),
        "safe_float" to CallSig(1, 2),
        "join_non_empty" to CallSig(2, 2),
        "unique" to CallSig(1, 1),
        "contains" to CallSig(2, 2),
        "to_dict" to CallSig(1, 1)
    )

    val KNOWN_BUILTINS: Set<String> = BUILTIN_SIGNATURES.keys

    private val STR_METHODS: Map<String, CallSig> = mapOf(
        "upper" to CallSig(0, 0),
        "lower" to CallSig(0, 0),
        "casefold" to CallSig(0, 0),
        "capitalize" to CallSig(0, 0),
        "title" to CallSig(0, 0),
        "swapcase" to CallSig(0, 0),
        "strip" to CallSig(0, 1),
        "lstrip" to CallSig(0, 1),
        "rstrip" to CallSig(0, 1),
        "removeprefix" to CallSig(1, 1),
        "removesuffix" to CallSig(1, 1),
        "zfill" to CallSig(1, 1),
        "replace" to CallSig(2, 3),
        "split" to CallSig(0, 2),
        "rsplit" to CallSig(0, 2),
        "splitlines" to CallSig(0, 1),
        "join" to CallSig(1, 1),
        "find" to CallSig(1, 3),
        "rfind" to CallSig(1, 3),
        "index" to CallSig(1, 3),
        "rindex" to CallSig(1, 3),
        "count" to CallSig(1, 3),
        "startswith" to CallSig(1, 3),
        "endswith" to CallSig(1, 3),
        "isdigit" to CallSig(0, 0),
        "isnumeric" to CallSig(0, 0),
        "isdecimal" to CallSig(0, 0),
        "isalpha" to CallSig(0, 0),
        "isalnum" to CallSig(0, 0),
        "isspace" to CallSig(0, 0),
        "isupper" to CallSig(0, 0),
        "islower" to CallSig(0, 0),
        "istitle" to CallSig(0, 0),
        "isascii" to CallSig(0, 0),
        "isidentifier" to CallSig(0, 0),
        "expandtabs" to CallSig(0, 1),
        "partition" to CallSig(1, 1),
        "rpartition" to CallSig(1, 1),
        "center" to CallSig(1, 2),
        "ljust" to CallSig(1, 2),
        "rjust" to CallSig(1, 2),
        "format" to CallSig(0, anyKwargs = true)
    )

    private val LIST_METHODS: Map<String, CallSig> = mapOf(
        "append" to CallSig(1, 1),
        "extend" to CallSig(1, 1),
        "insert" to CallSig(2, 2),
        "pop" to CallSig(0, 1),
        "remove" to CallSig(1, 1),
        "clear" to CallSig(0, 0),
        "copy" to CallSig(0, 0),
        "reverse" to CallSig(0, 0),
        "index" to CallSig(1, 1),
        "count" to CallSig(1, 1),
        "sort" to CallSig(0, 0, allowedKwargs = setOf("key", "reverse"))
    )

    private val TUPLE_METHODS: Map<String, CallSig> = mapOf(
        "count" to CallSig(1, 1),
        "index" to CallSig(1, 1)
    )

    private val DICT_METHODS: Map<String, CallSig> = mapOf(
        "get" to CallSig(1, 2),
        "keys" to CallSig(0, 0),
        "values" to CallSig(0, 0),
        "items" to CallSig(0, 0),
        "setdefault" to CallSig(1, 2),
        "update" to CallSig(0, 1, anyKwargs = true),
        "pop" to CallSig(1, 2),
        "popitem" to CallSig(0, 0),
        "clear" to CallSig(0, 0),
        "copy" to CallSig(0, 0)
    )

    private val SET_READ_METHODS: Map<String, CallSig> = mapOf(
        "copy" to CallSig(0, 0),
        "union" to CallSig(0),
        "intersection" to CallSig(0),
        "difference" to CallSig(0),
        "symmetric_difference" to CallSig(1, 1),
        "issubset" to CallSig(1, 1),
        "issuperset" to CallSig(1, 1),
        "isdisjoint" to CallSig(1, 1)
    )

    private val SET_METHODS: Map<String, CallSig> = SET_READ_METHODS + mapOf(
        "add" to CallSig(1, 1),
        "remove" to CallSig(1, 1),
        "discard" to CallSig(1, 1),
        "pop" to CallSig(0, 0),
        "clear" to CallSig(0, 0),
        "update" to CallSig(0),
        "intersection_update" to CallSig(0),
        "difference_update" to CallSig(0),
        "symmetric_difference_update" to CallSig(1, 1)
    )

    val SET_VALID_METHODS: Set<String> = SET_METHODS.keys

    fun methodTableFor(type: PyStaticType): Map<String, CallSig>? = when (type) {
        PyStaticType.STR -> STR_METHODS
        PyStaticType.LIST -> LIST_METHODS
        PyStaticType.TUPLE -> TUPLE_METHODS
        PyStaticType.DICT -> DICT_METHODS
        PyStaticType.SET -> SET_METHODS
        PyStaticType.FROZENSET -> SET_READ_METHODS
        else -> null
    }

    val DICT_STATIC_METHODS: Map<String, CallSig> = mapOf(
        "fromkeys" to CallSig(1, 2)
    )

    private val BUILTIN_RETURN_TYPES: Map<String, PyStaticType> = mapOf(
        "str" to PyStaticType.STR, "repr" to PyStaticType.STR, "ascii" to PyStaticType.STR,
        "format" to PyStaticType.STR, "chr" to PyStaticType.STR, "bin" to PyStaticType.STR,
        "oct" to PyStaticType.STR, "hex" to PyStaticType.STR,
        "min_to_hhmm" to PyStaticType.STR, "fmt_dur" to PyStaticType.STR, "hhmm" to PyStaticType.STR,
        "time_diff" to PyStaticType.STR, "dot_fmt" to PyStaticType.STR, "join_non_empty" to PyStaticType.STR,
        "re_sub" to PyStaticType.STR,
        "int" to PyStaticType.INT, "len" to PyStaticType.INT, "ord" to PyStaticType.INT, "id" to PyStaticType.INT,
        "hhmm_to_min" to PyStaticType.INT, "minutes" to PyStaticType.INT, "safe_int" to PyStaticType.INT,
        "float" to PyStaticType.FLOAT, "safe_float" to PyStaticType.FLOAT,
        "bool" to PyStaticType.BOOL, "any" to PyStaticType.BOOL, "all" to PyStaticType.BOOL,
        "isinstance" to PyStaticType.BOOL, "callable" to PyStaticType.BOOL,
        "re_match" to PyStaticType.BOOL, "contains" to PyStaticType.BOOL,
        "list" to PyStaticType.LIST, "sorted" to PyStaticType.LIST, "reversed" to PyStaticType.LIST,
        "enumerate" to PyStaticType.LIST, "zip" to PyStaticType.LIST, "range" to PyStaticType.LIST,
        "map" to PyStaticType.LIST, "filter" to PyStaticType.LIST,
        "re_find" to PyStaticType.LIST, "unique" to PyStaticType.LIST,
        "tuple" to PyStaticType.TUPLE, "divmod" to PyStaticType.TUPLE,
        "set" to PyStaticType.SET, "frozenset" to PyStaticType.FROZENSET,
        "dict" to PyStaticType.DICT, "to_dict" to PyStaticType.DICT,
        "print" to PyStaticType.NONE
    )

    fun inferType(expr: PyExpr, envTypes: Map<String, PyStaticType>): PyStaticType = when (expr) {
        is PyExpr.NumLit -> if (expr.isInt) PyStaticType.INT else PyStaticType.FLOAT
        is PyExpr.StrLit, is PyExpr.FStrLit -> PyStaticType.STR
        is PyExpr.BoolLit -> PyStaticType.BOOL
        PyExpr.NoneLit -> PyStaticType.NONE
        is PyExpr.ListLit, is PyExpr.ListComp -> PyStaticType.LIST
        is PyExpr.TupleLit -> PyStaticType.TUPLE
        is PyExpr.SetLit, is PyExpr.SetComp -> PyStaticType.SET
        is PyExpr.DictLit, is PyExpr.DictComp -> PyStaticType.DICT
        is PyExpr.Var -> envTypes[expr.name] ?: SOURCE_TYPES[expr.name] ?: PyStaticType.UNKNOWN
        is PyExpr.Call -> {
            val callee = expr.callee
            when {
                callee is PyExpr.Var -> BUILTIN_RETURN_TYPES[callee.name] ?: PyStaticType.UNKNOWN
                callee is PyExpr.Attr && callee.obj is PyExpr.Var && callee.obj.name == "dict" && callee.name == "fromkeys" -> PyStaticType.DICT
                callee is PyExpr.Attr -> inferMethodReturn(inferType(callee.obj, envTypes), callee.name)
                else -> PyStaticType.UNKNOWN
            }
        }
        is PyExpr.Ternary -> {
            val a = inferType(expr.thenExpr, envTypes)
            val b = inferType(expr.elseExpr, envTypes)
            if (a == b) a else PyStaticType.UNKNOWN
        }
        is PyExpr.Slice -> {
            val t = inferType(expr.obj, envTypes)
            if (t == PyStaticType.STR || t == PyStaticType.LIST || t == PyStaticType.TUPLE) t else PyStaticType.UNKNOWN
        }
        is PyExpr.Unary -> when (expr.op) {
            "not" -> PyStaticType.BOOL
            "~" -> PyStaticType.INT
            "-", "+" -> inferType(expr.operand, envTypes).takeIf { it == PyStaticType.INT || it == PyStaticType.FLOAT } ?: PyStaticType.UNKNOWN
            else -> PyStaticType.UNKNOWN
        }
        else -> PyStaticType.UNKNOWN
    }

    private fun inferMethodReturn(target: PyStaticType, method: String): PyStaticType = when (target) {
        PyStaticType.STR -> when (method) {
            "split", "rsplit", "splitlines" -> PyStaticType.LIST
            "find", "rfind", "index", "rindex", "count" -> PyStaticType.INT
            "partition", "rpartition" -> PyStaticType.TUPLE
            "isdigit", "isnumeric", "isdecimal", "isalpha", "isalnum", "isspace",
            "isupper", "islower", "istitle", "isascii", "isidentifier", "startswith", "endswith" -> PyStaticType.BOOL
            else -> if (method in STR_METHODS) PyStaticType.STR else PyStaticType.UNKNOWN
        }
        PyStaticType.LIST -> when (method) {
            "append", "extend", "insert", "remove", "clear", "reverse", "sort" -> PyStaticType.NONE
            "copy" -> PyStaticType.LIST
            "index", "count" -> PyStaticType.INT
            else -> PyStaticType.UNKNOWN
        }
        PyStaticType.TUPLE -> if (method == "count" || method == "index") PyStaticType.INT else PyStaticType.UNKNOWN
        PyStaticType.DICT -> when (method) {
            "keys", "values", "items" -> PyStaticType.LIST
            "update", "clear" -> PyStaticType.NONE
            "popitem" -> PyStaticType.TUPLE
            "copy" -> PyStaticType.DICT
            else -> PyStaticType.UNKNOWN
        }
        PyStaticType.SET -> when (method) {
            "add", "remove", "discard", "clear", "update",
            "intersection_update", "difference_update", "symmetric_difference_update" -> PyStaticType.NONE
            "issubset", "issuperset", "isdisjoint" -> PyStaticType.BOOL
            "copy", "union", "intersection", "difference", "symmetric_difference" -> PyStaticType.SET
            else -> PyStaticType.UNKNOWN
        }
        PyStaticType.FROZENSET -> when (method) {
            "issubset", "issuperset", "isdisjoint" -> PyStaticType.BOOL
            "copy", "union", "intersection", "difference", "symmetric_difference" -> PyStaticType.FROZENSET
            else -> PyStaticType.UNKNOWN
        }
        else -> PyStaticType.UNKNOWN
    }

    fun mergeTypeMaps(maps: List<Map<String, PyStaticType>>): Map<String, PyStaticType> {
        if (maps.isEmpty()) return emptyMap()
        val out = HashMap<String, PyStaticType>()
        val first = maps[0]
        for ((k, v) in first) {
            var merged = v
            for (i in 1 until maps.size) {
                val other = maps[i][k]
                if (other == null || other != merged) {
                    merged = PyStaticType.UNKNOWN
                    break
                }
            }
            out[k] = merged
        }
        return out
    }
}
