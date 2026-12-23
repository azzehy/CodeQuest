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

def mc_auto(key, title, category, difficulty, question, right, wrongs, explanation):
    """Like mc(), but takes the right answer first and rotates it to a stable pseudo-random slot."""
    options = [right] + list(wrongs)
    shift = sum(ord(ch) for ch in key) % len(options)
    options = options[-shift:] + options[:-shift] if shift else options
    return mc(key, title, category, difficulty, question, options, options.index(right), explanation)


# ---- More code output: Python ----
C.append(code("py-division-ops", "Python: division operators", "python", "MEDIUM",
    "print(type(5 / 2).__name__, 5 // 2, 5 % 2, -5 // 2)",
    "/ always gives a float. // floors toward negative infinity, so -5 // 2 is -3, not -2."))
C.append(code("py-upper-reverse", "Python: slice then method", "python", "EASY",
    'print("abc"[::-1].upper())',
    "The slice reverses the string to 'cba', then upper() capitalises it."))
C.append(code("py-dict-get", "Python: dict.get with a default", "python", "EASY",
    "d = {'a': 1}\nprint(d.get('b', 0), len(d))",
    "get returns the default for a missing key without adding it, so the dict still has one entry."))
C.append(code("py-slice-copy", "Python: copying with a slice", "python", "EASY",
    "x = [1, 2, 3]\ny = x[:]\ny.append(4)\nprint(x, y)",
    "x[:] makes a shallow copy, so changing y does not change x."))
C.append(code("py-range-step", "Python: range with a step", "python", "EASY",
    "print(list(range(2, 10, 3)))",
    "range(start, stop, step) yields 2, 5, 8 and stops before 10 (the next value, 11, is past the stop)."))
C.append(code("py-sort-case", "Python: sorting mixed case", "python", "MEDIUM",
    'print(sorted(["b", "A", "c"]))',
    "Strings compare by code point and uppercase letters come before lowercase ones, so 'A' sorts first."))
C.append(code("py-generator-exhaust", "Python: reusing a generator", "python", "HARD",
    "g = (i * i for i in range(4))\nprint(sum(g), sum(g))",
    "A generator can be consumed only once. The first sum uses it up (0+1+4+9 = 14); the second sees nothing."))
C.append(code("py-truthy-strings", "Python: truthiness of values", "python", "EASY",
    'print(bool("False"), bool(""), bool(0.0))',
    "Any non-empty string is truthy, even 'False'. An empty string and 0.0 are falsy."))
C.append(code("py-tuple-mutable-inside", "Python: a tuple holding a list", "python", "MEDIUM",
    "t = (1, [2])\nt[1].append(3)\nprint(t)",
    "The tuple itself is immutable, but the list inside it is a separate mutable object."))
C.append(code("py-star-unpack", "Python: starred unpacking", "python", "MEDIUM",
    "a, *b = [1, 2, 3, 4]\nprint(a, b)",
    "The starred name collects all remaining items into a list."))
C.append(code("py-join-repeat", "Python: repeat and join", "python", "EASY",
    'print("-".join(["a"] * 3))',
    '["a"] * 3 is ["a", "a", "a"], and join puts "-" between the items.'))
C.append(code("py-bankers-rounding", "Python: round half to even", "python", "MEDIUM",
    "print(round(2.5), round(3.5), round(-0.5))",
    "Python rounds exact halves to the nearest even number, so 2.5 becomes 2 and 3.5 becomes 4. round(-0.5) is 0."))
C.append(code("py-set-equal-values", "Python: 1, 1.0 and True in a set", "python", "HARD",
    "print(len({1, 1.0, True}))",
    "1 == 1.0 == True and they hash the same, so the set keeps just one of them."))
C.append(code("py-fib", "Python: recursive Fibonacci", "python", "EASY",
    "def f(n):\n    return n if n < 2 else f(n - 1) + f(n - 2)\n\nprint(f(10))",
    "The sequence runs 0, 1, 1, 2, 3, 5, 8, 13, 21, 34, 55, so f(10) is 55."))
