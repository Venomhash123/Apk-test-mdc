package com.example

import com.example.core.engine.PythonMiniScriptEngine
import com.example.core.engine.PythonSyntaxChecker
import com.example.core.model.ScriptTokenSpec
import com.example.ui.components.PythonEditorUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PythonFullScopeTest {

    private fun eval(code: String): String {
        val res = PythonMiniScriptEngine.evaluate(ScriptTokenSpec(code = code), context = null)
        assertTrue("Expected ok=true but got error='${res.error}' for code:\n$code", res.ok)
        return res.output
    }

    private fun assertCleanSyntax(code: String, sources: List<String> = emptyList(), params: List<String> = emptyList()) {
        val diags = PythonSyntaxChecker.check(code, selectedSources = sources, params = params)
        assertTrue("Expected 0 diagnostics, got: $diags\nCode:\n$code", diags.isEmpty())
    }

    @Test
    fun tripleQuotedStringsAndFStrings_workAndCheckClean() {
        val q3 = "\"\"\""
        val code = """
            name = "Civil Line"
            cb = {"regCbNo": "1", "val": 23.456}
            report = f'''Header: {name}
            CB-{cb["regCbNo"]} => {cb["val"]:.2f}
            Literal braces: {{ok}}'''
            extra = f${q3}Line A: {name.upper()}
            Line B: {'a}b'}${q3}
            return f"{report}\n---\n{extra}"
        """.trimIndent()

        assertCleanSyntax(code)
        assertNull(PythonEditorUtils.findBracketOrQuoteHint(code))
        val out = eval(code)
        assertEquals(
            "Header: Civil Line\nCB-1 => 23.46\nLiteral braces: {ok}\n---\nLine A: CIVIL LINE\nLine B: a}b",
            out
        )
    }

    @Test
    fun stringPrefixesAndEscapes_allSupported() {
        val code = """
            p1 = r"a\nb"
            p2 = R'c\td'
            p3 = u"hi"
            x = 7
            p4 = rf"val={x}\nraw"
            p5 = FR'''line1\n{x:02d}'''
            e1 = "\x41\u0042"
            e2 = "foo\
            bar"
            return f"{p1}|{p2}|{p3}|{p4}|{p5}|{e1}|{e2}"
        """.trimIndent()

        assertCleanSyntax(code)
        assertNull(PythonEditorUtils.findBracketOrQuoteHint(code))
        assertEquals("""a\nb|c\td|hi|val=7\nraw|line1\n07|AB|foobar""", eval(code))
    }

    @Test
    fun fStringConversionsAndFormatSpecs_work() {
        val code = """
            n = 1234.5
            s = "hi"
            d = 42
            return f"{n:,.2f}|{d:04d}|{d:#x}|{d:b}|{s:>4}|{s:<4}|{s:^4}|{0.25:.1%}|{s!r}"
        """.trimIndent()

        assertCleanSyntax(code)
        assertEquals("1,234.50|0042|0x2a|101010|  hi|hi  | hi |25.0%|'hi'", eval(code))
    }

    @Test
    fun tripleQuotedString_syntaxErrorsAndAccurateLines() {
        val unclosedTriple = "x = \"\"\"hello\nworld"
        val d1 = PythonSyntaxChecker.check(unclosedTriple)
        assertTrue(d1.any { it.severity == PythonSyntaxChecker.Severity.ERROR })
        assertTrue(PythonEditorUtils.findBracketOrQuoteHint(unclosedTriple) != null)

        val unclosedFExpr = "x = f\"\"\"hi {name\nnext\"\"\""
        val d2 = PythonSyntaxChecker.check(unclosedFExpr)
        assertTrue(d2.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        val emptyFExpr = "x = f\"\"\"hi {}\"\"\""
        val d3 = PythonSyntaxChecker.check(emptyFExpr)
        assertTrue(
            "Expected empty f-string error, got: $d3",
            d3.any {
                it.severity == PythonSyntaxChecker.Severity.ERROR && (
                    it.message.contains("khali", ignoreCase = true) ||
                        it.message.contains("empty", ignoreCase = true) ||
                        it.message.contains("valid expression required", ignoreCase = true)
                    )
            }
        )

        val singleCloseBrace = "x = f\"\"\"hi } there\"\"\""
        val d4 = PythonSyntaxChecker.check(singleCloseBrace)
        assertTrue(d4.any { it.severity == PythonSyntaxChecker.Severity.ERROR && it.message.contains("}") })

        // Error on line 5 right AFTER a valid multiline triple-quoted string must report line 5!
        val errorAfterTriple = """
            doc = f'''line 1
            line 2
            line 3'''
            if True
                return 1
        """.trimIndent()
        val d5 = PythonSyntaxChecker.check(errorAfterTriple)
        assertTrue("Expected error on line 4, got: $d5", d5.any { it.severity == PythonSyntaxChecker.Severity.ERROR && it.line == 4 })
    }

    @Test
    fun autoFormatCode_preservesTripleQuotedStringContent() {
        val code = """
            if True:
                msg = f'''line A
                  keep indent
                line B'''
                return msg
        """.trimIndent()
        val formatted = PythonEditorUtils.autoFormatCode(code)
        assertTrue(formatted.contains("      keep indent"))
    }

    @Test
    fun numbersOperatorsSlicingAndLoopElse_work() {
        val code = """
            a = 1_000
            b = .5 + 5.
            c = 1e2 + 0x10 + 0o10 + 0b10
            x = 12
            chained = 0 <= x <= 23
            isCheck = (None is None) and (x is not None)
            x //= 5; x **= 2; x %= 3
            rev = "abcd"[::-1]
            evens = [0, 1, 2, 3, 4, 5][::2]
            found = "no"
            for i in range(3):
                if i == 9:
                    found = "yes"
                    break
            else:
                found = "done"
            d = {"k1": "v1", "k2": "v2"}
            pairs = [f"{k}={v}" for (k, v) in d.items()]
            return f"{a}|{b}|{int(c)}|{chained}|{isCheck}|{x}|{rev}|{evens}|{found}|{';'.join(pairs)}"
        """.trimIndent()

        assertCleanSyntax(code)
        assertEquals("1000|5.5|126|True|True|1|dcba|[0, 2, 4]|done|k1=v1;k2=v2", eval(code))
    }

    @Test
    fun allAdvertisedBuiltinsAndMethods_work() {
        val code = """
            def dbl(n):
                return n * 2
            m = list(map(dbl, [1, 2, 3]))
            f = list(filter(lambda_none_ok, [])) if False else list(filter(None, [0, 1, "", "ok"]))
            r = list(reversed([1, 2, 3]))
            t = tuple([4, 5])
            dm = divmod(7, 3)
            p = pow(2, 5)
            h = fmt_dur(90)
            df = dot_fmt("0130")
            si = safe_int("12", 0)
            sf = safe_float("bad", 2.5)
            jn = join_non_empty("-", ["A", "", "B"])
            uq = unique(["x", "y", "x"])
            ct = contains("Substation", "stat")
            td = to_dict([["a", "1"], ["b", "2"]])
            s = "cb-01".removeprefix("cb-").zfill(4)
            return f"{m}|{f}|{r}|{t}|{dm}|{p}|{h}|{df}|{si}|{sf}|{jn}|{uq}|{ct}|{td['b']}|{s}|{ord('A')}|{chr(66)}|{type(p)}|{isinstance(p, int)}"
        """.trimIndent()

        // Replace dummy symbol for clean syntax check
        val cleanCode = code.replace("list(filter(lambda_none_ok, [])) if False else ", "")
        assertCleanSyntax(cleanCode)
        assertEquals(
            "[2, 4, 6]|[1, 'ok']|[3, 2, 1]|(4, 5)|(2, 1)|32|0130|1.30|12|2.5|A-B|['x', 'y']|True|2|0001|65|B|<class 'int'>|True",
            eval(cleanCode)
        )
    }

    @Test
    fun nestedQuotesAndDictBracesInsideFString_work() {
        val q3 = "\"\"\""
        val code = """
            row = {"name": "TF-1", "dur": "0030"}
            out = f${q3}Item: {row["name"]} | Map: { {'k': row['dur']} }${q3}
            return out
        """.trimIndent()
        assertCleanSyntax(code)
        val out = eval(code)
        assertEquals("Item: TF-1 | Map: {'k': '0030'}", out)
        assertFalse(PythonEditorUtils.findBracketOrQuoteHint(code) != null)
    }

    private fun evalError(code: String, maxSteps: Int = 50_000): String {
        val res = PythonMiniScriptEngine.evaluate(
            ScriptTokenSpec(code = code, maxSteps = maxSteps),
            context = null
        )
        assertFalse("Expected error but succeeded with '${res.output}' for code:\n$code", res.ok)
        return res.error.orEmpty()
    }

    @Test
    fun tupleLiteralsComparisonsAndMethods_work() {
        val code = """
            t0 = ()
            t1 = (42,)
            t2 = (1, 2, 1, 3)
            imm = False
            try:
                t2[0] = 9
            except TypeError:
                imm = True
            cmp1 = ([1, 2] == (1, 2))
            cmp2 = ((1, 2) < (1, 3))
            rep = (1, 2) * 2
            concat = (1,) + (2, 3)
            return f"{str(t0)}|{str(t1)}|{len(t1)}|{t2.count(1)}|{t2.index(3)}|{type(t1)}|{isinstance(t1, tuple)}|{imm}|{cmp1}|{cmp2}|{str(rep)}|{str(concat)}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("()|(42,)|1|2|3|<class 'tuple'>|True|True|False|True|(1, 2, 1, 2)|(1, 2, 3)", eval(code))
    }

    @Test
    fun setAndFrozensetOperatorsAndMethods_work() {
        val code = """
            s = {1, 2, 3}
            s.add(4)
            s.discard(99)
            s.remove(2)
            popped = s.pop()
            s.add(popped)
            sc = {x * 2 for x in [1, 2, 2, 3] if x > 1}
            u = {1, 2} | {2, 3}
            inter = {1, 2, 3} & {2, 3, 4}
            diff = {1, 2, 3} - {2}
            sym = {1, 2} ^ {2, 3}
            sub = {1, 2} < {1, 2, 3}
            fz = frozenset([5, 6, 5])
            fzImm = False
            try:
                fz.add(7)
            except AttributeError:
                fzImm = True
            return f"{sorted(s)}|{sorted(sc)}|{sorted(u)}|{sorted(inter)}|{sorted(diff)}|{sorted(sym)}|{sub}|{sorted(fz)}|{fzImm}|{fz.isdisjoint({7, 8})}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("[1, 3, 4]|[4, 6]|[1, 2, 3]|[2, 3]|[1, 3]|[1, 3]|True|[5, 6]|True|True", eval(code))
    }

    @Test
    fun dictHashableKeysOperatorsAndMethods_work() {
        val code = """
            d = {(1, 2): "pair", True: "yes"}
            d[1] = "one"
            d1 = {"a": 1, "b": 2}
            d2 = {"b": 20, "c": 3}
            merged = d1 | d2
            merged |= {"d": 4}
            unpacked = {**d1, **{"b": 99}}
            fk = dict.fromkeys(["x", "y"], 0)
            fromPairs = dict([("k", 7)], z=8)
            popMissing = False
            try:
                d1.pop("missing")
            except KeyError:
                popMissing = True
            popDef = d1.pop("missing", "fb")
            lastK, lastV = merged.popitem()
            unhashableErr = False
            try:
                bad = {[1, 2]: "no"}
            except TypeError:
                unhashableErr = True
            return f"{d[(1, 2)]}|{len(d)}|{d[True]}|{merged['b']}|{unpacked['b']}|{fk['x']}|{fromPairs['k']}:{fromPairs['z']}|{popMissing}|{popDef}|{lastK}={lastV}|{unhashableErr}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("pair|2|one|20|99|0|7:8|True|fb|d=4|True", eval(code))
    }

    @Test
    fun comprehensionsGeneratorsUnpackingAndSliceAssign_work() {
        val code = """
            grid = [(x, y) for x in [1, 2] for y in [10, 20] if x + y > 20]
            rows = [{"a": 1, "b": 2}, {"c": 3}]
            flat = {k: v for row in rows for k, v in row.items()}
            genSum = sum(x * 2 for x in [1, 2, 3] if x > 1)
            a, *mid, c = [10, 20, 30, 40, 50]
            p = q = 7
            lst = [0, 1, 2, 3, 4]
            lst[1:3] = [20, 30, 40]
            del lst[::2]
            x = 99
            _ = [x for x in range(3)]
            return f"{len(grid)}|{flat['b']}:{flat['c']}|{genSum}|{a}:{len(mid)}:{c}|{p + q}|{lst}|{x}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("2|2:3|10|10:3:50|14|[20, 40, 4]|99", eval(code))
    }

    @Test
    fun functionsArgsKwargsLambdaAndClosures_work() {
        val code = """
            base = 10
            def step(delta=base, *args, scale=1, **kwargs):
                return delta * scale + sum(args) + sum(kwargs.values())
            base = 999
            def make_fn(start):
                cnt = start
                def bump_nested(d=1):
                    nonlocal cnt
                    cnt += d
                    return cnt
                return bump_nested
            fn = make_fn(5)
            r1 = step() + fn() - 1
            r2 = step(2, 3, 4, scale=2, extra=1) + fn(11) + 5
            items = [{"n": "B", "v": 2}, {"n": "A", "v": 10}, {"n": "C", "v": 10}]
            items.sort(key=lambda it: (-it["v"], it["n"]))
            names = [it["n"] for it in items]
            g = 0
            def bump():
                global g
                g += 5
            bump()
            return f"{r1}|{r2}|{names}|{g}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("15|34|['A', 'C', 'B']|5", eval(code))
    }

    @Test
    fun tryExceptElseFinallyRaiseAssertAndLoopGuard_work() {
        val code = """
            log = []
            def probe(flag):
                try:
                    if flag == 1:
                        raise ValueError("bad_val")
                    elif flag == 2:
                        assert False, "assert_msg"
                except (ValueError, AssertionError) as e:
                    log.append(f"caught:{e}")
                    return "err"
                else:
                    log.append("else")
                    return "ok"
                finally:
                    log.append("finally")
            a = probe(0)
            b = probe(1)
            c = probe(2)
            return f"{a},{b},{c}|{'|'.join(log)}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("ok,err,err|else|finally|caught:bad_val|finally|caught:assert_msg|finally", eval(code))

        val inf = """
            while True:
                try:
                    x = 1
                except:
                    pass
        """.trimIndent()
        assertTrue(evalError(inf, maxSteps = 200).contains("Loop", ignoreCase = true))
    }

    @Test
    fun allStringMethodVariationsAndDynamicFormatSpecs_work() {
        val code = """
            st = "xyhello yx".strip("xy")
            rp = "a-b-c".replace("-", ":", 1)
            sp = "1,2,3,4".split(",", 2)
            rsp = "1,2,3,4".rsplit(",", 1)
            spl = "a\nb\r\nc".splitlines(True)
            fnd = "banana".find("na", 3, 6)
            cnt = "banana".count("na", 0, 4)
            sw = "substation".startswith(("grid", "sub"), 0, 5)
            ttl = "hello world".title()
            ist = "Hello World".istitle()
            cf = "Strasse".casefold()
            et = "a\tb".expandtabs(4)
            pt = "a=b=c".partition("=")
            rpt = "a=b=c".rpartition("=")
            fmt = "{0[k]:.1f}:{name!r}".format({"k": 2.36}, name="X")
            w = 6; p = 2; v = 3.14159; d = 26; s = "hi"
            dyn = f"{v:{w}.{p}f}|{d:#x}|{s:'^4}|{s=}"
            return f"{st}|{rp}|{len(sp)}:{rsp[0]}|{len(spl)}|{fnd}:{cnt}|{sw}|{ttl}|{ist}|{cf}|{et}|{str(pt)}|{str(rpt)}|{fmt}|{dyn}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals(
            "hello |a:b-c|3:1,2,3|3|4:1|True|Hello World|True|strasse|a   b|('a', '=', 'b=c')|('a=b', '=', 'c')|2.4:'X'|  3.14|0x1a|'hi'|s='hi'",
            eval(code)
        )
    }

    @Test
    fun pythonNumericBitwiseRoundingAndBuiltins_work() {
        val code = """
            mod = -7 % 3
            fdiv = -7 // 3
            srep = 3 * "ab"
            lrep = 2 * [1, 2]
            bit = f"{~5}:{6 & 3}:{6 | 1}:{6 ^ 3}:{1 << 4}:{16 >> 2}"
            eqBool = f"{True == 1}:{False == 0}:{True is 1}"
            rnd = f"{round(2.5)}:{round(3.5)}:{round(1234, -2)}:{type(round(3.6))}"
            hx = int("ff", 16)
            bases = f"{bin(10)}:{oct(10)}:{hex(255)}:{ascii('A')}:{callable(len)}"
            mp = list(map(lambda a, b: a + b, [1, 2], [10, 20, 30]))
            zp0 = list(zip())
            zp1 = list(zip([1, 2]))
            isn = isinstance(1, (str, float, int))
            return f"{mod}|{fdiv}|{srep}|{lrep}|{bit}|{eqBool}|{rnd}|{hx}|{bases}|{mp}|{len(zp0)}|{str(zp1[0])}|{isn}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals(
            "2|-3|ababab|[1, 2, 1, 2]|-6:2:7:5:16:4|True:True:False|2:4:1200:<class 'int'>|255|0b1010:0o12:0xff:'A':True|[11, 22]|0|(1,)|True",
            eval(code)
        )
    }

    @Test
    fun syntaxCheckerAndEditorAutocomplete_fullParity() {
        // No false positives on valid full-scope constructs
        val valid = """
            def helper(a, b=1, *args, flag=False, **kwargs):
                return sorted(args, key=lambda x: x, reverse=flag)
            x = helper(1, 2, 5, 3, flag=True, extra=9)
            return f"{x}"
        """.trimIndent()
        assertCleanSyntax(valid)

        // Real errors must be flagged
        val badParamOrder = PythonSyntaxChecker.check("def f(**kw, a=1):\n    return 1")
        assertTrue(badParamOrder.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        val badBareExceptOrder = PythonSyntaxChecker.check("try:\n    x = 1\nexcept:\n    pass\nexcept ValueError:\n    pass")
        assertTrue(badBareExceptOrder.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        val divZero = PythonSyntaxChecker.check("return 10 / 0")
        assertTrue(divZero.any { it.severity == PythonSyntaxChecker.Severity.WARNING })

        val dupKw = PythonSyntaxChecker.check("sorted([1, 2], reverse=True, reverse=False)")
        assertTrue(dupKw.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        val nonlocalTop = PythonSyntaxChecker.check("nonlocal x\nreturn 1")
        assertTrue(nonlocalTop.any { it.severity == PythonSyntaxChecker.Severity.ERROR })

        // Dot method autocomplete
        val methodSuggs = PythonEditorUtils.getAutocompleteSuggestions("s.st", 4)
        assertTrue(methodSuggs.any { it.insertText.startsWith("strip") })
        assertTrue(methodSuggs.any { it.insertText.startsWith("startswith") })
    }

    @Test
    fun braceSetAndConditionalAssignmentDiagnostics_catchUserMistakes() {
        val buggy = """
            if isinstance({tokens['mLoad74']}, int):
                Mload74 = {tokens['mLoad74']}
            if isinstance({tokens['mLoad74']}, str):
                Mload74 = {tokens['mLoad74']}.replace('Amp', '')
            return f"Max Load - {Mload74}"
        """.trimIndent()

        val diags = PythonSyntaxChecker.check(buggy, selectedSources = listOf("tokens"))
        assertTrue(
            "Expected ERROR for .replace() on set literal, got: $diags",
            diags.any { it.severity == PythonSyntaxChecker.Severity.ERROR && it.message.contains("replace") }
        )
        assertTrue(
            "Expected WARNING for isinstance({...}, int/str), got: $diags",
            diags.any { it.severity == PythonSyntaxChecker.Severity.WARNING && it.message.contains("isinstance") }
        )
        assertTrue(
            "Expected WARNING for conditional-only Mload74, got: $diags",
            diags.any { it.severity == PythonSyntaxChecker.Severity.WARNING && it.message.contains("Mload74") && it.message.contains("if") }
        )

        // Properly fixed version with default init and no stray { } outside f-string must have 0 diagnostics and evaluate cleanly
        val fixed = """
            tokens = {"mLoad74": "120Amp"}
            Mload74 = ""
            if isinstance(tokens['mLoad74'], int):
                Mload74 = tokens['mLoad74']
            if isinstance(tokens['mLoad74'], str):
                Mload74 = tokens['mLoad74'].replace('Amp', '')
            return f"Max Load - {Mload74}"
        """.trimIndent()
        assertCleanSyntax(fixed, sources = listOf("tokens"))
        assertEquals("Max Load - 120", eval(fixed))

        // Definite assignment across if/else or returning else must also be clean
        val ifElseDefinite = """
            flag = True
            if flag:
                val = "A"
            else:
                val = "B"
            return val
        """.trimIndent()
        assertCleanSyntax(ifElseDefinite)

        val elseReturns = """
            flag = True
            if flag:
                val = "A"
            else:
                return "ERR"
            return val
        """.trimIndent()
        assertCleanSyntax(elseReturns)
    }

    @Test
    fun pythonOutputAndCrossTokenTypePreservation_work() {
        // Direct script returns preserve true Python 3.11 representation for every type
        assertEquals("[]", eval("return []"))
        assertEquals("[1, 'a', True, None]", eval("return [1, 'a', True, None]"))
        assertEquals("{}", eval("return {}"))
        assertEquals("{'k': [1, 2], 's': 'ok'}", eval("return {'k': [1, 2], 's': 'ok'}"))
        assertEquals("()", eval("return ()"))
        assertEquals("(7,)", eval("return (7,)"))
        assertEquals("(1, 'x')", eval("return (1, 'x')"))
        assertEquals("set()", eval("return set()"))
        assertEquals("{1, 2}", eval("return {1, 2}"))
        assertEquals("frozenset()", eval("return frozenset()"))
        assertEquals("frozenset({1, 2})", eval("return frozenset([1, 2])"))
        assertEquals("42", eval("return 42"))
        assertEquals("3.5", eval("return 3.5"))
        assertEquals("True", eval("return True"))
        assertEquals("False", eval("return False"))
        assertEquals("a, b", eval("return ', '.join(['a', 'b'])"))
        assertEquals("None", eval("return None"))
        assertEquals("", eval("if False:\n    return 1")) // No explicit return stays empty for template safety
        assertEquals("", eval("for _ in []:\n    pass"))
        assertEquals("", eval("x = 1")) // Assignment statement never leaks output
        assertEquals("", eval("x = [1, 2, 3]"))
        assertEquals("", eval("if True:\n    y = 5"))
        assertEquals("", eval("a = [1]\na += [2]"))
        assertEquals("[1, 2, 3]", eval("[1, 2, 3]")) // Bare expression returns exact Python output
        assertEquals("inf|-inf|nan|-0.0", eval("return f\"{float('inf')}|{float('-inf')}|{float('nan')}|{-0.0}\""))

        // print() captures actual stdout when no explicit return is used, and return wins over debug prints
        assertEquals("hi 42", eval("print('hi', 42)"))
        assertEquals("[1, 2]\n{'a': 1}", eval("print([1, 2])\nprint({'a': 1})"))
        assertEquals("a-b!", eval("print('a', 'b', sep='-', end='!')"))
        assertEquals("final", eval("print('debug')\nreturn 'final'"))

        // f-string, str(), .format(), join_non_empty
        assertEquals("None|[1, 2]|{'a': 1}", eval("return f\"{None}|{[1, 2]}|{str({'a': 1})}\""))
        assertEquals("A, B", eval("return join_non_empty(', ', ['A', None, '', 'B'])"))

        // Cross-token Python evaluation preserves native types inside tokens[...]
        val defaults = com.example.core.config.DefaultConfig.create()
        val ctx = com.example.core.engine.TokenEvalContext(
            date = "29/12/2026",
            mode = "R",
            feeders = defaults.feeders,
            validatedEvents = emptyList(),
            registerBlocks = emptyList(),
            report33Rows = emptyList(),
            dropdowns = defaults.dropdowns,
            remarksTemplates = defaults.remarksTemplates
        )
        fun scTok(id: String, key: String, code: String) = com.example.core.model.CustomTokenConfig(
            id = id,
            key = key,
            description = key,
            scriptSpec = ScriptTokenSpec(code = code, selectedSources = listOf("tokens"))
        )
        val tList = scTok("t1", "list_tok", "return [10, 20, 30]")
        val tDict = scTok("t2", "dict_tok", "return {'name': 'CIL', 'amp': 120}")
        val tInt = scTok("t3", "int_tok", "return 42")
        val tBool = scTok("t4", "bool_tok", "return True")
        val tNone = scTok("t5", "none_tok", "return None")
        val tStr = scTok("t6", "str_tok", "return ', '.join(['x', 'y'])")
        val tTuple = scTok("t7", "tuple_tok", "return (5, 6)")
        val tSilent = scTok("t9", "silent_tok", "for _ in []:\n    pass")
        val tPrinted = scTok("t10", "printed_tok", "print('hello', [1, 2])")
        val tSpaces = scTok("t11", "spaces_tok", "return '   '")
        val tConsumer = scTok(
            "t8",
            "consumer_tok",
            """
                l = tokens['list_tok']
                d = tokens['dict_tok']
                n = tokens['int_tok']
                b = tokens['bool_tok']
                nn = tokens['none_tok']
                s = tokens['str_tok']
                tp = tokens['tuple_tok']
                si = tokens['silent_tok']
                pr = tokens['printed_tok']
                sp = tokens['spaces_tok']
                return f"{type(l).__name__}:{len(l)}:{l[1]}|{type(d).__name__}:{d['name']}|{type(n).__name__}:{n + 8}|{type(b).__name__}:{b}|{nn is None}|{type(s).__name__}:{s}|{type(tp).__name__}:{tp[0]}|{type(si).__name__}:{si == ''}|{pr}|{len(sp)}"
            """.trimIndent()
        )
        val allList = listOf(tList, tDict, tInt, tBool, tNone, tStr, tTuple, tSilent, tPrinted, tSpaces, tConsumer)
        val allMap = allList.associateBy { it.key.lowercase() }
        val res = PythonMiniScriptEngine.evaluate(tConsumer.scriptSpec!!, ctx, allMap, selfKeyLower = "consumer_tok")
        assertTrue("Expected ok=true, got error=${res.error}", res.ok)
        assertEquals("list:3:20|dict:CIL|int:50|bool:True|True|str:x, y|tuple:5|str:True|hello [1, 2]|3", res.output)

        // TokenEngine output string for script tokens matches live output identically
        val tokListOut = com.example.core.engine.TokenEngine.evaluateToken(tList, ctx, allList)
        assertEquals("[10, 20, 30]", tokListOut.resolvedValue)
        assertEquals("[10, 20, 30]", tokListOut.displayValue)
        val tokStrOut = com.example.core.engine.TokenEngine.evaluateToken(tStr, ctx, allList)
        assertEquals("x, y", tokStrOut.resolvedValue)
        val tokPrintedOut = com.example.core.engine.TokenEngine.evaluateToken(tPrinted, ctx, allList)
        assertEquals("hello [1, 2]", tokPrintedOut.resolvedValue)
        val tokSilentOut = com.example.core.engine.TokenEngine.evaluateToken(tSilent, ctx, allList)
        assertEquals("", tokSilentOut.resolvedValue)
        val tokSpacesOut = com.example.core.engine.TokenEngine.evaluateToken(tSpaces, ctx, allList)
        assertEquals("   ", tokSpacesOut.resolvedValue)
        assertEquals("   ", tokSpacesOut.displayValue)
    }

    @Test
    fun realPython311FeaturesStdlibClassesGeneratorsMatchCaseAndSandboxWork() {
        val code = """
            import math
            import datetime
            import statistics

            class FeederStats:
                def __init__(self, loads):
                    self.loads = loads
                def peak(self):
                    return max(self.loads)

            def gen_sq(n):
                for i in range(1, n + 1):
                    yield i * i

            fs = FeederStats([10, 30, 20])
            avg = statistics.mean(fs.loads)
            root = int(math.sqrt(144))
            d = datetime.date(2026, 12, 30).strftime("%d/%m")
            sqs = list(gen_sq(3))

            status = "other"
            match fs.peak():
                case 30:
                    status = "peak30"
                case _:
                    status = "miss"

            return f"{fs.peak()}|{avg}|{root}|{d}|{sqs}|{status}"
        """.trimIndent()
        assertCleanSyntax(code)
        assertEquals("30|20|12|30/12|[1, 4, 9]|peak30", eval(code))

        // Blocked system module fails cleanly with ImportError in sandbox
        val blocked = evalError("import os\nreturn os.getcwd()")
        assertTrue("Expected sandbox restriction error, got: $blocked", blocked.contains("ImportError") || blocked.contains("restricted"))
    }
}

