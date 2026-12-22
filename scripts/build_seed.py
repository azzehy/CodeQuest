#!/usr/bin/env python3
"""Builds backend/src/main/resources/seed/challenges.json.

Expected output of every CODE_OUTPUT challenge is produced by actually running the snippet
(Python, Node.js, Java), so the stored answer can never drift from reality. Multiple-choice
answers are hand-written facts; review them before publishing new ones.

Usage: python scripts/build_seed.py
Env:   JAVA_HOME (optional) to locate java; node and python must be on PATH.
"""
import json
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "backend/src/main/resources/seed/challenges.json"


def run(language, snippet):
    with tempfile.TemporaryDirectory() as tmp:
        tmp = Path(tmp)
        if language == "python":
            f = tmp / "snippet.py"
            f.write_text(snippet, encoding="utf-8")
            cmd = [sys.executable, "-I", str(f)]
        elif language == "javascript":
            f = tmp / "snippet.js"
            f.write_text(snippet, encoding="utf-8")
            cmd = ["node", str(f)]
        elif language == "java":
            f = tmp / "Main.java"
            f.write_text(snippet, encoding="utf-8")
            java = shutil.which("java")
            if os.environ.get("JAVA_HOME"):
                java = str(Path(os.environ["JAVA_HOME"]) / "bin" / "java")
            cmd = [java, str(f)]
        else:
            raise ValueError(language)
        result = subprocess.run(cmd, capture_output=True, text=True, timeout=60, cwd=tmp)
        if result.returncode != 0:
            raise RuntimeError(f"{language} snippet failed:\n{snippet}\n{result.stderr}")
        return "\n".join(line.rstrip() for line in result.stdout.replace("\r\n", "\n").strip().split("\n"))


VERSIONS = {"python": "Python 3.11", "javascript": "Node.js 20", "java": "Java 21"}


def code(key, title, language, difficulty, snippet, explanation):
    snippet = snippet.strip("\n")
    return {
        "key": key,
        "title": title,
        "category": language,
        "difficulty": difficulty,
        "type": "CODE_OUTPUT",
        "content": {
            "language": language,
            "languageVersion": VERSIONS[language],
            "snippet": snippet,
            "expectedOutput": run(language, snippet),
            "explanation": explanation,
        },
    }


def mc(key, title, category, difficulty, question, options, correct, explanation):
    assert 0 <= correct < len(options) and len(set(options)) == len(options), key
    return {
        "key": key,
        "title": title,
        "category": category,
        "difficulty": difficulty,
        "type": "MULTIPLE_CHOICE",
        "content": {
            "question": question,
            "options": options,
            "correctIndex": correct,
            "explanation": explanation,
        },
    }


C = []

# ---- Code output: Python ----
C.append(code("py-reverse-slice", "Python: reversing with a slice", "python", "EASY",
    'print([1, 2, 3][::-1])',
    "A step of -1 walks the list backwards, so the slice returns a reversed copy."))
C.append(code("py-mutable-default", "Python: mutable default argument", "python", "MEDIUM",
    "def add(x, items=[]):\n    items.append(x)\n    return items\n\nprint(add(1))\nprint(add(2))",
    "The default list is created once when the function is defined, so both calls append to the same list."))
C.append(code("py-alias", "Python: two names, one list", "python", "EASY",
    "a = [1, 2, 3]\nb = a\nb.append(4)\nprint(a)",
    "Assignment copies the reference, not the list. a and b are the same object."))
C.append(code("py-late-binding", "Python: lambdas in a loop", "python", "MEDIUM",
    "funcs = [lambda: i for i in range(3)]\nprint([f() for f in funcs])",
    "The lambdas capture the variable i, not its value at creation. After the loop i is 2, so every call returns 2."))
C.append(code("py-float-equality", "Python: floating point equality", "python", "EASY",
    "print(0.1 + 0.2 == 0.3)",
    "0.1 and 0.2 cannot be represented exactly in binary floating point, so the sum is slightly above 0.3."))
C.append(code("py-truthiness", "Python: membership and truthiness", "python", "MEDIUM",
    'print("a" in "abc", [] == False, not [])',
    "A substring test is True. An empty list is falsy but not equal to False, so == gives False. not [] is True."))