C.append(code("py-finally-order", "Python: finally runs before the return value is used", "python", "MEDIUM",
    'def f():\n    try:\n        return "try"\n    finally:\n        print("finally")\n\nprint(f())',
    "The finally block runs while the function is returning, so 'finally' prints before the returned value is printed."))

# ---- More code output: JavaScript ----
C.append(code("js-map-join", "JavaScript: map and join", "javascript", "EASY",
    'console.log([1, 2, 3].map(x => x * 2).join(","));',
    "map doubles each element, and join turns the array into a comma-separated string."))
C.append(code("js-nan", "JavaScript: comparing NaN", "javascript", "EASY",
    "console.log(NaN === NaN, Number.isNaN(NaN));",
    "NaN is the only value not equal to itself. Use Number.isNaN to test for it."))
C.append(code("js-typeof-values", "JavaScript: typeof of different values", "javascript", "MEDIUM",
    "console.log(typeof undefined, typeof [], typeof function () {});",
    "Arrays are objects, so typeof gives 'object'. Functions have their own result, 'function'."))
C.append(code("js-default-sort", "JavaScript: default sort order", "javascript", "MEDIUM",
    "console.log([10, 9, 1].sort().join(','));",
    "sort without a comparator compares items as strings, so '1' < '10' < '9'."))
C.append(code("js-block-scope", "JavaScript: let in a block", "javascript", "EASY",
    "let x = 1;\n{\n  let x = 2;\n}\nconsole.log(x);",
    "The inner let creates a new variable limited to the block, so the outer x is untouched."))
C.append(code("js-hoisting", "JavaScript: var hoisting", "javascript", "MEDIUM",
    "console.log(a);\nvar a = 5;",
    "The declaration of var is hoisted but its assignment is not, so a exists but is still undefined."))
C.append(code("js-loose-equality", "JavaScript: loose equality", "javascript", "MEDIUM",
    'console.log(0 == "", null == undefined, null === undefined);',
    "== converts types: '' becomes 0 and null equals undefined. === never converts, so null !== undefined."))
C.append(code("js-event-loop", "JavaScript: promise versus timer order", "javascript", "HARD",
    'console.log("A");\nsetTimeout(() => console.log("B"), 0);\nPromise.resolve().then(() => console.log("C"));\nconsole.log("D");',
    "Synchronous code runs first (A, D). Promise callbacks are microtasks and run before timer callbacks, so C comes before B."))
C.append(code("js-string-arithmetic", "JavaScript: string arithmetic", "javascript", "EASY",
    'console.log("5" * "2", "5" + 2, "5" - 2);',
    "* and - convert to numbers (10 and 3). + with a string concatenates, giving '52'."))
C.append(code("js-object-reference", "JavaScript: objects are references", "javascript", "EASY",
    "const o = { a: 1 };\nconst p = o;\np.a = 2;\nconsole.log(o.a);",
    "p and o refer to the same object, so the change is visible through both."))
C.append(code("js-spread-string", "JavaScript: spreading a string", "javascript", "EASY",
    'console.log([..."abc"].reverse().join(""));',
    "Spread splits the string into characters, reverse flips the array and join builds a string again."))
C.append(code("js-parse", "JavaScript: parseInt and Number", "javascript", "MEDIUM",
    'console.log(parseInt("08"), parseInt("0x1f"), Number("12px"));',
    "parseInt reads a leading number (and understands the 0x prefix). Number is strict, so '12px' is NaN."))

# ---- More code output: Java ----
C.append(code("java-numeric-ops", "Java: integer and floating division", "java", "MEDIUM",
    'public class Main {\n    public static void main(String[] args) {\n        System.out.println(10 / 3 + " " + 10 % 3 + " " + 10 / 3.0);\n    }\n}',
    "Integer division truncates (3), % gives the remainder (1) and a double operand makes the division floating point."))
