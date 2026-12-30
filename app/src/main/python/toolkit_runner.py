import ast
import builtins
import io
import json
import math
import re
import sys
import traceback
from contextlib import redirect_stdout

_SENTINEL = object()

PYTHON_KEYWORDS = {
    "False", "None", "True", "and", "as", "assert", "async", "await",
    "break", "class", "continue", "def", "del", "elif", "else", "except",
    "finally", "for", "from", "global", "if", "import", "in", "is",
    "lambda", "nonlocal", "not", "or", "pass", "raise", "return", "try",
    "while", "with", "yield", "match", "case",
}

SOURCE_NAMES = {
    "register", "report33", "events", "feeders", "tabs", "tokens", "remarks", "meta"
}

ALLOWED_STDLIB_MODULES = {
    "math", "re", "datetime", "time", "calendar", "json", "collections",
    "itertools", "functools", "statistics", "decimal", "fractions",
    "random", "string", "bisect", "heapq", "copy", "enum",
    "dataclasses", "typing", "operator", "textwrap", "unicodedata",
}

BLOCKED_MODULES = {
    "os", "sys", "subprocess", "socket", "shutil", "pathlib", "ctypes",
    "urllib", "http", "ftplib", "smtplib", "ssl", "importlib",
    "multiprocessing", "threading", "_thread", "tempfile", "glob",
    "sqlite3", "builtins", "gc", "inspect", "traceback", "code",
    "pty", "fcntl", "signal", "io", "_io", "posix", "nt",
}

APP_HELPER_NAMES = {
    "re_find", "re_sub", "re_match", "hhmm_to_min", "min_to_hhmm", "time_diff",
    "hhmm", "minutes", "fmt_dur", "dot_fmt", "safe_int", "safe_float",
    "join_non_empty", "unique", "contains", "to_dict",
}

BUILTIN_NAMES = set(builtins.__dict__.keys()) | APP_HELPER_NAMES | {
    "True", "False", "None",
    "Exception", "BaseException", "ValueError", "TypeError", "KeyError",
    "IndexError", "ZeroDivisionError", "AssertionError", "RuntimeError",
    "NameError", "AttributeError", "RecursionError", "SyntaxError", "ImportError",
    "StopIteration",
}

NON_SET_METHODS = {
    "replace", "strip", "lstrip", "rstrip", "split", "rsplit", "splitlines",
    "upper", "lower", "casefold", "title", "capitalize", "swapcase",
    "find", "rfind", "index", "rindex", "startswith", "endswith",
    "removeprefix", "removesuffix", "zfill", "join", "format",
    "partition", "rpartition", "count",
    "isdigit", "isdecimal", "isalpha", "isalnum", "isspace", "islower", "isupper", "isnumeric", "istitle",
    "append", "extend", "insert", "reverse", "sort",
    "get", "setdefault", "keys", "values", "items", "popitem", "fromkeys",
}


class _ToolkitStepLimitError(BaseException):
    pass


def _normalize_code(raw: str) -> str:
    if raw is None:
        return ""
    return raw.replace("\r\n", "\n").replace("\r", "\n").replace("\u00A0", " ")


def _wrap_ast_in_main(module_node: ast.Module, param_names: list[str]) -> ast.Module:
    """
    Wrap parsed Module AST inside `def __toolkit_main__(...):` at the AST level so
    multiline strings, raw strings, line continuations, and 1-based line/column offsets
    remain 100% untouched while CPython supports top-level `return` natively.
    """
    clean_params = [p.strip() for p in (param_names or []) if p and p.strip().isidentifier()]
    args_node = ast.arguments(
        posonlyargs=[],
        args=[ast.arg(arg=p) for p in clean_params],
        vararg=None,
        kwonlyargs=[],
        kw_defaults=[],
        kwarg=None,
        defaults=[],
    )
    body = list(module_node.body)
    global_names = _collect_global_names(module_node)
    if global_names:
        body.insert(0, ast.Global(names=global_names))
    if not body:
        body = [ast.Pass()]
    fn_def = ast.FunctionDef(
        name="__toolkit_main__",
        args=args_node,
        body=body,
        decorator_list=[],
        returns=None,
        lineno=1,
        col_offset=0,
    )
    wrapped = ast.Module(body=[fn_def], type_ignores=[])
    ast.fix_missing_locations(wrapped)
    return wrapped


def _collect_global_names(node: ast.AST) -> list[str]:
    names: list[str] = []
    seen: set[str] = set()
    for sub in ast.walk(node):
        if isinstance(sub, ast.Global):
            for nm in sub.names:
                if nm not in seen:
                    seen.add(nm)
                    names.append(nm)
    return names


def _transform_top_level_for_exec(fn_node: ast.FunctionDef) -> None:
    body = fn_node.body
    sentinel_expr = ast.Name(id="__TOOLKIT_NO_RETURN__", ctx=ast.Load())
    if body and isinstance(body[-1], ast.Expr):
        last_expr = body[-1]
        assign = ast.Assign(
            targets=[ast.Name(id="__toolkit_last__", ctx=ast.Store())],
            value=last_expr.value,
        )
        ret = ast.Return(
            value=ast.IfExp(
                test=ast.Compare(
                    left=ast.Name(id="__toolkit_last__", ctx=ast.Load()),
                    ops=[ast.Is()],
                    comparators=[ast.Constant(value=None)],
                ),
                body=sentinel_expr,
                orelse=ast.Name(id="__toolkit_last__", ctx=ast.Load()),
            )
        )
        body[-1] = assign
        body.append(ret)
    else:
        body.append(ast.Return(value=sentinel_expr))