# ---- Code output: JavaScript ----
C.append(code("js-typeof-null", "JavaScript: typeof null", "javascript", "EASY",
    "console.log(typeof null);",
    "A long-standing quirk: typeof null returns 'object'. It was never fixed for compatibility reasons."))
C.append(code("js-array-plus-object", "JavaScript: array plus object", "javascript", "MEDIUM",
    "console.log([] + {});",
    "Both operands are converted to strings: [] becomes '' and {} becomes '[object Object]'."))
C.append(code("js-coercion", "JavaScript: string and number coercion", "javascript", "EASY",
    'console.log(1 + "2", 1 - "2");',
    "+ with a string concatenates, giving '12'. - always converts to numbers, giving -1."))
C.append(code("js-var-closure", "JavaScript: var in a loop with setTimeout", "javascript", "MEDIUM",
    "for (var i = 0; i < 3; i++) {\n  setTimeout(() => console.log(i), 0);\n}",
    "var is function-scoped, so all callbacks share one i. They run after the loop, when i is 3."))

# ---- Code output: Java ----
C.append(code("java-string-identity", "Java: == versus equals on strings", "java", "MEDIUM",
    'public class Main {\n    public static void main(String[] args) {\n        String a = "hi";\n        String b = new String("hi");\n        System.out.println(a == b);\n        System.out.println(a.equals(b));\n    }\n}',
    "== compares references and new String creates a separate object. equals compares the characters."))
C.append(code("java-int-overflow", "Java: integer overflow", "java", "MEDIUM",
    "public class Main {\n    public static void main(String[] args) {\n        System.out.println(Integer.MAX_VALUE + 1);\n    }\n}",
    "int arithmetic wraps around silently. MAX_VALUE + 1 becomes MIN_VALUE."))

# ---- Multiple choice ----
C.append(mc("git-log-oneline", "Git: compact history", "git", "EASY",
    "Which command prints the commit history with one line per commit?",
    ["git history --short", "git log --oneline", "git show --all", "git commits -1"], 1,
    "git log --oneline abbreviates each commit to its short hash and subject line."))
C.append(mc("git-stash", "Git: stash", "git", "EASY",
    "What does git stash do?",
    ["Deletes all uncommitted changes permanently", "Pushes local commits to the remote", "Temporarily shelves uncommitted changes so the working tree is clean", "Squashes the last two commits"], 2,
    "Stash saves your modified tracked files on a stack and restores a clean working tree. git stash pop brings them back."))
C.append(mc("linux-ls-a", "Linux: hidden files", "linux", "EASY",
    "Which command lists all files in a directory, including hidden ones?",
    ["ls -l", "ls -r", "ls -h", "ls -a"], 3,
    "-a (all) includes entries whose names start with a dot. -l is the long format, -r reverses the order and -h prints human-readable sizes together with -l."))
C.append(mc("linux-chmod-755", "Linux: chmod 755", "linux", "MEDIUM",
    "What permissions does chmod 755 file give?",
    ["Owner: read, write, execute. Group and others: read and execute", "Everyone: read, write, execute", "Owner: read and write. Group and others: read only", "Owner: read and execute. Group and others: no access"], 0,
    "7 = rwx for the owner, 5 = r-x for the group, 5 = r-x for others."))
C.append(mc("docker-cmd", "Docker: CMD", "docker", "MEDIUM",
    "Which Dockerfile instruction sets the default command of a container, which arguments to docker run replace?",
    ["RUN", "COPY", "CMD", "EXPOSE"], 2,
    "CMD supplies defaults for the container's main process and is overridden by arguments to docker run. RUN executes at build time, COPY adds files and EXPOSE only documents a port."))
C.append(mc("docker-ps", "Docker: running containers", "docker", "EASY",
    "Which command lists the currently running containers?",
    ["docker ps", "docker images", "docker run --list", "docker stats --all-images"], 0,
    "docker ps shows running containers. Add -a to include stopped ones. docker images lists images."))
C.append(mc("net-https-port", "Networking: HTTPS port", "networking", "EASY",
    "Which TCP port does HTTPS use by default?",
    ["80", "22", "8443", "443"], 3,
    "HTTPS defaults to 443. HTTP uses 80 and SSH uses 22."))