C.append(code("java-char-arithmetic", "Java: char arithmetic", "java", "MEDIUM",
    "public class Main {\n    public static void main(String[] args) {\n        char c = 'a';\n        c++;\n        System.out.println(c);\n        System.out.println('a' + 1);\n    }\n}",
    "c++ keeps the type char, giving 'b'. In 'a' + 1 the char is promoted to int (97), so the result is the number 98."))
C.append(code("java-string-immutable", "Java: strings are immutable", "java", "EASY",
    'public class Main {\n    public static void main(String[] args) {\n        String s = "a";\n        s.concat("b");\n        System.out.println(s);\n    }\n}',
    "concat returns a new string and leaves s unchanged. The result was thrown away."))
C.append(code("java-plus-chain", "Java: addition then concatenation", "java", "MEDIUM",
    'public class Main {\n    public static void main(String[] args) {\n        System.out.println(1 + 2 + "3" + 4 + 5);\n    }\n}',
    "Evaluation is left to right: 1 + 2 = 3, then '3' turns the rest into string concatenation: 3, 3, 4, 5."))
C.append(code("java-integer-cache", "Java: the Integer cache", "java", "HARD",
    'public class Main {\n    public static void main(String[] args) {\n        Integer a = 127, b = 127, c = 128, d = 128;\n        System.out.println((a == b) + " " + (c == d));\n    }\n}',
    "Integer.valueOf caches objects from -128 to 127, so a and b are the same object while c and d are not. Use equals to compare boxed values."))
C.append(code("java-stringbuilder", "Java: StringBuilder chaining", "java", "EASY",
    'public class Main {\n    public static void main(String[] args) {\n        StringBuilder sb = new StringBuilder("abc");\n        sb.reverse().append("d");\n        System.out.println(sb);\n    }\n}',
    "StringBuilder is mutable: reverse() changes it to 'cba', then append adds 'd'."))
C.append(code("java-array-reference", "Java: arrays are references", "java", "EASY",
    "public class Main {\n    public static void main(String[] args) {\n        int[] a = {1, 2, 3};\n        int[] b = a;\n        b[0] = 9;\n        System.out.println(a[0]);\n    }\n}",
    "b points at the same array as a, so writing through b is visible through a."))
C.append(code("java-short-circuit", "Java: short-circuit evaluation", "java", "HARD",
    "public class Main {\n    public static void main(String[] args) {\n        int i = 0;\n        if (i++ == 0 || i++ == 5) {\n        }\n        System.out.println(i);\n    }\n}",
    "The left side is true, so || skips the right side entirely. i++ ran only once."))