# ---------------------------------------------------------------------------
# App Substation & Utility Builtins
# ---------------------------------------------------------------------------

def _parse_hhmm_to_min(raw) -> int | None:
    s = ("" if raw is None else str(raw)).strip().replace(":", "")
    if len(s) != 4 or not s.isdigit():
        return None
    h = int(s[:2])
    m = int(s[2:])
    if h < 0 or h > 24 or m < 0 or m > 59 or (h == 24 and m > 0):
        return None
    return h * 60 + m


def _minutes_to_hhmm(mins: int) -> str:
    m = max(0, int(mins))
    return f"{m // 60:02d}{m % 60:02d}"


def re_find(pattern, text):
    try:
        return re.findall(str(pattern), str(text))
    except re.error as e:
        raise ValueError(f"Invalid regex: {e}")


def re_sub(pattern, repl, text):
    try:
        return re.sub(str(pattern), str(repl), str(text))
    except re.error as e:
        raise ValueError(f"Invalid regex: {e}")


def re_match(pattern, text):
    try:
        return bool(re.search(str(pattern), str(text)))
    except re.error as e:
        raise ValueError(f"Invalid regex: {e}")


def hhmm_to_min(raw=""):
    m = _parse_hhmm_to_min(raw)
    return m if m is not None else -1


def min_to_hhmm(mins=0):
    return _minutes_to_hhmm(max(0, int(mins)))


def time_diff(se, tak):
    s = _parse_hhmm_to_min(se)
    e = _parse_hhmm_to_min(tak)
    if s is None or e is None:
        return ""
    diff = (e - s) if e >= s else (1440 - s + e)
    return _minutes_to_hhmm(diff)


def hhmm(mins=0):
    return _minutes_to_hhmm(max(0, int(mins)))


def minutes(raw=""):
    m = _parse_hhmm_to_min(raw)
    return m if m is not None else 0


def fmt_dur(mins=0):
    return _minutes_to_hhmm(max(0, int(mins)))


def dot_fmt(raw=""):
    clean = str(raw).strip()
    m = _parse_hhmm_to_min(clean)
    if m is not None:
        return f"{m // 60}.{m % 60:02d}"
    return clean


def safe_int(val=None, default=0):
    d = int(default) if default is not None else 0
    if isinstance(val, bool):
        return 1 if val else 0
    if isinstance(val, (int, float)):
        return int(val)
    if isinstance(val, str):
        s = val.strip().replace(",", "")
        if not s:
            return d
        try:
            return int(float(s))
        except ValueError:
            return d
    return d


def safe_float(val=None, default=0.0):
    d = float(default) if default is not None else 0.0
    if isinstance(val, bool):
        return 1.0 if val else 0.0
    if isinstance(val, (int, float)):
        return float(val)
    if isinstance(val, str):
        s = val.strip().replace(",", "")
        if not s:
            return d
        try:
            return float(s)
        except ValueError:
            return d
    return d


def join_non_empty(sep=", ", items=None):
    if items is None:
        return ""
    parts = []
    for it in items:
        if it is None:
            continue
        s = str(it).strip()
        if s:
            parts.append(s)
    return str(sep).join(parts)


def unique(items=None):
    if items is None:
        return []
    out = []
    for it in items:
        if not any(ex == it and type(ex) is type(it) or (isinstance(ex, (int, float)) and isinstance(it, (int, float)) and not isinstance(ex, bool) and not isinstance(it, bool) and ex == it) for ex in out):
            out.append(it)
    return out


def contains(haystack=None, needle=None):
    if haystack is None or needle is None:
        return False
    n_low = str(needle).lower()
    if isinstance(haystack, str):
        return n_low in haystack.lower()
    if isinstance(haystack, dict):
        return any(k == needle or str(k) == str(needle) for k in haystack.keys())
    if isinstance(haystack, (list, tuple, set, frozenset)):
        return any(str(x).lower() == n_low for x in haystack)
    return False


def to_dict(items=None):
    if items is None:
        return {}
    out = {}
    for pair in items:
        lst = list(pair)
        if len(lst) >= 2:
            out[lst[0]] = lst[1]
    return out


def _safe_import(name, globals=None, locals=None, fromlist=(), level=0):
    top = (name or "").split(".")[0]
    if level != 0:
        raise ImportError("Relative imports allowed nahi hain.")
    if top in BLOCKED_MODULES or top not in ALLOWED_STDLIB_MODULES:
        raise ImportError(
            f"Module '{top}' offline substation sandbox me restricted hai "
            f"(safe modules: math, re, datetime, json, collections, itertools, functools, statistics)."
        )
    return __import__(name, globals, locals, fromlist, level)


def _build_sandbox_globals(sources: dict, params: dict) -> dict:
    raw_builtins = builtins.__dict__
    safe_builtins = {}
    blocked_builtin_names = {
        "open", "exec", "eval", "compile", "__import__", "input", "breakpoint", "exit", "quit"
    }
    for k, v in raw_builtins.items():
        if k not in blocked_builtin_names and not k.startswith("_"):
            safe_builtins[k] = v
    safe_builtins["__import__"] = _safe_import
    safe_builtins["__build_class__"] = raw_builtins["__build_class__"]
    safe_builtins["__name__"] = "__main__"

    env = {
        "__builtins__": safe_builtins,
        "__TOOLKIT_NO_RETURN__": _SENTINEL,
        "re_find": re_find,
        "re_sub": re_sub,
        "re_match": re_match,
        "hhmm_to_min": hhmm_to_min,
        "min_to_hhmm": min_to_hhmm,
        "time_diff": time_diff,
        "hhmm": hhmm,
        "minutes": minutes,
        "fmt_dur": fmt_dur,
        "dot_fmt": dot_fmt,
        "safe_int": safe_int,
        "safe_float": safe_float,
        "join_non_empty": join_non_empty,
        "unique": unique,
        "contains": contains,
        "to_dict": to_dict,
    }
    for s_name in SOURCE_NAMES:
        default_val = [] if s_name in ("register", "report33", "events", "feeders") else {}
        env[s_name] = sources.get(s_name, default_val)
    for k, v in (params or {}).items():
        env[k] = v
    return env