C.append(mc("http-401", "HTTP: missing credentials", "networking", "MEDIUM",
    "A request arrives without valid credentials. Which status code is the most appropriate?",
    ["403 Forbidden", "404 Not Found", "401 Unauthorized", "409 Conflict"], 2,
    "401 means the request is not authenticated. 403 is for an authenticated user who lacks permission."))
C.append(mc("sql-having", "SQL: filtering groups", "databases", "MEDIUM",
    "Which SQL clause filters groups after GROUP BY has been applied?",
    ["WHERE", "HAVING", "ORDER BY", "DISTINCT"], 1,
    "WHERE filters rows before grouping. HAVING filters the resulting groups, for example by an aggregate such as COUNT(*) > 1."))
C.append(mc("acid-isolation", "Databases: ACID", "databases", "EASY",
    "In ACID, what does the I stand for?",
    ["Integrity", "Isolation", "Indexing", "Idempotence"], 1,
    "ACID stands for Atomicity, Consistency, Isolation and Durability. Isolation means concurrent transactions do not see each other's partial work."))
C.append(mc("solid-srp", "OOP: Single Responsibility", "oop", "EASY",
    "Which SOLID principle says a class should have only one reason to change?",
    ["Single Responsibility Principle", "Open/Closed Principle", "Liskov Substitution Principle", "Dependency Inversion Principle"], 0,
    "The Single Responsibility Principle says a class should do one job, so changes to one concern do not ripple into others."))
C.append(mc("pattern-observer", "Design patterns: notifying dependents", "design-patterns", "MEDIUM",
    "Which design pattern lets an object notify many dependents automatically when its state changes?",
    ["Singleton", "Adapter", "Decorator", "Observer"], 3,
    "In Observer, subjects keep a list of observers and notify them of changes. Event listeners are a common example."))
C.append(mc("algo-binary-search", "Algorithms: binary search", "algorithms", "EASY",
    "What is the time complexity of binary search on a sorted array of n elements?",
    ["O(n)", "O(log n)", "O(n log n)", "O(1)"], 1,
    "Each step halves the search range, so at most about log2(n) comparisons are needed."))
C.append(mc("ds-hash-lookup", "Data structures: hash table lookup", "algorithms", "MEDIUM",
    "What is the average-case time complexity of looking up a key in a well-designed hash table?",
    ["O(log n)", "O(n)", "O(1)", "O(n log n)"], 2,
    "A good hash function spreads keys evenly, so lookups take constant time on average. With many collisions the worst case degrades to O(n)."))
C.append(mc("algo-quicksort-worst", "Algorithms: quicksort worst case", "algorithms", "HARD",
    "Quicksort that always picks the first element as pivot runs on an already sorted array. What is its time complexity?",
    ["O(n)", "O(n log n)", "O(log n)", "O(n^2)"], 3,
    "On sorted input the first element is the smallest, so every partition peels off one element and the recursion depth is n. That gives O(n^2). Random or median-of-three pivots avoid this."))
C.append(mc("java-final-class", "Java: preventing inheritance", "java", "EASY",
    "Which Java keyword, applied to a class, prevents it from being subclassed?",
    ["static", "abstract", "sealed", "final"], 3,
    "A final class cannot be extended. String is an example. sealed restricts subclassing to a permitted list instead."))
C.append(mc("py-is-vs-eq", "Python: identity versus equality", "python", "MEDIUM",
    "Which Python operator checks whether two names refer to the same object?",
    ["==", "is", "in", "equals"], 1,
    "is compares object identity. == compares values through __eq__."))
C.append(mc("js-const", "JavaScript: const", "javascript", "EASY",
    "Which keyword declares a block-scoped variable that cannot be reassigned?",
    ["var", "let", "const", "static"], 2,
    "const bindings cannot be reassigned, though an object they refer to can still be mutated."))

keys = [c["key"] for c in C]
assert len(keys) == len(set(keys)), "duplicate keys"
assert len(C) == 30, len(C)

OUT.write_text(json.dumps(C, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"wrote {len(C)} challenges to {OUT.relative_to(ROOT)}")
for c in C:
    if c["type"] == "CODE_OUTPUT":
        print(f"  {c['key']:<24} -> {c['content']['expectedOutput']!r}")