# ---- More multiple choice ----
MORE = [
 ("git-amend", "Git: changing the last commit", "git", "EASY",
  "Which command lets you change the message or contents of the most recent commit?",
  "git commit --amend", ["git revert HEAD", "git reset --hard", "git stash apply"],
  "git commit --amend replaces the last commit with a new one. Avoid it on commits you have already pushed and shared."),
 ("git-rebase", "Git: rebasing", "git", "MEDIUM",
  "Which command replays your branch's commits on top of another branch, rewriting their history?",
  "git rebase", ["git merge --no-ff", "git fetch", "git tag"],
  "Rebase takes your commits, applies them on top of the target branch and creates new commits. Merge keeps the original commits and adds a merge commit."),
 ("git-cherry-pick", "Git: cherry-pick", "git", "MEDIUM",
  "What does git cherry-pick <commit> do?",
  "Applies the changes of that one commit onto the current branch", ["Deletes that commit from history", "Merges the whole branch containing it", "Shows the commit's diff without changing anything"],
  "Cherry-pick copies a single commit's changes as a new commit on your current branch."),
 ("git-ignore", "Git: .gitignore", "git", "EASY",
  "What is a .gitignore file for?",
  "Telling Git which files and folders not to track", ["Encrypting secret files", "Listing the people who may push", "Storing the commit history"],
  "Patterns in .gitignore stop matching untracked files from being added by accident, for example build output and .env files. It does not remove files that are already tracked."),
 ("linux-grep", "Linux: searching text", "linux", "EASY",
  "Which command searches inside files for lines matching a pattern?",
  "grep", ["chmod", "tar", "ping"],
  "grep prints lines that match a pattern. To search for file names instead, use find."),
 ("linux-chmod-x", "Linux: making a script executable", "linux", "EASY",
  "Which command makes script.sh executable by its owner?",
  "chmod u+x script.sh", ["chown +x script.sh", "mkdir -x script.sh", "exec script.sh --allow"],
  "chmod changes permission bits. u+x adds the execute bit for the user (owner)."),
 ("linux-pipe", "Linux: the pipe operator", "linux", "EASY",
  "In the shell, what does the | (pipe) operator do?",
  "Sends the output of one command to the input of the next", ["Runs two commands at the same time and discards their output", "Writes the output of a command to a file", "Runs the second command only if the first fails"],
  "A pipe connects the standard output of the left command to the standard input of the right one, for example ls | wc -l."),
 ("linux-kill9", "Linux: kill -9", "linux", "MEDIUM",
  "What does kill -9 <pid> do?",
  "Sends SIGKILL, which ends the process immediately and cannot be caught", ["Asks the process to shut down gracefully", "Pauses the process until resumed", "Lowers the priority of the process"],
  "Signal 9 is SIGKILL: the kernel ends the process without letting it clean up. Prefer plain kill (SIGTERM) first."),
 ("docker-build", "Docker: building an image", "docker", "EASY",
  "Which command builds an image named myapp from the Dockerfile in the current directory?",
  "docker build -t myapp .", ["docker create myapp .", "docker run --build myapp", "docker image pull myapp ."],
  "docker build reads the Dockerfile in the given context (the final dot), and -t tags the image with a name."),
 ("docker-volume", "Docker: volumes", "docker", "MEDIUM",
  "Why would you mount a Docker volume into a container?",
  "To keep data after the container is removed", ["To make the container start faster", "To limit the container's memory", "To expose a port to the host"],
  "A container's own filesystem is discarded with it. Data in a volume lives on and can be reused by new containers."),
 ("k8s-pod", "Kubernetes: the smallest unit", "kubernetes", "EASY",
  "What is the smallest deployable unit in Kubernetes?",
  "Pod", ["Node", "Namespace", "Deployment"],
  "A Pod wraps one or more containers that share networking and storage. Higher-level objects like Deployments create and manage Pods."),
 ("k8s-deployment", "Kubernetes: Deployments", "kubernetes", "MEDIUM",
  "What does a Kubernetes Deployment mainly provide?",
  "Declarative updates and a desired number of replica Pods, with rolling updates", ["A persistent disk for a Pod", "A DNS name for the whole cluster", "Encryption of container images"],
  "A Deployment manages ReplicaSets so you can declare how many Pods you want and roll out new versions gradually."),
 ("k8s-service", "Kubernetes: Services", "kubernetes", "MEDIUM",
  "Why do Pods usually sit behind a Kubernetes Service?",
  "It gives them a stable address and load-balances across them", ["It stores the Pods' logs", "It builds the container images", "It scales the cluster's nodes"],
  "Pod IPs change when Pods are replaced. A Service provides a stable virtual IP and DNS name that routes to the healthy Pods behind it."),
 ("net-dns", "Networking: DNS", "networking", "EASY",
  "What does DNS do?",
  "Translates domain names into IP addresses", ["Encrypts web traffic", "Assigns IP addresses to devices on a network", "Blocks unwanted connections"],
  "DNS is the internet's phone book: it maps names like example.com to addresses. Assigning addresses is the job of DHCP."),
 ("net-tcp-udp", "Networking: TCP versus UDP", "networking", "MEDIUM",
  "What is the key difference between TCP and UDP?",
  "TCP guarantees ordered, reliable delivery; UDP does not", ["TCP is for local networks and UDP for the internet", "UDP encrypts data and TCP does not", "TCP cannot carry web traffic"],
  "TCP sets up a connection and retransmits lost data. UDP just sends datagrams with less overhead, which suits streaming and games."),
 ("http-post-idempotent", "HTTP: idempotent methods", "networking", "MEDIUM",
  "Which of these HTTP methods is NOT idempotent?",
  "POST", ["GET", "PUT", "DELETE"],
  "Repeating a GET, PUT or DELETE leaves the server in the same state. Repeating a POST typically creates another resource."),
 ("sql-primary-key", "SQL: primary keys", "databases", "EASY",
  "What does a PRIMARY KEY constraint guarantee?",
  "Each row can be identified by a unique, non-null value", ["The column is automatically encrypted", "The table cannot be updated", "The column is stored in alphabetical order"],
  "A primary key uniquely identifies each row. It cannot be NULL and cannot repeat."),
 ("sql-inner-join", "SQL: inner joins", "databases", "EASY",
  "What does an INNER JOIN return?",
  "Only the rows that have a match in both tables", ["All rows from the left table, matched or not", "All rows from both tables", "Every combination of rows from both tables"],
  "INNER JOIN keeps rows where the join condition holds on both sides. LEFT JOIN keeps unmatched left rows too."),
 ("sql-index", "Databases: indexes", "databases", "MEDIUM",
  "What is the trade-off of adding an index to a table column?",
  "Faster lookups on that column, but slower writes and more storage", ["Faster writes, but slower reads", "Lower storage use, but no foreign keys", "Better security, but no sorting"],
  "An index is an extra structure that must be kept up to date on every insert, update and delete, in exchange for quicker searches."),
 ("db-normalization", "Databases: normalization", "databases", "MEDIUM",
  "What is the main goal of database normalization?",
  "Reducing redundant data and update anomalies", ["Making every query run faster", "Storing all data in a single table", "Encrypting sensitive columns"],
  "Normalizing splits data so each fact is stored once, which avoids inconsistencies when it changes. Sometimes it is relaxed on purpose for read speed."),
 ("oop-encapsulation", "OOP: encapsulation", "oop", "EASY",
  "What is encapsulation?",
  "Bundling data with the methods that use it and hiding internal details", ["Creating a class from another class", "Giving one method many forms", "Converting one type into another"],
  "Encapsulation keeps state private and exposes behavior through methods, so the internals can change without breaking callers."),
 ("oop-polymorphism", "OOP: polymorphism", "oop", "EASY",
  "What does polymorphism allow?",
  "Treating different types through one interface, each responding in its own way", ["Hiding a class's fields", "Having only one instance of a class", "Running code on several threads"],
  "A call like shape.area() runs the right code for a circle or a square without the caller knowing which it is."),
 ("solid-lsp", "OOP: Liskov Substitution", "oop", "MEDIUM",
  "What does the Liskov Substitution Principle require?",
  "A subtype must be usable wherever its base type is expected without breaking behavior", ["A class should have a single reason to change", "High-level modules should not depend on low-level ones", "Classes should be open for extension but closed for modification"],
  "If code works with a Base, it must keep working when handed any Derived. A Square that breaks a Rectangle's assumptions violates it."),
 ("pattern-factory", "Design patterns: creating objects", "design-patterns", "MEDIUM",
  "Which pattern lets code create objects without naming the exact class to instantiate?",
  "Factory Method", ["Observer", "Singleton", "Facade"],
  "A factory method returns an object of some shared type and lets subclasses or configuration decide the concrete class."),
 ("pattern-strategy", "Design patterns: swappable algorithms", "design-patterns", "MEDIUM",
  "Which pattern lets you swap one algorithm for another at runtime behind a common interface?",
  "Strategy", ["Builder", "Adapter", "Prototype"],
  "Strategy puts each algorithm in its own class with the same interface, such as different sorting or pricing rules, and injects the one to use."),
 ("pattern-decorator", "Design patterns: wrapping objects", "design-patterns", "HARD",
  "Which pattern adds behavior to an object by wrapping it in another object with the same interface?",
  "Decorator", ["Proxy that only controls access", "Bridge", "Flyweight"],
  "A decorator holds a reference to a component, implements the same interface and adds behavior before or after delegating. Java's BufferedReader wrapping a Reader is an example."),
 ("ds-stack", "Data structures: stacks", "algorithms", "EASY",
  "Which data structure follows last in, first out (LIFO)?",
  "Stack", ["Queue", "Hash map", "Binary heap"],
  "The most recently pushed item is the first one popped, like a stack of plates. Function call stacks work this way."),
 ("ds-queue", "Data structures: queues", "algorithms", "EASY",
  "Which data structure follows first in, first out (FIFO)?",
  "Queue", ["Stack", "Tree", "Set"],
  "Items leave a queue in the order they entered, like people waiting in line."),
 ("algo-bfs-queue", "Algorithms: breadth-first search", "algorithms", "MEDIUM",
  "Which data structure does breadth-first search use to decide the next node to visit?",
  "A queue", ["A stack", "A hash set only", "A binary search tree"],
  "BFS visits nodes level by level, so it keeps the frontier in a FIFO queue. Depth-first search uses a stack (or recursion)."),
 ("algo-mergesort", "Algorithms: merge sort", "algorithms", "MEDIUM",
  "What is the worst-case time complexity of merge sort?",
  "O(n log n)", ["O(n)", "O(n^2)", "O(log n)"],
  "Merge sort halves the input about log n times and merges each level in linear time, in every case."),
 ("sec-sqli", "Security: SQL injection", "security", "EASY",
  "What is the most effective defence against SQL injection?",
  "Using parameterized queries (prepared statements)", ["Hiding the database port", "Hashing the SQL before running it", "Limiting the length of every input"],
  "With parameters the database treats user input strictly as data, never as part of the SQL command."),
 ("sec-xss", "Security: cross-site scripting", "security", "MEDIUM",
  "What is cross-site scripting (XSS)?",
  "Injecting malicious scripts into pages that other users then view", ["Guessing passwords with a list of common words", "Flooding a server with traffic", "Intercepting traffic between two parties"],
  "In XSS, untrusted input is rendered as HTML or script, so it runs in other users' browsers with the site's privileges. Escaping output prevents it."),
 ("sec-password-hash", "Security: storing passwords", "security", "MEDIUM",
  "How should an application store user passwords?",
  "As salted hashes made with a slow algorithm such as bcrypt or Argon2", ["Encrypted with a key stored next to them", "As plain text in a protected table", "As a fast unsalted hash such as MD5"],
  "A slow, salted hash makes stolen databases expensive to crack and hides identical passwords. Fast hashes can be guessed billions of times per second."),
 ("devops-ci", "DevOps: continuous integration", "devops", "EASY",
  "What is the main idea of continuous integration?",
  "Merging changes often and automatically building and testing each one", ["Deploying to production once a year", "Writing all the tests after the release", "Keeping each developer's code on a separate branch for months"],
  "CI catches integration problems early by running the build and tests on every change."),
 ("devops-blue-green", "DevOps: blue-green deployment", "devops", "HARD",
  "What is a blue-green deployment?",
  "Running two identical environments and switching traffic from the old to the new one", ["Releasing to a random 5% of users first", "Deploying only at night", "Rebuilding the database from scratch on each release"],
  "The new version is deployed to the idle environment, tested, then traffic is switched over. Rolling back is just switching back."),
]
for key, title, category, difficulty, question, right, wrongs, explanation in MORE:
    C.append(mc_auto(key, title, category, difficulty, question, right, wrongs, explanation))


keys = [c["key"] for c in C]
assert len(keys) == len(set(keys)), "duplicate keys"
assert len(C) == 100, len(C)

OUT.write_text(json.dumps(C, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
print(f"wrote {len(C)} challenges to {OUT.relative_to(ROOT)}")
for c in C:
    if c["type"] == "CODE_OUTPUT":
        print(f"  {c['key']:<24} -> {c['content']['expectedOutput']!r}")