def _decode_typed_value(entry):
    if not isinstance(entry, dict) or "__kind__" not in entry:
        return entry
    kind = entry.get("__kind__")
    val = entry.get("value")
    if kind == "none":
        return None
    if kind == "bool":
        return bool(val)
    if kind == "int":
        return int(val)
    if kind == "float":
        if val == "inf":
            return float("inf")
        if val == "-inf":
            return float("-inf")
        if val == "nan":
            return float("nan")
        return float(val)
    if kind == "str":
        return str(val)
    if kind == "list":
        return [_decode_typed_value(x) for x in (val or [])]
    if kind == "tuple":
        return tuple(_decode_typed_value(x) for x in (val or []))
    if kind == "set":
        return set(_decode_typed_value(x) for x in (val or []))
    if kind == "frozenset":
        return frozenset(_decode_typed_value(x) for x in (val or []))
    if kind == "dict":
        return {_decode_typed_value(k): _decode_typed_value(v) for k, v in (val or [])}
    return val


def _encode_typed_value(val):
    if val is None:
        return {"__kind__": "none", "value": None}
    if isinstance(val, bool):
        return {"__kind__": "bool", "value": val}
    if isinstance(val, int):
        return {"__kind__": "int", "value": val}
    if isinstance(val, float):
        if math.isnan(val):
            return {"__kind__": "float", "value": "nan"}
        if math.isinf(val):
            return {"__kind__": "float", "value": "inf" if val > 0 else "-inf"}
        return {"__kind__": "float", "value": val}
    if isinstance(val, str):
        return {"__kind__": "str", "value": val}
    if isinstance(val, list):
        return {"__kind__": "list", "value": [_encode_typed_value(x) for x in val]}
    if isinstance(val, tuple):
        return {"__kind__": "tuple", "value": [_encode_typed_value(x) for x in val]}
    if isinstance(val, set):
        return {"__kind__": "set", "value": [_encode_typed_value(x) for x in val]}
    if isinstance(val, frozenset):
        return {"__kind__": "frozenset", "value": [_encode_typed_value(x) for x in val]}
    if isinstance(val, dict):
        try:
            return {"__kind__": "dict", "value": [[_encode_typed_value(k), _encode_typed_value(v)] for k, v in val.items()]}
        except Exception:
            return {"__kind__": "str", "value": str(val)}
    return {"__kind__": "str", "value": str(val)}


# ---------------------------------------------------------------------------
# Diagnostics & AST Semantic Analysis (Real CPython 3.11)
# ---------------------------------------------------------------------------

def _add_diag(diags: list[dict], line: int, col: int, severity: str, message: str, hint: str = ""):
    diags.append({
        "line": max(1, int(line)),
        "column": max(1, int(col)),
        "severity": severity,
        "message": message,
        "hint": hint,
    })


def _translate_syntax_error(exc: SyntaxError, total_lines: int) -> tuple[int, int, str, str]:
    line = max(1, min(total_lines if total_lines > 0 else 1, exc.lineno if exc.lineno is not None else 1))
    col = max(1, exc.offset if exc.offset is not None else 1)
    msg = exc.msg or "Syntax error"
    ename = type(exc).__name__
    hint = ""
    if isinstance(exc, IndentationError):
        if "unexpected indent" in msg and line == 1:
            msg = "Shuru ki line me extra space/indent nahi hona chahiye (IndentationError: unexpected indent)"
            hint = "Line 1 ko column 1 se shuru karein."
        else:
            msg = f"IndentationError: {msg}"
            hint = "4 spaces indentation aur block alignment check karein."
    else:
        if "valid expression required before '}'" in msg:
            msg = "f-string: empty expression '{}' not allowed"
        msg = f"{ename}: {msg}"
    return line, col, msg, hint


