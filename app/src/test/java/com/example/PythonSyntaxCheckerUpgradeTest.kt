package com.example

import com.example.core.engine.PythonMiniScriptEngine
import com.example.core.engine.PythonSyntaxChecker
import com.example.core.engine.PythonSyntaxChecker.Severity
import com.example.core.model.ScriptTokenSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PythonSyntaxCheckerUpgradeTest {

    private fun eval(code: String): String {
        val res = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = code), context = null)
        assertTrue("Expected ok=true but got error='${res.error}'", res.ok)
        return res.output
    }

    @Test
    fun lexerAndParser_rejectNonPythonOperatorsNumbersAndSyntax() {
        val cases = listOf(
            "return True && False" to "&&",
            "return True || False" to "||",
            "return 1 === 1" to "===",
            "return 1 !== 2" to "!==",
            "x = 1\nx++" to "++",
            "x = 1\nx--" to "--",
            "if !True:\n    return 1" to "!",
            "return 0105" to "0105",
            "return 123abc" to "123abc",
            "elif True:\n    return 1" to "elif",
            "else:\n    return 1" to "else",
            "except:\n    return 1" to "except",
            "finally:\n    return 1" to "finally",
            "x = 1\nif x = 2:\n    return 1" to "==",
            "a, b += 1" to "unpacking",
            "s = 'abcd'\nreturn s[1:2:3:4]" to "Slice"
        )
        for ((code, expectedHint) in cases) {
            val errs = PythonSyntaxChecker.check(code).filter { it.severity == Severity.ERROR }
            assertTrue("Expected error for [$code], got: $errs", errs.isNotEmpty())
            assertTrue(
                "Expected '$expectedHint' in error for [$code], got: $errs",
                errs.any { it.message.contains(expectedHint, ignoreCase = true) }
            )
        }
    }

    @Test
    fun unclosedBrackets_reportOpeningLineAndSliceInFStringWorks() {
        val unclosedParen = "a = (\n    1 +\n    2\n"
        val pErr = PythonSyntaxChecker.check(unclosedParen).first { it.severity == Severity.ERROR }
        assertEquals(1, pErr.line)
        assertTrue(pErr.message.contains("band nahi hua"))

        val unclosedList = "x = 1\narr = [\n    1,\n    2\n"
        val lErr = PythonSyntaxChecker.check(unclosedList).first { it.severity == Severity.ERROR }
        assertEquals(2, lErr.line)

        val unclosedDict = "x = 1\ny = 2\nd = {\n    'a': 1\n"
        val dErr = PythonSyntaxChecker.check(unclosedDict).first { it.severity == Severity.ERROR }
        assertEquals(3, dErr.line)

        // Slice colon inside f-string must NOT be confused with format spec
        val fSlice = "s = '12345'\nreturn f\"{s[1:4]}|{s[::-1]}\""
        assertTrue("Unexpected diags: ${PythonSyntaxChecker.check(fSlice)}", PythonSyntaxChecker.check(fSlice).isEmpty())
        assertEquals("234|54321", eval(fSlice))
    }

    @Test
    fun builtinHelperAndUserDefArityChecks() {
        val badCalls = listOf(
            "return len()",
            "return len([1], [2])",
            "return sorted([1, 2], bad=True)",
            "return time_diff('10:00')",
            "return re_sub('a', 'b')",
            "return safe_int('1', 0, 99)",
            "return dict.fromkeys()",
            "return dict.unknown(1)",
            "def add(a, b=1):\n    return a + b\nreturn add()",
            "def add(a, b=1):\n    return a + b\nreturn add(1, 2, 3)",
            "def add(a, b=1):\n    return a + b\nreturn add(1, z=2)",
            "def f(*, flag):\n    return flag\nreturn f()"
        )
        for (code in badCalls) {
            val errs = PythonSyntaxChecker.check(code).filter { it.severity == Severity.ERROR }
            assertTrue("Expected arity/kwarg error for [$code], got: $errs", errs.isNotEmpty())
        }

        // Valid calls including *args/**kwargs pass cleanly
        val okCode = """
            def add(a, b=1, *, fmt="n"):
                return f"{a + b}:{fmt}"
            xs = [1, 2]
            return f"{add(*xs)}|{min([], default=0)}|{max([3, 1], default=9)}|{enumerate([1], start=5)}"
        """.trimIndent()
        assertTrue("Expected clean diags, got: ${PythonSyntaxChecker.check(okCode)}", PythonSyntaxChecker.check(okCode).isEmpty())
    }

    @Test
    fun typeAwareMethodIterationIndexMutabilityAndUnhashableChecks() {
        val errors = listOf(
            "return 'hi'.append('!')",
            "return 'hi'.upper(1)",
            "return [1, 2].upper()",
            "return [1, 2].append(1, 2)",
            "return {'a': 1}.append(1)",
            "t = (1, 2)\nreturn t.append(3)",
            "t = (1, 2)\nt[0] = 9\nreturn t",
            "s = 'abc'\ns[0] = 'z'\nreturn s",
            "fz = frozenset([1])\nfz.add(2)\nreturn fz",
            "for x in 123:\n    pass\nreturn 1",
            "return [x for x in True]",
            "n = 42\nreturn n[0]",
            "st = {1, 2}\nreturn st[0]",
            "return {[1, 2]: 'bad'}",
            "return {[1, 2]}"
        )
        for (code in errors) {
            val errs = PythonSyntaxChecker.check(code).filter { it.severity == Severity.ERROR }
            assertTrue("Expected ERROR for [$code], got: $errs", errs.isNotEmpty())
        }

        // Intentional runtime-type errors inside try: must NOT raise compile-time ERROR
        val insideTry = """
            try:
                t = (1, 2)
                t[0] = 9
                fz = frozenset([1])
                fz.add(2)
                d = {[1, 2]: 'no'}
                return str(d)
            except TypeError:
                return 'caught'
            except AttributeError:
                return 'caught'
        """.trimIndent()
        val tryErrs = PythonSyntaxChecker.check(insideTry).filter { it.severity == Severity.ERROR }
        assertTrue("Expected 0 ERRORs inside try:, got: $tryErrs", tryErrs.isEmpty())
    }

    @Test
    fun formatSpecsRegexScopeReachabilitySchemaAndDictKeys() {
        assertTrue(PythonSyntaxChecker.check("return f'{3.14:.2z}'").any { it.severity == Severity.ERROR && it.message.contains("format", ignoreCase = true) })
        assertTrue(PythonSyntaxChecker.check("return f'{3.14:.2f}|{5:04d}|{\"hi\":>5}'").isEmpty())

        assertTrue(PythonSyntaxChecker.check("return re_find('[unclosed', 'abc')").any { it.severity == Severity.ERROR && it.message.contains("regex", ignoreCase = true) })
        assertTrue(PythonSyntaxChecker.check("return re_sub('(a', 'b', 'a')").any { it.severity == Severity.ERROR })
        assertTrue(PythonSyntaxChecker.check("return re_match('[0-9]+', '123')").isEmpty())

        // global + nonlocal conflict
        val conflict = "def o():\n    x = 1\n    def i():\n        global x\n        nonlocal x\n        return x\n    return i()\nreturn o()"
        assertTrue(PythonSyntaxChecker.check(conflict).any { it.severity == Severity.ERROR })

        // nonlocal with no enclosing def binding
        val missingNonlocal = "x = 1\ndef f():\n    nonlocal x\n    return x\nreturn f()"
        assertTrue(PythonSyntaxChecker.check(missingNonlocal).any { it.severity == Severity.ERROR && it.message.contains("Enclosing", ignoreCase = true) })

        // valid nested nonlocal
        val okNonlocal = "def outer():\n    c = 0\n    def inc():\n        nonlocal c\n        c += 1\n        return c\n    return inc()\nreturn outer()"
        assertTrue(PythonSyntaxChecker.check(okNonlocal).isEmpty())

        // unreachable code warning
        val dead = "return 1\nx = 2\nreturn x"
        assertTrue(PythonSyntaxChecker.check(dead).any { it.severity == Severity.WARNING && it.message.contains("Unreachable", ignoreCase = true) })

        // fixed schema typo warning on meta and remarks
        val typoMeta = PythonSyntaxChecker.check("return meta['dat'] + remarks.get('kv132', '')", listOf("meta", "remarks"))
        assertEquals(2, typoMeta.count { it.severity == Severity.WARNING && it.message.contains("typo", ignoreCase = true) })
        assertTrue(PythonSyntaxChecker.check("return meta['date'] + remarks.get('kv132Remarks', '')", listOf("meta", "remarks")).isEmpty())

        // bool / int duplicate dict key collision
        val dupBoolInt = PythonSyntaxChecker.check("return {True: 'a', 1: 'b', False: 'c', 0: 'd'}")
        assertEquals(2, dupBoolInt.count { it.severity == Severity.WARNING && it.message.contains("duplicate key", ignoreCase = true) })

        // import inside comment or triple-quoted string must NOT warn
        val fakeImport = "# import os\ns = \"\"\"\nimport sys\nfrom math import sqrt\n\"\"\"\nreturn s"
        assertFalse(PythonSyntaxChecker.check(fakeImport).any { it.message.contains("import", ignoreCase = true) })

        // fallback diagnostics report secondary issues on other lines
        val multiBad = "x = 1\nif x = 2:\n    return 1\nif True && False:\n    return 2"
        val multiDiags = PythonSyntaxChecker.check(multiBad)
        assertTrue("Expected multiple diagnostics, got: $multiDiags", multiDiags.size >= 2)
    }

    @Test
    fun newRuntimeExtras_workEndToEnd() {
        val code = """
            a = "abc123".isascii()
            b = "ना".isascii()
            c = "var_1".isidentifier()
            d = "1var".isidentifier()
            s1 = {1, 2, 3, 4}
            s1.intersection_update({2, 3, 5})
            s2 = {1, 2, 3}
            s2.difference_update({2})
            s3 = {1, 2}
            s3.symmetric_difference_update({2, 3})
            mn = min([], default=-1)
            mx = max([], default=99)
            try:
                rec = "no"
                raise RecursionError("depth")
            except RecursionError:
                rec = "ok"
            return f"{a}|{b}|{c}|{d}|{sorted(s1)}|{sorted(s2)}|{sorted(s3)}|{mn}|{mx}|{rec}"
        """.trimIndent()
        assertTrue("Expected clean syntax check, got: ${PythonSyntaxChecker.check(code)}", PythonSyntaxChecker.check(code).isEmpty())
        assertEquals("True|False|True|False|[2, 3]|[1, 3]|[1, 3]|-1|99|ok", eval(code))
    }
}