def _walk_ast_semantics(
    stmts: list[ast.stmt],
    lines: list[str],
    selected_sources: list[str],
    params: list[str],
    diags: list[dict],
):
    root_scope = set(BUILTIN_NAMES) | PYTHON_KEYWORDS
    for p in params or []:
        if p and p.strip():
            root_scope.add(p.strip())
    has_source_filter = bool(selected_sources) or bool(params)
    for s in selected_sources or []:
        clean = s.strip()
        if clean:
            root_scope.add(clean)
            root_scope.add(clean.lower())

    for st in stmts:
        if isinstance(st, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
            root_scope.add(st.name)
        elif isinstance(st, ast.Import):
            for alias in st.names:
                root_scope.add(alias.asname or alias.name.split(".")[0])
        elif isinstance(st, ast.ImportFrom):
            for alias in st.names:
                if alias.name != "*":
                    root_scope.add(alias.asname or alias.name)

    reported_undefined: set[str] = set()
    reported_conditional: set[str] = set()
    conditional_assigned: dict[str, int] = {}

    def adj_line(node) -> int:
        ln = getattr(node, "lineno", 1)
        return max(1, min(len(lines) if lines else 1, ln))

    def adj_col(node) -> int:
        col = getattr(node, "col_offset", 0)
        return max(1, col + 1)

    def warn_undefined(name: str, line_no: int, col_no: int):
        if name in conditional_assigned:
            if name not in reported_conditional:
                reported_conditional.add(name)
                c_line = conditional_assigned[name]
                _add_diag(
                    diags, line_no, col_no, "WARNING",
                    f"Variable '{name}' sirf 'if' block (line {c_line}) me define hua hai — condition false hone par 'defined nahi hai' error aayega.",
                    f"Pehle default value set karein (jaise: {name} = \"\") ya 'else:' branch me '{name}' define karein."
                )
            return
        if has_source_filter and name not in reported_undefined:
            reported_undefined.add(name)
            hint = (
                f"Data Sources tab me '{name}' select karein."
                if name.lower() in SOURCE_NAMES
                else "Data Sources tab me check karein ya variable define karein."
            )
            _add_diag(
                diags, line_no, col_no, "WARNING",
                f"Name '{name}' selected sources ya params me nahi mila.",
                hint
            )

    def collect_target_names(tgt, out: set[str]):
        if isinstance(tgt, ast.Name):
            out.add(tgt.id)
        elif isinstance(tgt, (ast.Tuple, ast.List)):
            for elt in tgt.elts:
                collect_target_names(elt, out)
        elif isinstance(tgt, ast.Starred):
            collect_target_names(tgt.value, out)

    def walk_target_subexprs(tgt, scope: set[str]):
        if isinstance(tgt, ast.Subscript):
            walk_expr(tgt.value, scope)
            walk_expr(tgt.slice, scope)
        elif isinstance(tgt, ast.Attribute):
            walk_expr(tgt.value, scope)
        elif isinstance(tgt, (ast.Tuple, ast.List)):
            for elt in tgt.elts:
                walk_target_subexprs(elt, scope)
        elif isinstance(tgt, ast.Starred):
            walk_target_subexprs(tgt.value, scope)

    def check_target_defined_for_read(tgt, scope: set[str]):
        if isinstance(tgt, ast.Name):
            if tgt.id not in scope:
                warn_undefined(tgt.id, adj_line(tgt), adj_col(tgt))
        elif isinstance(tgt, ast.Subscript):
            walk_expr(tgt.value, scope)
            walk_expr(tgt.slice, scope)
        elif isinstance(tgt, ast.Attribute):
            walk_expr(tgt.value, scope)
        elif isinstance(tgt, (ast.Tuple, ast.List)):
            for elt in tgt.elts:
                check_target_defined_for_read(elt, scope)

    def block_always_terminates(body: list[ast.stmt]) -> bool:
        if not body:
            return False
        last = body[-1]
        if isinstance(last, (ast.Return, ast.Raise, ast.Break, ast.Continue)):
            return True
        if isinstance(last, ast.If) and last.orelse:
            return block_always_terminates(last.body) and block_always_terminates(last.orelse)
        return False

    def walk_comprehensions(generators: list[ast.comprehension], scope: set[str]) -> set[str]:
        inner = set(scope)
        for gen in generators:
            walk_expr(gen.iter, inner)
            collect_target_names(gen.target, inner)
            walk_target_subexprs(gen.target, inner)
            for flt in gen.ifs:
                walk_expr(flt, inner)
        return inner

    def walk_expr(expr, scope: set[str]):
        if expr is None:
            return
        ln = adj_line(expr)
        cl = adj_col(expr)
        if isinstance(expr, ast.Name):
            if isinstance(expr.ctx, ast.Load) and expr.id not in scope:
                warn_undefined(expr.id, ln, cl)
        elif isinstance(expr, ast.JoinedStr):
            for v in expr.values:
                if isinstance(v, ast.FormattedValue):
                    walk_expr(v.value, scope)
                    if v.format_spec is not None:
                        walk_expr(v.format_spec, scope)
        elif isinstance(expr, (ast.List, ast.Tuple)):
            for el in expr.elts:
                walk_expr(el, scope)
        elif isinstance(expr, ast.Set):
            if len(expr.elts) == 1 and isinstance(expr.elts[0], (ast.Subscript, ast.Call, ast.Attribute)):
                _add_diag(
                    diags, ln, cl, "WARNING",
                    "Code me '{...}' sirf f\"...\" string ke andar value nikalne ke liye hota hai — bahar '{...}' likhne se Python 'set' ban jata hai.",
                    "'{ }' hata kar seedha expression likhein (jaise: tokens['key'])."
                )
            for el in expr.elts:
                walk_expr(el, scope)
        elif isinstance(expr, ast.Dict):
            seen_keys = set()
            for k, v in zip(expr.keys, expr.values):
                if k is not None:
                    if isinstance(k, ast.Constant) and isinstance(k.value, (str, int, float, bool)):
                        tag = (type(k.value), k.value)
                        if tag in seen_keys:
                            _add_diag(
                                diags, adj_line(k), adj_col(k), "WARNING",
                                f"Dict me duplicate key mila ({k.value}).",
                                "Baad wali value purani ko overwrite kar degi."
                            )
                        seen_keys.add(tag)
                    walk_expr(k, scope)
                walk_expr(v, scope)
        elif isinstance(expr, (ast.ListComp, ast.SetComp, ast.GeneratorExp)):
            inner = walk_comprehensions(expr.generators, scope)
            walk_expr(expr.elt, inner)
        elif isinstance(expr, ast.DictComp):
            inner = walk_comprehensions(expr.generators, scope)
            walk_expr(expr.key, inner)
            walk_expr(expr.value, inner)
        elif isinstance(expr, ast.Lambda):
            inner = set(scope)
            all_args = (
                list(expr.args.posonlyargs)
                + list(expr.args.args)
                + list(expr.args.kwonlyargs)
            )
            if expr.args.vararg:
                all_args.append(expr.args.vararg)
            if expr.args.kwarg:
                all_args.append(expr.args.kwarg)
            for d in list(expr.args.defaults) + list(expr.args.kw_defaults):
                if d is not None:
                    walk_expr(d, scope)
            for a in all_args:
                inner.add(a.arg)
            walk_expr(expr.body, inner)
        elif isinstance(expr, (ast.UnaryOp, ast.Await, ast.Starred)):
            walk_expr(getattr(expr, "operand", getattr(expr, "value", None)), scope)
        elif isinstance(expr, ast.BinOp):
            walk_expr(expr.left, scope)
            walk_expr(expr.right, scope)
            if isinstance(expr.op, (ast.Div, ast.FloorDiv, ast.Mod)):
                if isinstance(expr.right, ast.Constant) and isinstance(expr.right.value, (int, float)) and expr.right.value == 0:
                    op_sym = "/" if isinstance(expr.op, ast.Div) else ("//" if isinstance(expr.op, ast.FloorDiv) else "%")
                    _add_diag(
                        diags, adj_line(expr.right), adj_col(expr.right), "WARNING",
                        f"Zero se '{op_sym}' division/modulo runtime error dega (ZeroDivisionError)."
                    )
        elif isinstance(expr, ast.BoolOp):
            for v in expr.values:
                walk_expr(v, scope)
        elif isinstance(expr, ast.Compare):
            walk_expr(expr.left, scope)
            for c in expr.comparators:
                walk_expr(c, scope)
        elif isinstance(expr, ast.IfExp):
            walk_expr(expr.test, scope)
            walk_expr(expr.body, scope)
            walk_expr(expr.orelse, scope)
        elif isinstance(expr, ast.Call):
            if (
                isinstance(expr.func, ast.Attribute)
                and isinstance(expr.func.value, ast.Set)
                and expr.func.attr in NON_SET_METHODS
            ):
                _add_diag(
                    diags, ln, adj_col(expr.func), "ERROR",
                    f"Set literal '{{...}}' par '.{expr.func.attr}()' method nahi chalta (AttributeError).",
                    "Agar string/dict/list value chahiye to '{ }' hata kar seedha variable ya tokens['key'] likhein."
                )
            if (
                isinstance(expr.func, ast.Name)
                and expr.func.id == "isinstance"
                and len(expr.args) >= 2
                and isinstance(expr.args[0], ast.Set)
                and isinstance(expr.args[1], ast.Name)
                and expr.args[1].id not in ("set", "frozenset")
            ):
                _add_diag(
                    diags, ln, adj_col(expr.args[0]), "WARNING",
                    f"isinstance({{...}}, {expr.args[1].id}) hamesha False hoga kyunki '{{...}}' ek Python 'set' hai, '{expr.args[1].id}' nahi.",
                    "Condition me '{ }' hata kar seedha tokens['key'] ya variable likhein."
                )
            walk_expr(expr.func, scope)
            for a in expr.args:
                walk_expr(a, scope)
            for kw in expr.keywords:
                walk_expr(kw.value, scope)
        elif isinstance(expr, ast.Attribute):
            walk_expr(expr.value, scope)
        elif isinstance(expr, ast.Subscript):
            walk_expr(expr.value, scope)
            walk_expr(expr.slice, scope)
        elif isinstance(expr, ast.Slice):
            walk_expr(expr.lower, scope)
            walk_expr(expr.upper, scope)
            walk_expr(expr.step, scope)
        elif isinstance(expr, ast.NamedExpr):
            walk_expr(expr.value, scope)
            if isinstance(scope, set):
                scope.add(expr.target.id)

    def walk_block(body: list[ast.stmt], scope: set[str], in_loop: bool, in_func: bool):
        for st in body:
            ln = adj_line(st)
            cl = adj_col(st)
            if isinstance(st, ast.Expr):
                walk_expr(st.value, scope)
            elif isinstance(st, ast.Assign):
                walk_expr(st.value, scope)
                for tgt in st.targets:
                    walk_target_subexprs(tgt, scope)
                    collect_target_names(tgt, scope)
            elif isinstance(st, ast.AnnAssign):
                if st.value is not None:
                    walk_expr(st.value, scope)
                walk_target_subexprs(st.target, scope)
                if st.value is not None:
                    collect_target_names(st.target, scope)
            elif isinstance(st, ast.AugAssign):
                walk_expr(st.value, scope)
                check_target_defined_for_read(st.target, scope)
                collect_target_names(st.target, scope)
            elif isinstance(st, ast.If):
                walk_expr(st.test, scope)
                then_scope = set(scope)
                walk_block(st.body, then_scope, in_loop, in_func)
                then_added = then_scope - scope

                all_new = set(then_added)
                falling_defs = []
                if not block_always_terminates(st.body):
                    falling_defs.append(then_added)

                if st.orelse:
                    else_scope = set(scope)
                    walk_block(st.orelse, else_scope, in_loop, in_func)
                    else_added = else_scope - scope
                    all_new |= else_added
                    if not block_always_terminates(st.orelse):
                        falling_defs.append(else_added)

                    if falling_defs:
                        definite = set.intersection(*falling_defs)
                        scope |= definite
                        for nm in all_new - definite:
                            if nm not in scope:
                                conditional_assigned.setdefault(nm, ln)
                else:
                    for nm in all_new:
                        if nm not in scope:
                            conditional_assigned.setdefault(nm, ln)
            elif isinstance(st, (ast.For, ast.AsyncFor)):
                walk_expr(st.iter, scope)
                walk_target_subexprs(st.target, scope)
                collect_target_names(st.target, scope)
                walk_block(st.body, scope, True, in_func)
                if st.orelse:
                    walk_block(st.orelse, scope, False, in_func)
            elif isinstance(st, ast.While):
                walk_expr(st.test, scope)
                walk_block(st.body, scope, True, in_func)
                if st.orelse:
                    walk_block(st.orelse, scope, False, in_func)
            elif isinstance(st, (ast.With, ast.AsyncWith)):
                for item in st.items:
                    walk_expr(item.context_expr, scope)
                    if item.optional_vars is not None:
                        collect_target_names(item.optional_vars, scope)
                walk_block(st.body, scope, in_loop, in_func)
            elif isinstance(st, ast.Try):
                walk_block(st.body, scope, in_loop, in_func)
                for h in st.handlers:
                    if h.type is not None:
                        walk_expr(h.type, scope)
                    if h.name:
                        scope.add(h.name)
                    walk_block(h.body, scope, in_loop, in_func)
                if st.orelse:
                    walk_block(st.orelse, scope, in_loop, in_func)
                if st.finally_body if hasattr(st, "finally_body") else st.finalbody:
                    walk_block(st.finalbody, scope, in_loop, in_func)
            elif isinstance(st, (ast.FunctionDef, ast.AsyncFunctionDef)):
                scope.add(st.name)
                fn_scope = set(scope)
                for d in list(st.args.defaults) + list(st.args.kw_defaults):
                    if d is not None:
                        walk_expr(d, scope)
                for dec in st.decorator_list:
                    walk_expr(dec, scope)
                all_args = (
                    list(st.args.posonlyargs)
                    + list(st.args.args)
                    + list(st.args.kwonlyargs)
                )
                if st.args.vararg:
                    all_args.append(st.args.vararg)
                if st.args.kwarg:
                    all_args.append(st.args.kwarg)
                for a in all_args:
                    fn_scope.add(a.arg)
                for inner_st in st.body:
                    if isinstance(inner_st, (ast.FunctionDef, ast.AsyncFunctionDef, ast.ClassDef)):
                        fn_scope.add(inner_st.name)
                    elif isinstance(inner_st, (ast.Global, ast.Nonlocal)):
                        fn_scope.update(inner_st.names)
                walk_block(st.body, fn_scope, False, True)
            elif isinstance(st, ast.ClassDef):
                scope.add(st.name)
                for b in st.bases:
                    walk_expr(b, scope)
                cls_scope = set(scope)
                walk_block(st.body, cls_scope, False, False)
            elif isinstance(st, ast.Return):
                walk_expr(st.value, scope)
            elif isinstance(st, ast.Raise):
                walk_expr(st.exc, scope)
                walk_expr(st.cause, scope)
            elif isinstance(st, ast.Assert):
                walk_expr(st.test, scope)
                walk_expr(st.msg, scope)
            elif isinstance(st, ast.Delete):
                for tgt in st.targets:
                    check_target_defined_for_read(tgt, scope)
            elif isinstance(st, ast.Import):
                for alias in st.names:
                    mod = alias.name.split(".")[0]
                    scope.add(alias.asname or mod)
                    if mod in BLOCKED_MODULES or mod not in ALLOWED_STDLIB_MODULES:
                        _add_diag(
                            diags, ln, cl, "WARNING",
                            f"'import {alias.name}' offline sandbox me restricted hai (math, re, datetime, json safe modules use karein).",
                            "System/network modules Android sandbox me allowed nahi hain."
                        )
            elif isinstance(st, ast.ImportFrom):
                mod = (st.module or "").split(".")[0]
                for alias in st.names:
                    if alias.name != "*":
                        scope.add(alias.asname or alias.name)
                if mod in BLOCKED_MODULES or mod not in ALLOWED_STDLIB_MODULES:
                    _add_diag(
                        diags, ln, cl, "WARNING",
                        f"'from {st.module} import ...' offline sandbox me restricted hai.",
                        "Sirf safe stdlib modules (math, re, datetime, json) use karein."
                    )
            elif isinstance(st, ast.Global):
                scope.update(st.names)
            elif isinstance(st, ast.Match):
                walk_expr(st.subject, scope)
                def _collect_match_names(pat, out: set[str]):
                    if isinstance(pat, ast.MatchAs):
                        if pat.name:
                            out.add(pat.name)
                        if pat.pattern is not None:
                            _collect_match_names(pat.pattern, out)
                    elif isinstance(pat, ast.MatchStar):
                        if pat.name:
                            out.add(pat.name)
                    elif isinstance(pat, ast.MatchSequence):
                        for p in pat.patterns:
                            _collect_match_names(p, out)
                    elif isinstance(pat, ast.MatchMapping):
                        if pat.rest:
                            out.add(pat.rest)
                        for k in pat.keys:
                            walk_expr(k, scope)
                        for p in pat.patterns:
                            _collect_match_names(p, out)
                    elif isinstance(pat, ast.MatchClass):
                        walk_expr(pat.cls, scope)
                        for p in pat.patterns + pat.kwd_patterns:
                            _collect_match_names(p, out)
                    elif isinstance(pat, ast.MatchOr):
                        for p in pat.patterns:
                            _collect_match_names(p, out)
                for case in st.cases:
                    case_scope = set(scope)
                    _collect_match_names(case.pattern, case_scope)
                    if case.guard is not None:
                        walk_expr(case.guard, case_scope)
                    walk_block(case.body, case_scope, in_loop, in_func)
            elif isinstance(st, ast.Nonlocal):
                if not in_func and not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
                    _add_diag(
                        diags, ln, cl, "ERROR",
                        "'nonlocal' sirf function ('def') ke andar hi use ho sakta hai."
                    )
                scope.update(st.names)
            elif isinstance(st, ast.Break):
                if not in_loop and not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
                    _add_diag(
                        diags, ln, cl, "ERROR",
                        "'break' sirf 'for' ya 'while' loop ke andar use ho sakta hai."
                    )
            elif isinstance(st, ast.Continue):
                if not in_loop and not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
                    _add_diag(
                        diags, ln, cl, "ERROR",
                        "'continue' sirf 'for' ya 'while' loop ke andar use ho sakta hai."
                    )

    walk_block(stmts, root_scope, in_loop=False, in_func=False)


def _fallback_line_checks(lines: list[str], diags: list[dict], primary_err_line: int):
    """
    When ast.parse() stops on the first fatal SyntaxError, still scan lines for obvious
    secondary issues (restricted imports, standalone break/continue, duplicate keys)
    so multi-error inputs surface cleanly in the diagnostic panel.
    """
    existing_err_lines = {d["line"] for d in diags if d["severity"] == "ERROR"}
    for idx, raw in enumerate(lines):
        ln = idx + 1
        stripped = raw.strip()
        if not stripped or stripped.startswith("#"):
            continue
        m_imp = re.match(r"^(?:import|from)\s+([A-Za-z_][A-Za-z0-9_]*)", stripped)
        if m_imp:
            mod = m_imp.group(1)
            if mod in BLOCKED_MODULES or mod not in ALLOWED_STDLIB_MODULES:
                if not any(d["line"] == ln and "import" in d["message"].lower() for d in diags):
                    _add_diag(
                        diags, ln, 1, "WARNING",
                        f"'import {mod}' offline sandbox me restricted hai.",
                        "math, re, datetime, json jaise safe modules use karein."
                    )
        if stripped in ("break", "continue") and ln not in existing_err_lines:
            has_loop_above = any(
                lines[j].lstrip().startswith(("for ", "while "))
                for j in range(max(0, idx - 10), idx)
            )
            if not has_loop_above and len(raw) - len(raw.lstrip(" ")) == 0:
                _add_diag(
                    diags, ln, 1, "ERROR",
                    f"'{stripped}' sirf 'for' ya 'while' loop ke andar use ho sakta hai."
                )
        # Single-line duplicate string dict keys
        if "{" in stripped and "}" in stripped and ":" in stripped:
            keys = re.findall(r"""(['"])([^'"]+)\1\s*:""", stripped)
            seen = set()
            for _, k in keys:
                if k in seen:
                    _add_diag(
                        diags, ln, 1, "WARNING",
                        f"Dict me duplicate key mila ({k})."
                    )
                    break
                seen.add(k)
        # Missing colon on obvious block headers on other lines
        if ln != primary_err_line and re.match(r"^(if|elif|while|for)\b.+", stripped) and not stripped.endswith(":") and "#" not in stripped:
            if not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
                _add_diag(diags, ln, len(raw.rstrip()) + 1, "ERROR", "SyntaxError: expected ':'")


def check_code(code: str, selected_sources: list[str] | None = None, params: list[str] | None = None) -> list[dict]:
    if not code or not code.strip():
        return [{
            "line": 1,
            "column": 1,
            "severity": "ERROR",
            "message": "Code empty hai — kam se kam ek expression ya `return ...` likhein.",
            "hint": "",
        }]

    norm = _normalize_code(code)
    lines = norm.split("\n")
    diags: list[dict] = []

    # Check unexpected leading indent on the very first non-blank, non-comment line
    for idx, raw in enumerate(lines):
        s = raw.strip()
        if not s or s.startswith("#"):
            continue
        if len(raw) > len(raw.lstrip(" \t")):
            _add_diag(
                diags, idx + 1, 1, "ERROR",
                "Shuru ki line me extra space/indent nahi hona chahiye (IndentationError: unexpected indent).",
                "Top-level code column 1 se shuru karein."
            )
        break

    total_lines = len(lines)
    tree: ast.Module | None = None
    parse_err: SyntaxError | None = None
    try:
        tree = ast.parse(norm, filename="<script>", mode="exec")
    except SyntaxError as exc:
        parse_err = exc

    if tree is not None:
        raw_body = list(tree.body)
        wrapped_tree = _wrap_ast_in_main(tree, params or [])
        # Run real CPython bytecode compiler pass (catches nonlocal, break/continue outside loop, duplicate args, etc.)
        try:
            compile(wrapped_tree, filename="<script>", mode="exec")
        except SyntaxError as exc:
            ln, col, msg, hint = _translate_syntax_error(exc, total_lines)
            if not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
                _add_diag(diags, ln, col, "ERROR", msg, hint)

        # Run semantic AST checks (warnings & domain rules)
        _walk_ast_semantics(raw_body, lines, selected_sources or [], params or [], diags)
    elif parse_err is not None:
        ln, col, msg, hint = _translate_syntax_error(parse_err, total_lines)
        if not any(d["line"] == ln and d["severity"] == "ERROR" for d in diags):
            _add_diag(diags, ln, col, "ERROR", msg, hint)
        _fallback_line_checks(lines, diags, ln)

    # Deduplicate same (line, severity, message)
    unique_diags = []
    seen = set()
    for d in diags:
        key = (d["line"], d["severity"], d["message"])
        if key not in seen:
            seen.add(key)
            unique_diags.append(d)

    unique_diags.sort(key=lambda d: (0 if d["severity"] == "ERROR" else 1, d["line"], d["column"]))
    return unique_diags


def check_code_json(payload_json: str) -> str:
    payload = json.loads(payload_json)
    res = check_code(
        code=payload.get("code", ""),
        selected_sources=payload.get("selectedSources") or [],
        params=payload.get("params") or [],
    )
    return json.dumps(res, ensure_ascii=False)


def run_script(payload: dict) -> dict:
    raw_code = payload.get("code", "")
    if not raw_code or not raw_code.strip():
        return {"ok": False, "output": "", "error": "Script code khali hai", "stepsUsed": 0}

    norm = _normalize_code(raw_code)
    max_steps = int(payload.get("maxSteps") or 50000)
    max_steps = max(100, min(200000, max_steps))
    param_names = [str(p).strip() for p in (payload.get("params") or []) if str(p).strip()]
    param_args = [str(a) for a in (payload.get("args") or [])]

    raw_sources = payload.get("sources") or {}
    sources: dict = {}
    for s_name in SOURCE_NAMES:
        val = raw_sources.get(s_name)
        if s_name == "tokens" and isinstance(val, dict):
            sources["tokens"] = {k: _decode_typed_value(v) for k, v in val.items()}
        elif val is not None:
            sources[s_name] = val

    param_map = {}
    for idx, pname in enumerate(param_names):
        if pname.isidentifier():
            param_map[pname] = param_args[idx] if idx < len(param_args) else ""

    total_lines = len(norm.split("\n"))

    try:
        raw_tree = ast.parse(norm, filename="<script>", mode="exec")
        wrapped_tree = _wrap_ast_in_main(raw_tree, list(param_map.keys()))
        fn_node = wrapped_tree.body[0]
        _transform_top_level_for_exec(fn_node)
        ast.fix_missing_locations(wrapped_tree)
        compiled = compile(wrapped_tree, filename="<script>", mode="exec")
    except SyntaxError as exc:
        ln, _, msg, _ = _translate_syntax_error(exc, total_lines)
        return {"ok": False, "output": "", "error": f"Line {ln}: {msg}", "stepsUsed": 0}

    env = _build_sandbox_globals(sources, param_map)
    try:
        exec(compiled, env, env)
        main_fn = env["__toolkit_main__"]
    except BaseException as exc:
        return {"ok": False, "output": "", "error": f"{type(exc).__name__}: {exc}", "stepsUsed": 0}

    steps = 0
    stdout_buf = io.StringIO()
    old_trace = sys.gettrace()
    old_rec_limit = sys.getrecursionlimit()

    def _trace_fn(frame, event, arg):
        nonlocal steps
        if frame.f_code.co_filename == "<script>" and (event == "line" or event == "call"):
            steps += 1
            if steps > max_steps:
                raise _ToolkitStepLimitError(
                    f"Max steps limit ({max_steps}) exceed ho gayi — infinite loop check karein."
                )
        return _trace_fn

    try:
        sys.setrecursionlimit(min(old_rec_limit, 220))
        with redirect_stdout(stdout_buf):
            sys.settrace(_trace_fn)
            call_kwargs = {k: param_map[k] for k in param_map}
            result = main_fn(**call_kwargs)
    except _ToolkitStepLimitError as exc:
        return {"ok": False, "output": "", "error": str(exc), "stepsUsed": steps}
    except RecursionError as exc:
        return {"ok": False, "output": "", "error": f"Recursion limit exceed ho gayi ({exc})", "stepsUsed": steps}
    except Exception as exc:
        tb_lines = traceback.extract_tb(exc.__traceback__)
        user_ln = None
        for frame_info in reversed(tb_lines):
            if frame_info.filename == "<script>":
                user_ln = max(1, frame_info.lineno or 1)
                break
        prefix = f"Line {user_ln}: " if user_ln is not None else ""
        return {
            "ok": False,
            "output": "",
            "error": f"{prefix}{type(exc).__name__}: {exc}",
            "stepsUsed": steps,
        }
    finally:
        sys.settrace(old_trace)
        try:
            sys.setrecursionlimit(old_rec_limit)
        except Exception:
            pass

    printed = stdout_buf.getvalue()
    if result is _SENTINEL:
        if printed:
            out_str = printed[:-1] if printed.endswith("\n") else printed
            return {
                "ok": True,
                "output": out_str,
                "error": "",
                "stepsUsed": steps,
                "typedValue": _encode_typed_value(out_str),
            }
        return {
            "ok": True,
            "output": "",
            "error": "",
            "stepsUsed": steps,
            "typedValue": _encode_typed_value(""),
        }

    out_str = str(result)
    return {
        "ok": True,
        "output": out_str,
        "error": "",
        "stepsUsed": steps,
        "typedValue": _encode_typed_value(result),
    }


def run_script_json(payload_json: str) -> str:
    payload = json.loads(payload_json)
    return json.dumps(run_script(payload), ensure_ascii=False)


if __name__ == "__main__":
    if "--worker" in sys.argv:
        while True:
            raw_line = sys.stdin.readline()
            if not raw_line:
                break
            line = raw_line.strip()
            if not line:
                continue
            try:
                req = json.loads(line)
                op = req.get("op")
                if op == "check":
                    resp = {"result": check_code(
                        req.get("code", ""),
                        req.get("selectedSources") or [],
                        req.get("params") or [],
                    )}
                elif op == "run":
                    resp = {"result": run_script(req)}
                else:
                    resp = {"error": f"Unknown op: {op}"}
            except Exception as exc:
                resp = {"error": f"Worker error: {type(exc).__name__}: {exc}"}
            sys.stdout.write(json.dumps(resp, ensure_ascii=False) + "\n")
            sys.stdout.flush()
